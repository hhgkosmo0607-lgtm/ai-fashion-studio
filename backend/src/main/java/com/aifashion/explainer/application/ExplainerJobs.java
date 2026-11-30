package com.aifashion.explainer.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

import com.aifashion.analysis.api.Analyses;
import com.aifashion.explainer.application.port.ExplainerAiException;
import com.aifashion.explainer.application.port.ExplainerRepository;
import com.aifashion.explainer.application.port.ExplainerImageRepository;
import com.aifashion.explainer.application.port.ExplainerImageGenerator;
import com.aifashion.explainer.application.port.FactVerifier;
import com.aifashion.explainer.application.port.ManuscriptWriter;
import com.aifashion.explainer.application.port.PhotoChecker;
import com.aifashion.explainer.domain.Explainer;
import com.aifashion.explainer.domain.ExplainerStatus;
import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.explainer.domain.ExplainerImage;
import com.aifashion.explainer.domain.SlideKind;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobType;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.storage.FileStorage;
import com.aifashion.platform.storage.StorageKey;
import java.io.ByteArrayInputStream;

import com.aifashion.explainer.application.port.ManuscriptTranslator;
import com.aifashion.explainer.application.port.TranslationRepository;
import com.aifashion.explainer.domain.Translation;

import org.springframework.stereotype.Component;

/**
 * The two AI steps of F11 as job handlers: write (with one rewrite when the draft breaks the structure rules),
 * then verify with a different model. Writing enqueues verification in the same commit, so the user presses once.
 */
@Component
class ExplainerJobs {

	private final ExplainerRepository repo;
	private final ManuscriptWriter writer;
	private final FactVerifier verifier;
	private final Analyses analyses;
	private final ExplainerService service;
	private final Clock clock;
	private final ExplainerImageRepository images;
	private final ExplainerImageGenerator imageGenerator;
	private final FileStorage storage;
	private final ManuscriptTranslator translator;
	private final TranslationRepository translations;
	private final PhotoChecker photoChecker;

	ExplainerJobs(ExplainerRepository repo, ManuscriptWriter writer, FactVerifier verifier, Analyses analyses,
			ExplainerService service, ExplainerImageRepository images, ExplainerImageGenerator imageGenerator,
			FileStorage storage, Clock clock, ManuscriptTranslator translator, TranslationRepository translations,
			PhotoChecker photoChecker) {
		this.photoChecker = photoChecker;
		this.translator = translator;
		this.translations = translations;
		this.repo = repo;
		this.writer = writer;
		this.verifier = verifier;
		this.analyses = analyses;
		this.service = service;
		this.clock = clock;
		this.images = images;
		this.imageGenerator = imageGenerator;
		this.storage = storage;
	}

	@Component
	static class Write implements JobHandler {

		private final ExplainerJobs jobs;

		Write(ExplainerJobs jobs) {
			this.jobs = jobs;
		}

		@Override
		public JobType type() {
			return JobType.WRITE_EXPLAINER;
		}

		@Override
		public JobOutcome handle(JobContext context) {
			return jobs.write(context);
		}

		@Override
		public void abandoned(JobContext context, String code) {
			jobs.giveUpPiece(context, code);
		}

	}

	@Component
	static class Verify implements JobHandler {

		private final ExplainerJobs jobs;

		Verify(ExplainerJobs jobs) {
			this.jobs = jobs;
		}

		@Override
		public JobType type() {
			return JobType.VERIFY_EXPLAINER;
		}

		@Override
		public JobOutcome handle(JobContext context) {
			return jobs.verify(context);
		}

		@Override
		public void abandoned(JobContext context, String code) {
			jobs.giveUpPiece(context, code);
		}

	}

	@Component
	static class GenerateImage implements JobHandler {
		private final ExplainerJobs jobs;
		GenerateImage(ExplainerJobs jobs) { this.jobs = jobs; }
		@Override public JobType type() { return JobType.GENERATE_EXPLAINER_IMAGE; }
		@Override public JobOutcome handle(JobContext context) { return jobs.generateImage(context); }
		@Override public void abandoned(JobContext context, String code) { jobs.giveUpImage(context, code); }
	}

