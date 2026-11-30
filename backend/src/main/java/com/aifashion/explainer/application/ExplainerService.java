package com.aifashion.explainer.application;

import java.time.Clock;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.explainer.api.ManuscriptView;
import com.aifashion.explainer.api.TranslationView;
import com.aifashion.explainer.application.port.TranslationRepository;
import com.aifashion.explainer.domain.Translation;
import com.aifashion.explainer.application.port.ExplainerRepository;
import com.aifashion.explainer.application.port.ExplainerImageRepository;
import com.aifashion.explainer.domain.ExplainerImage;
import com.aifashion.explainer.domain.ExplainerStatus;
import com.aifashion.explainer.domain.Choice;
import com.aifashion.explainer.domain.DiagramSpec;
import com.aifashion.explainer.domain.Explainer;
import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.explainer.domain.Sentence;
import com.aifashion.explainer.domain.SlideDraft;
import com.aifashion.explainer.domain.SlideKind;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.storage.FileStorage;
import com.aifashion.platform.storage.StorageKey;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** F11 use cases. AI work runs in {@link ExplainerJobs}; editing, deciding and approving never call AI. */
@Service
public class ExplainerService implements Explainers {

	private static final int MAX_TOPIC = 200;

	private final ExplainerRepository repo;
	private final Jobs jobs;
	private final ExplainerImageRepository images;
	private final FileStorage storage;
	private final Clock clock;
	private final TranslationRepository translations;

	ExplainerService(ExplainerRepository repo, Jobs jobs, ExplainerImageRepository images, FileStorage storage, Clock clock,
			TranslationRepository translations) {
		this.translations = translations;
		this.repo = repo;
		this.jobs = jobs;
		this.images = images;
		this.storage = storage;
		this.clock = clock;
	}

	@Override
	@Transactional
	public ExplainerView create(String topic, UUID garmentId) {
		return create(topic, garmentId, 0);
	}

