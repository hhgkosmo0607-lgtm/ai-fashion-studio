package com.aifashion.messenger.application;

import java.time.Clock;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.explainer.api.ManuscriptView;
import com.aifashion.messenger.application.port.ChatMemory;
import com.aifashion.messenger.application.port.TopicPool;
import com.aifashion.messenger.application.port.TopicPool.Lane;
import com.aifashion.messenger.domain.AutoReview;
import com.aifashion.platform.DomainException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes a piece on request without asking back (docs/TRACKS.md): "/post" in Telegram or the button in the web app
 * takes the next topic from the pool, or the topic given with the request; the piece is written, its findings are
 * settled by rule, its photos used, and it is approved. Making and sending the carousel is the explainer chat's
 * normal path; a person looks at the result in Telegram and posts it by hand.
 */
@Service
public class AutoMaker {

	/** Photo allowance of an automatic piece: nearly every page. */
	static final int PHOTOS = 14;

	private final TopicPool pool;
	private final Explainers explainers;
	private final ChatMemory memory;
	private final Clock clock;

	AutoMaker(TopicPool pool, Explainers explainers, ChatMemory memory, Clock clock) {
		this.pool = pool;
		this.explainers = explainers;
		this.memory = memory;
		this.clock = clock;
	}

	/** The topic pool as the web app shows it. */
	public List<TopicPool.Topic> topics() {
		return pool.topics();
	}

	/** The automatic pieces made so far, newest first. */
	public List<TopicPool.Piece> pieces(int limit) {
		return pool.recent(limit);
	}

	/**
	 * @param lane the name of a {@link Lane}
	 * @throws DomainException AUTO_TOPIC for a topic outside 2 to 200 characters or an unknown lane
	 */
	public void addTopic(String lane, String topic) {
		String stripped = topic == null ? "" : topic.strip();
		if (stripped.length() < 2 || stripped.length() > 200) {
			throw new DomainException("AUTO_TOPIC", "a topic has 2 to 200 characters");
		}
		Lane parsed;
		try {
			parsed = Lane.valueOf(lane);
		}
		catch (IllegalArgumentException | NullPointerException e) {
			throw new DomainException("AUTO_TOPIC", "unknown lane");
		}
		pool.add(parsed, stripped);
	}

	public void removeTopic(UUID id) {
		pool.remove(id);
	}

	/** @param topic the piece's topic; null when it was taken from the pool and the pool was empty */
	public record Started(UUID explainerId, String topic) {
	}

	/**
	 * @param topic the topic to write about, or blank to take the next one from the pool
	 * @param chatId the chat that asked and gets the result, or null (started in the web app)
	 * @return empty when no topic was given and the pool is empty
	 * @throws DomainException AUTO_BUSY while another automatic piece is being written or checked. Taking the topic
	 *         and asking for the writing happen in one transaction, so a failure leaves the topic unused
	 */
	@Transactional
	public Optional<Started> start(String topic, Long chatId) {
		// one at a time: a "/post" delivered again after a restart, or a second tap, would write the same piece twice
		boolean busy = pool.recent(5).stream().map(p -> explainers.find(p.explainerId()))
			.flatMap(Optional::stream).anyMatch(v -> "WRITING".equals(v.status()) || "VERIFYING".equals(v.status()));
		if (busy) {
			throw new DomainException("AUTO_BUSY", "an automatic piece is still being written");
		}
		Optional<TopicPool.Topic> fromPool = topic == null || topic.isBlank() ? nextTopic() : Optional.empty();
		if ((topic == null || topic.isBlank()) && fromPool.isEmpty()) {
			return Optional.empty();
		}
		String subject = fromPool.map(TopicPool.Topic::topic).orElseGet(() -> topic.strip());
		ExplainerView created = explainers.create(subject, null, PHOTOS);
		pool.remember(created.id(), fromPool.map(TopicPool.Topic::lane).orElse(null));
		fromPool.ifPresent(t -> pool.markUsed(t.id(), clock.instant().atZone(ZoneId.systemDefault()).toLocalDate(), created.id()));
		explainers.requestWriting(created.id());
		if (chatId != null) {
			memory.rememberExplainer(created.id(), chatId);
		}
		return Optional.of(new Started(created.id(), subject));
	}

	/** The lanes take turns (outfit, history, curiosity); an empty lane is skipped. */
	private Optional<TopicPool.Topic> nextTopic() {
		Lane last = pool.recent(20).stream().map(TopicPool.Piece::lane).filter(java.util.Objects::nonNull).findFirst()
			.orElse(Lane.CURIOSITY);
		for (int step = 1; step <= Lane.values().length; step++) {
			var topic = pool.next(Lane.values()[(last.ordinal() + step) % Lane.values().length]);
			if (topic.isPresent()) {
				return topic;
			}
		}
		return Optional.empty();
	}

	public boolean owns(UUID explainerId) {
		return pool.automatic(explainerId);
	}

	public enum Outcome { WAITING, STOPPED, APPROVED }

	/** @param note what was done, or why a person is needed */
	public record Review(Outcome outcome, String note) {
	}