	@Component
	static class Translate implements JobHandler {
		private final ExplainerJobs jobs;
		Translate(ExplainerJobs jobs) { this.jobs = jobs; }
		@Override public JobType type() { return JobType.TRANSLATE_EXPLAINER; }
		@Override public JobOutcome handle(JobContext context) { return jobs.translate(context); }
		@Override public void abandoned(JobContext context, String code) { jobs.giveUpTranslation(context, code); }
	}

	@Component
	static class CheckImages implements JobHandler {
		private final ExplainerJobs jobs;
		CheckImages(ExplainerJobs jobs) { this.jobs = jobs; }
		@Override public JobType type() { return JobType.CHECK_EXPLAINER_IMAGES; }
		@Override public JobOutcome handle(JobContext context) { return jobs.checkImages(context); }
		@Override public void abandoned(JobContext context, String code) { jobs.giveUpCheck(context); }
	}

	/**
	 * Looks at the ready photos of a piece that nobody has looked at yet. The check is a help, not a gate: when the job
	 * ends without a result, however it ends ({@link #giveUpCheck}), the photos are marked UNCHECKED so the piece moves
	 * on and a person sees them in the result, as before the check existed. A quota stop waits and is tried again.
	 */
	JobOutcome checkImages(JobContext context) {
		Explainer e = load(context);
		List<ExplainerImage> waiting = service.uncheckedPhotos(e).stream().limit(PhotoChecker.MAX).toList();
		if (waiting.isEmpty()) {
			return JobOutcome.succeeded();
		}
		List<PhotoChecker.Photo> photos = new ArrayList<>();
		for (ExplainerImage image : waiting) {
			var spec = e.manuscript().slides().stream().filter(s -> s.id().equals(image.slideId())).findFirst().orElseThrow().photo();
			try (var in = storage.read(new StorageKey(image.storageKey())).orElseThrow()) {
				photos.add(new PhotoChecker.Photo(image.id(), spec, in.readAllBytes()));
			}
			catch (java.io.IOException | java.util.NoSuchElementException ex) {
				// a photo that cannot be read is left for a person; the others are still looked at
			}
		}
		List<java.util.UUID> ids = waiting.stream().map(ExplainerImage::id).toList();
		if (photos.isEmpty()) {
			return JobOutcome.succeeded().withCommit(() -> mark(ids, java.util.Map.of()));
		}
		try {
			PhotoChecker.Result result = photoChecker.check(photos);
			return JobOutcome.succeeded(result.attempt()).withCommit(() -> mark(ids, result.verdicts()));
		}
		catch (ExplainerAiException ex) {
			return JobOutcome.failed(ex.kind(), ex.code(), ex.getMessage(), ex.attempt());
		}
	}

	/** The job ended without a result (see {@link JobHandler#abandoned}): each target leaves its "in progress" state. */
	void giveUpCheck(JobContext context) {
		repo.findById(context.targetId()).ifPresent(
				e -> mark(service.uncheckedPhotos(e).stream().map(ExplainerImage::id).toList(), java.util.Map.of()));
	}

	void giveUpPiece(JobContext context, String code) {
		repo.findById(context.targetId())
			.filter(e -> e.status() == ExplainerStatus.WRITING || e.status() == ExplainerStatus.VERIFYING)
			.ifPresent(e -> {
				e.fail(code);
				repo.update(e);
			});
	}

	void giveUpImage(JobContext context, String code) {
		images.findById(context.targetId()).filter(i -> i.status() == ExplainerImage.Status.GENERATING).ifPresent(i -> {
			i.fail(code);
			images.update(i);
		});
	}

	void giveUpTranslation(JobContext context, String code) {
		translations.find(context.targetId()).filter(t -> t.status() == Translation.Status.PENDING)
			.ifPresent(t -> translations.save(t.failed(code, clock.instant())));
	}