	@Override
	@Transactional
	public ExplainerView create(String topic, UUID garmentId, int photos) {
		String t = topic == null ? "" : topic.strip();
		if (t.isEmpty() || t.length() > MAX_TOPIC) {
			throw new DomainException("EXPLAINER_TOPIC", "a topic of 1 to 200 characters is required");
		}
		Explainer e = Explainer.start(t, garmentId, photos, clock);
		repo.insert(e);
		return view(load(e.id()));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<ExplainerView> find(UUID id) {
		return repo.findById(id).map(this::view);
	}

	@Override
	@Transactional(readOnly = true)
	public List<ExplainerView.ItemView> items(UUID id) {
		var explainer = repo.findById(id).orElseThrow(() -> new NotFoundException("explainer", id));
		if (explainer.manuscript() == null) {
			return List.of();
		}
		return explainer.manuscript().itemList().stream()
			.map(item -> new ExplainerView.ItemView(item.id(), item.shown(), item.sentence()))
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<ExplainerView> recent(int limit) {
		return repo.recent(Math.max(1, Math.min(limit, 50))).stream().map(this::view).toList();
	}

	@Override
	@Transactional
	public ExplainerView requestWriting(UUID id) {
		Explainer e = load(id);
		e.requestWriting();
		repo.update(e);
		enqueue(JobType.WRITE_EXPLAINER, id);
		return view(load(id));
	}

	@Override
	@Transactional
	public ExplainerView requestVerification(UUID id) {
		Explainer e = load(id);
		e.requestVerification();
		repo.update(e);
		enqueue(JobType.VERIFY_EXPLAINER, id);
		return view(load(id));
	}

	@Override
	@Transactional
	public ExplainerView edit(UUID id, ManuscriptView manuscript) {
		Explainer e = load(id);
		e.edit(toDomain(manuscript));
		repo.update(e);
		return view(load(id));
	}

	@Override
	@Transactional
	public ExplainerView decide(UUID id, String itemId, String choice) {
		Explainer e = load(id);
		Choice c;
		try {
			c = Choice.valueOf(choice);
		}
		catch (IllegalArgumentException | NullPointerException ex) {
			throw new DomainException("EXPLAINER_CHOICE", "choice must be EDIT, DELETE or KEEP_CONFIRMED");
		}
		e.decide(itemId, c);
		repo.update(e);
		return view(load(id));
	}

	@Override
	@Transactional
	public ExplainerView approve(UUID id, boolean confirmWrong) {
		Explainer e = load(id);
		if (e.manuscript() != null) {
			for (SlideDraft slide : e.manuscript().slides()) {
				if (slide.photo() != null && images.latestForSlide(id, slide.id())
						.filter(image -> image.status() == ExplainerImage.Status.ACCEPTED).isEmpty()) {
					throw new DomainException("EXPLAINER_PHOTO_PENDING", "accept each photo before approval");
				}
			}
		}
		e.approve(confirmWrong);
		repo.update(e);
		// both editions every time (user 2026-11-18): the Chinese one starts as soon as the Korean one is approved
		startTranslation(e);
		return view(load(id));
	}

	@Override
	@Transactional(readOnly = true)
	public TranslationView translation(UUID id) {
		Explainer e = load(id);
		return translations.find(id).map(t -> {
			if (!t.current(e.manuscript())) {
				return new TranslationView("STALE", null, null);
			}
			return new TranslationView(t.status().name(), t.manuscript() == null ? null : toView(t.manuscript()), t.failure());
		}).orElse(new TranslationView("NONE", null, null));
	}

	@Override
	@Transactional
	public TranslationView requestTranslation(UUID id) {
		Explainer e = load(id);
		if (e.status() != ExplainerStatus.APPROVED) {
			throw new DomainException("EXPLAINER_NOT_APPROVED", "approve the manuscript first");
		}
		startTranslation(e);
		return translation(id);
	}

	private void startTranslation(Explainer e) {
		// approving again with the same text (only a photo changed) keeps the edition that is already there
		if (translations.find(e.id()).filter(t -> t.status() == Translation.Status.READY && t.current(e.manuscript())).isPresent()) {
			return;
		}
		translations.save(Translation.pending(e.id(), e.manuscript(), clock.instant()));
		enqueue(JobType.TRANSLATE_EXPLAINER, e.id());
	}

	@Override
	@Transactional
	public ExplainerView acceptImage(UUID explainerId, UUID imageId) {
		Explainer e = load(explainerId);
		requireReview(e);
		ExplainerImage image = images.findById(imageId).orElseThrow(() -> new NotFoundException("explainer image", imageId));
		if (!image.explainerId().equals(explainerId) || e.manuscript().slides().stream().noneMatch(s -> s.id().equals(image.slideId()) && s.photo() != null)) {
			throw new NotFoundException("explainer image", imageId);
		}
		if (images.latestForSlide(explainerId, image.slideId()).filter(i -> i.id().equals(imageId)).isEmpty()) {
			throw new DomainException("EXPLAINER_IMAGE_STATE", "only the latest photo can be accepted");
		}
		image.accept(); images.update(image);
		return view(e);
	}

	@Override
	@Transactional
	public ExplainerView regenerateImage(UUID explainerId, String slideId) {
		Explainer e = load(explainerId);
		requireReview(e);
		if (e.manuscript().slides().stream().noneMatch(s -> s.id().equals(slideId) && s.photo() != null)) {
			throw new NotFoundException("photo slide", slideId);
		}
		var previous = images.latestForSlide(explainerId, slideId);
		int next = previous.map(i -> i.attempt() + 1).orElse(1);
		if (next > 3) {
			throw new DomainException("EXPLAINER_PHOTO_LIMIT", "at most three photo attempts");
		}
		previous.filter(i -> i.status() == ExplainerImage.Status.READY || i.status() == ExplainerImage.Status.ACCEPTED)
				.ifPresent(i -> { i.reject(); images.update(i); });
		if (e.status() == ExplainerStatus.APPROVED) { e.imageChanged(); repo.update(e); }
		createImage(explainerId, slideId, next);
		return view(load(explainerId));
	}

	@Override
	@Transactional
	public ExplainerView removePhotoSlide(UUID explainerId, String slideId) {
		Explainer e = load(explainerId);
		requireReview(e);
		if (e.manuscript().slides().stream().noneMatch(s -> s.id().equals(slideId) && s.photo() != null)) {
			throw new NotFoundException("photo slide", slideId);
		}
		var slides = new ArrayList<SlideDraft>();
		for (SlideDraft s : e.manuscript().slides()) {
			if (!s.id().equals(slideId)) {
				slides.add(new SlideDraft(s.id(), slides.size() + 1, s.kind(), s.title(), s.sentences(), s.diagram(), s.photo(),
						s.labelEn()));
			}
			else if (s.kind() != SlideKind.PHOTO) {
				// a page that only borrowed a picture keeps its text and loses the photo
				slides.add(new SlideDraft(s.id(), slides.size() + 1, s.kind(), s.title(), s.sentences(), s.diagram(), null,
						s.labelEn()));
			}
		}
		var m = e.manuscript();
		e.edit(m.withSlides(slides));
		repo.update(e);
		return view(load(explainerId));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<InputStream> imageContent(UUID imageId) {
		return images.findById(imageId).filter(i -> i.storageKey() != null)
				.flatMap(i -> storage.read(new StorageKey(i.storageKey())));
	}

	@Override
	@Transactional
	public ExplainerView requestPhotoCheck(UUID id) {
		Explainer e = load(id);
		requireReview(e);
		List<String> unchecked = uncheckedPhotos(e).stream().map(i -> i.id().toString()).sorted().toList();
		if (!unchecked.isEmpty()) {
			// the same photos, the same job: asking twice never pays twice
			jobs.enqueue(new JobRequest(JobType.CHECK_EXPLAINER_IMAGES, "EXPLAINER_PHOTO_CHECK:" + id + ":"
					+ Hashes.sha256(String.join(",", unchecked).getBytes(java.nio.charset.StandardCharsets.UTF_8)).substring(0, 32),
					null, "explainer", id, null, 10, false, null));
		}
		return view(e);
	}

	/** The newest photo of each photo page that is ready and has not been looked at. */
	List<ExplainerImage> uncheckedPhotos(Explainer e) {
		if (e.manuscript() == null) {
			return List.of();
		}
		return e.manuscript().slides().stream().filter(s -> s.photo() != null)
			.flatMap(s -> images.latestForSlide(e.id(), s.id()).stream())
			.filter(i -> i.status() == ExplainerImage.Status.READY && i.quality() == null).toList();
	}

	public boolean ownsImage(UUID explainerId, UUID imageId) {
		return images.findById(imageId).filter(i -> i.explainerId().equals(explainerId)).isPresent();
	}

	private static void requireReview(Explainer e) {
		if (e.status() != ExplainerStatus.REVIEW && e.status() != ExplainerStatus.APPROVED) {
			throw new DomainException("EXPLAINER_INVALID_STATE", "state is " + e.status());
		}
	}

	void createImage(UUID explainerId, String slideId, int attempt) {
		ExplainerImage image = ExplainerImage.start(explainerId, slideId, attempt, clock);
		var job = jobs.enqueue(new JobRequest(JobType.GENERATE_EXPLAINER_IMAGE,
				"EXPLAINER_IMAGE:" + image.id(), null, "explainer_image", image.id(), null, 10, false, null));
		images.insert(image, job.id());
	}

	/** Every request gets its own key: the same piece may be written or checked again later on purpose. */
	void enqueue(JobType type, UUID id) {
		jobs.enqueue(new JobRequest(type, type + ":" + id + ":" + clock.millis(), null, "explainer", id, null, 10, false,
				null));
	}

	private Explainer load(UUID id) {
		return repo.findById(id).orElseThrow(() -> new NotFoundException("explainer", id));
	}

	ExplainerView view(Explainer e) {
		Map<String, ExplainerView.FindingView> findings = new LinkedHashMap<>();
		if (e.verification() != null) {
			e.verification().byItem(e.manuscript()).forEach((item, f) -> findings.put(item,
					new ExplainerView.FindingView(f.verdict().name(), f.reason(), f.suggestedCorrection())));
		}
		Map<String, ExplainerView.DecisionView> decisions = new LinkedHashMap<>();
		e.decisions().forEach((k, d) -> decisions.put(k, new ExplainerView.DecisionView(d.textHash(), d.choice().name())));
		boolean stale = e.verification() != null && e.manuscript() != null
				&& !e.verification().manuscriptHash().equals(e.manuscript().hash());
		return new ExplainerView(e.id(), e.status().name(), e.topic(), e.garmentId(),
				e.manuscript() == null ? null : toView(e.manuscript()), findings, decisions, e.pendingItems(), stale,
				e.failure(), e.version(), e.updatedAt(), e.photos(), imagesFor(e));
	}

	private List<ExplainerView.ImageView> imagesFor(Explainer e) {
		if (e.manuscript() == null) {
			return List.of();
		}
		return e.manuscript().slides().stream().filter(s -> s.photo() != null)
				.flatMap(s -> images.latestForSlide(e.id(), s.id()).stream())
				.map(i -> new ExplainerView.ImageView(i.slideId(), i.id(), i.status().name(), i.attempt(), i.failure(),
						i.quality() == null ? null : i.quality().name(), i.qualityNote())).toList();
	}

	static ManuscriptView toView(Manuscript m) {
		List<ManuscriptView.Slide> slides = new ArrayList<>();
		for (SlideDraft s : m.slides()) {
			DiagramSpec d = s.diagram();
			slides.add(new ManuscriptView.Slide(s.id(), s.position(), s.kind().name(), s.title(),
					s.sentences().stream().map(t -> new ManuscriptView.Sentence(t.id(), t.text(), t.kind().name())).toList(),
					new ManuscriptView.Diagram(d.kind().name(), d.weavePreset(), d.columns(),
							d.rows().stream().map(r -> new ManuscriptView.Row(r.label(), r.cells())).toList(),
							d.steps().stream().map(st -> new ManuscriptView.Step(st.label(), st.detail())).toList()),
					s.photo() == null ? null : new ManuscriptView.Photo(s.photo().purpose().name(), s.photo().briefEn()),
					s.labelEn()));
		}
		return new ManuscriptView(m.topic(), m.titleKo(), m.titleEn(), slides, m.genre().name(), m.caption());
	}

	static Manuscript toDomain(ManuscriptView v) {
		if (v == null || v.slides() == null) {
			throw new DomainException("EXPLAINER_INVALID_MANUSCRIPT", "a manuscript with slides is required");
		}
		try {
			List<SlideDraft> slides = new ArrayList<>();
			for (ManuscriptView.Slide s : v.slides()) {
				ManuscriptView.Diagram d = s.diagram();
				DiagramSpec diagram = d == null ? new DiagramSpec(DiagramSpec.Kind.NONE, null, List.of(), List.of(), List.of())
						: new DiagramSpec(DiagramSpec.Kind.valueOf(d.kind()), d.weavePreset(), nullToEmpty(d.columns()),
								nullToEmpty(d.rows()).stream().map(r -> new DiagramSpec.Row(r.label(), nullToEmpty(r.cells()))).toList(),
								nullToEmpty(d.steps()).stream().map(st -> new DiagramSpec.Step(st.label(), st.detail())).toList());
				slides.add(new SlideDraft(s.id(), s.position(), SlideKind.valueOf(s.kind()), s.title(),
						nullToEmpty(s.sentences()).stream()
							.map(t -> new Sentence(t.id(), t.text(), Sentence.Kind.valueOf(t.kind())))
							.toList(),
						diagram, s.photo() == null ? null
								: new com.aifashion.explainer.domain.PhotoSpec(
										com.aifashion.explainer.domain.PhotoSpec.Purpose.valueOf(s.photo().purpose()), s.photo().briefEn()),
						s.labelEn()));
			}
			return new Manuscript(v.topic(), v.titleKo(), v.titleEn(), slides,
					v.genre() == null ? null : com.aifashion.explainer.domain.Genre.valueOf(v.genre()), v.caption());
		}
		catch (IllegalArgumentException | NullPointerException e) {
			throw new DomainException("EXPLAINER_INVALID_MANUSCRIPT", e.getMessage());
		}
	}

	private static <T> List<T> nullToEmpty(List<T> list) {
		return list == null ? List.of() : list;
	}

}