	/**
	 * Settles a piece in REVIEW by rule (AutoReview) and approves it. Waits while photos are still being made;
	 * stops, changing nothing further, when a line is marked wrong or a step is refused.
	 */
	public Review review(ExplainerView v) {
		if (v.images() != null && v.images().stream().anyMatch(image -> "GENERATING".equals(image.status()))) {
			return new Review(Outcome.WAITING, "");
		}
		// nobody chooses the photos of an automatic piece, so each is looked at once for visible defects first
		if (v.images() != null && v.images().stream().anyMatch(image -> "READY".equals(image.status()) && image.quality() == null)) {
			try {
				explainers.requestPhotoCheck(v.id());
				return new Review(Outcome.WAITING, "");
			}
			catch (DomainException e) {
				return new Review(Outcome.STOPPED, "자동 검토를 끝내지 못했어요");
			}
		}
		List<AutoReview.Action> actions = AutoReview.decide(items(v));
		if (AutoReview.stops(actions)) {
			return new Review(Outcome.STOPPED, "틀림으로 표시된 내용이 있어요");
		}
		try {
			List<AutoReview.Rewrite> rewrites = actions.stream().filter(AutoReview.Rewrite.class::isInstance)
				.map(AutoReview.Rewrite.class::cast).toList();
			if (!rewrites.isEmpty()) {
				explainers.edit(v.id(), rewritten(v.manuscript(), rewrites));
				rewrites.forEach(r -> explainers.decide(v.id(), r.itemId(), "EDIT"));
			}
			int deleted = 0;
			int kept = 0;
			for (AutoReview.Action action : actions) {
				if (action instanceof AutoReview.Delete) {
					explainers.decide(v.id(), action.itemId(), "DELETE");
					deleted++;
				}
				else if (action instanceof AutoReview.Keep) {
					explainers.decide(v.id(), action.itemId(), "KEEP_CONFIRMED");
					kept++;
				}
			}
			Photos settled = settlePhotos(v.id());
			explainers.approve(v.id(), true);
			return new Review(Outcome.APPROVED, "자동 검토: 고침 %d, 뺌 %d, 그대로 %d, 사진 %d장".formatted(rewrites.size(), deleted, kept, settled.used())
					+ (settled.dropped() > 0 ? ", 품질 검사로 뺀 사진 %d장".formatted(settled.dropped()) : ""));
		}
		catch (DomainException | IllegalArgumentException e) {
			return new Review(Outcome.STOPPED, "자동 검토를 끝내지 못했어요");
		}
	}

	private record Photos(int used, int dropped) {
	}

	/** Nobody picks photos in the chat: the ones that are there are used, the ones that failed leave with their page. */
	private Photos settlePhotos(UUID explainerId) {
		int used = 0;
		int dropped = 0;
		for (ExplainerView.ImageView image : explainers.find(explainerId).orElseThrow().images()) {
			if ("READY".equals(image.status()) && "FAIL".equals(image.quality())) {
				explainers.removePhotoSlide(explainerId, image.slideId());
				dropped++;
			}
			else if ("READY".equals(image.status())) {
				explainers.acceptImage(explainerId, image.imageId());
				used++;
			}
			else if ("FAILED".equals(image.status())) {
				explainers.removePhotoSlide(explainerId, image.slideId());
			}
		}
		return new Photos(used, dropped);
	}

	/**
	 * "이대로 완성" in the chat, after a person settled what the rules could not: the photos are settled as in
	 * {@link #review} and the piece is approved.
	 *
	 * @throws DomainException PHOTOS_NOT_READY while photos are still being made; otherwise whatever approval refuses
	 */
	public void finish(UUID explainerId) {
		ExplainerView v = explainers.find(explainerId).orElseThrow(() -> new DomainException("EXPLAINER_NOT_FOUND", "no such piece"));
		if (v.images() != null && v.images().stream().anyMatch(image -> "GENERATING".equals(image.status()))) {
			throw new DomainException("PHOTOS_NOT_READY", "photos are still being made");
		}
		if (v.images() != null) {
			settlePhotos(explainerId);
		}
		explainers.approve(explainerId, true);
	}

	private static List<AutoReview.Item> items(ExplainerView v) {
		List<AutoReview.Item> items = new ArrayList<>();
		for (String id : v.pending()) {
			var finding = v.findings().get(id);
			boolean sentence = false;
			boolean myth = false;
			boolean only = false;
			for (ManuscriptView.Slide slide : v.manuscript().slides()) {
				for (int i = 0; i < slide.sentences().size(); i++) {
					if (slide.sentences().get(i).id().equals(id)) {
						sentence = true;
						myth = "MYTH".equals(slide.kind()) && i == 0;
						only = slide.sentences().size() == 1;
					}
				}
			}
			items.add(new AutoReview.Item(id, finding == null ? null : finding.verdict(),
					finding == null ? null : finding.suggestedCorrection(), sentence, myth, only));
		}
		return items;
	}

	private static ManuscriptView rewritten(ManuscriptView m, List<AutoReview.Rewrite> rewrites) {
		List<ManuscriptView.Slide> slides = m.slides().stream().map(slide -> new ManuscriptView.Slide(slide.id(), slide.position(),
				slide.kind(), slide.title(), slide.sentences().stream().map(sentence -> rewrites.stream()
					.filter(r -> r.itemId().equals(sentence.id())).findFirst()
					.map(r -> new ManuscriptView.Sentence(sentence.id(), r.text(), sentence.kind())).orElse(sentence)).toList(),
				slide.diagram(), slide.photo(), slide.labelEn())).toList();
		return new ManuscriptView(m.topic(), m.titleKo(), m.titleEn(), slides, m.genre(), m.caption());
	}
}