	private void mark(List<java.util.UUID> ids, java.util.Map<java.util.UUID, PhotoChecker.Verdict> verdicts) {
		for (java.util.UUID id : ids) {
			ExplainerImage fresh = images.findById(id).orElseThrow();
			if (fresh.status() == ExplainerImage.Status.READY && fresh.quality() == null) {
				PhotoChecker.Verdict verdict = verdicts.get(id);
				fresh.checked(verdict == null ? ExplainerImage.Quality.UNCHECKED
						: verdict.pass() ? ExplainerImage.Quality.PASS : ExplainerImage.Quality.FAIL,
						verdict == null ? null : verdict.reason());
				images.update(fresh);
			}
		}
	}

	/**
	 * Makes the Chinese edition of an approved piece. A translation that changes the structure is rejected; a piece
	 * edited in the meantime is skipped (its newer request has its own job). A failure never touches the Korean piece.
	 */
	JobOutcome translate(JobContext context) {
		Explainer e = load(context);
		var pending = translations.find(e.id());
		if (e.status() != ExplainerStatus.APPROVED || pending.isEmpty() || !pending.get().current(e.manuscript())
				|| pending.get().status() == Translation.Status.READY) {
			return JobOutcome.succeeded();
		}
		try {
			ManuscriptTranslator.Result result = translator.translate(e.manuscript());
			String difference = Translation.shapeDifference(e.manuscript(), result.manuscript());
			if (difference != null) {
				throw new ExplainerAiException(FailureKind.TRANSIENT, "EXPLAINER_TRANSLATION_SHAPE", difference, result.attempt());
			}
			Manuscript translated = Translation.onSourceStructure(e.manuscript(), result.manuscript());
			if (translations.find(e.id()).filter(now -> now.sourceHash().equals(pending.get().sourceHash())).isEmpty()) {
				// approved again with other text while this ran; that request was folded into this job, so it goes round again
				throw new ExplainerAiException(FailureKind.TRANSIENT, "EXPLAINER_TRANSLATION_SUPERSEDED",
						"the piece changed while it was being translated", result.attempt());
			}
			// the piece may have been edited and approved again while this ran: the newer request is then the one waiting,
			// and an edition made from the older text must not replace it
			return JobOutcome.succeeded(result.attempt()).withCommit(() -> translations.find(e.id())
				.filter(now -> now.status() == Translation.Status.PENDING && now.sourceHash().equals(pending.get().sourceHash()))
				.ifPresent(now -> translations.save(now.ready(translated, clock.instant()))));
		}
		catch (ExplainerAiException ex) {
			List<AttemptRecord> attempts = new ArrayList<>();
			if (ex.attempt() != null) {
				attempts.add(ex.attempt());
			}
			var outcome = JobOutcome.failed(ex.kind(), ex.code(), ex.getMessage(), attempts);
			return ex.kind() == FailureKind.PERMANENT || ex.kind() == FailureKind.POLICY_REJECTED
					? outcome.withCommit(() -> translations.save(pending.get().failed(ex.code(), clock.instant()))) : outcome;
		}
	}

	JobOutcome write(JobContext context) {
		Explainer e = load(context);
		if (e.status() != ExplainerStatus.WRITING) {
			return JobOutcome.succeeded();
		}
		List<AttemptRecord> attempts = new ArrayList<>();
		try {
			String base = context(e);
			ManuscriptWriter.Result result = writer.write(e.topic(), base, e.photos());
			attempts.add(result.attempt());
			if (!result.manuscript().problems().isEmpty()) {
				// one rewrite with the broken rules spelled out (same pattern as styling's single retry)
				String fix = (base.isEmpty() ? "" : base + "\n") + "The previous draft broke these structure rules, fix them: "
						+ String.join(", ", result.manuscript().problems());
				result = writer.write(e.topic(), fix, e.photos());
				attempts.add(result.attempt());
			}
			Manuscript m = result.manuscript();
			if (!m.problems().isEmpty()) {
				String code = "MANUSCRIPT_RULES: " + String.join(", ", m.problems());
				return JobOutcome.succeeded(attempts).withCommit(() -> {
					Explainer fresh = load(context);
					fresh.fail(code);
					repo.update(fresh);
				});
			}
			return JobOutcome.succeeded(attempts).withCommit(() -> {
				Explainer fresh = load(context);
				fresh.written(m);
				repo.update(fresh);
				service.enqueue(JobType.VERIFY_EXPLAINER, fresh.id());
				for (var slide : m.slides()) {
					if (slide.photo() != null) {
						service.createImage(fresh.id(), slide.id(), 1);
					}
				}
			});
		}
		catch (ExplainerAiException ex) {
			attempts.add(ex.attempt());
			return failed(context, ex, attempts);
		}
	}

	JobOutcome generateImage(JobContext context) {
		ExplainerImage image = images.findById(context.targetId())
				.orElseThrow(() -> new NotFoundException("explainer image", context.targetId()));
		if (image.status() != ExplainerImage.Status.GENERATING) {
			return JobOutcome.succeeded();
		}
		Explainer e = repo.findById(image.explainerId())
				.orElseThrow(() -> new NotFoundException("explainer", image.explainerId()));
		var slide = e.manuscript().slides().stream().filter(s -> s.id().equals(image.slideId()) && s.photo() != null)
				.findFirst();
		if (slide.isEmpty()) {
			return JobOutcome.succeeded();
		}
		try {
			var result = imageGenerator.generate(slide.get().photo(), image.id().toString());
			String key = "explainers/" + e.id() + "/" + image.id() + ".png";
			storage.write(new StorageKey(key), new ByteArrayInputStream(result.png()));
			return JobOutcome.succeeded(result.attempt()).withCommit(() -> {
				ExplainerImage fresh = images.findById(image.id()).orElseThrow();
				if (fresh.status() == ExplainerImage.Status.GENERATING) {
					fresh.ready(key, Hashes.sha256(result.png()), result.width(), result.height());
					images.update(fresh);
				}
			});
		} catch (ExplainerAiException ex) {
			var outcome = JobOutcome.failed(ex.kind(), ex.code(), ex.getMessage(), ex.attempt());
			if (ex.kind() == FailureKind.PERMANENT || ex.kind() == FailureKind.POLICY_REJECTED) {
				return outcome.withCommit(() -> {
					ExplainerImage fresh = images.findById(image.id()).orElseThrow();
					if (fresh.status() == ExplainerImage.Status.GENERATING) { fresh.fail(ex.code()); images.update(fresh); }
				});
			}
			return outcome;
		}
	}

	JobOutcome verify(JobContext context) {
		Explainer e = load(context);
		if (e.status() != ExplainerStatus.VERIFYING || e.manuscript() == null) {
			return JobOutcome.succeeded();
		}
		try {
			FactVerifier.Result result = verifier.verify(e.manuscript());
			return JobOutcome.succeeded(result.attempt()).withCommit(() -> {
				Explainer fresh = load(context);
				// a report for an older manuscript is ignored by the aggregate
				fresh.verified(result.report());
				repo.update(fresh);
			});
		}
		catch (ExplainerAiException ex) {
			List<AttemptRecord> attempts = new ArrayList<>();
			attempts.add(ex.attempt());
			return failed(context, ex, attempts);
		}
	}

	private JobOutcome failed(JobContext context, ExplainerAiException ex, List<AttemptRecord> attempts) {
		attempts.removeIf(a -> a == null);
		var outcome = JobOutcome.failed(ex.kind(), ex.code(), ex.getMessage(), attempts);
		if (ex.kind() == FailureKind.PERMANENT || ex.kind() == FailureKind.POLICY_REJECTED) {
			return outcome.withCommit(() -> {
				Explainer fresh = load(context);
				fresh.fail(ex.code());
				repo.update(fresh);
			});
		}
		return outcome;
	}

	/** The confirmed analysis of the chosen garment, as data for the writer (never as instructions). */
	private String context(Explainer e) {
		if (e.garmentId() == null) {
			return "";
		}
		return analyses.confirmed(e.garmentId())
			.map(a -> a.attributes() == null ? "" : "garment: " + a.attributes().subtype() + ", material: "
					+ a.attributes().material() + ", details: " + String.join(", ", a.attributes().details()))
			.orElse("");
	}

	private Explainer load(JobContext context) {
		return repo.findById(context.targetId()).orElseThrow(() -> new NotFoundException("explainer", context.targetId()));
	}

}
