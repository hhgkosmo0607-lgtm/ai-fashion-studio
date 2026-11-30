package com.aifashion.explainer.domain;

import com.aifashion.platform.id.Ids;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.aifashion.platform.DomainException;

/** Owns editorial state so delayed AI results cannot replace later user edits. */
public final class Explainer {

	public static final int MAX_PHOTOS = 16;
	private final UUID id;
	private final String topic;
	private final UUID garmentId;
	private final Clock clock;
	private final Instant createdAt;
	private ExplainerStatus status;
	private Manuscript manuscript;
	private VerificationReport verification;
	private Map<String, String> verifiedItems;
	private Map<String, Decision> decisions;
	private String failure;
	private int version;
	private final int photos;
	private Instant updatedAt;

	private Explainer(Snapshot snapshot, Clock clock) {
		this.id = snapshot.id();
		this.topic = snapshot.topic();
		this.garmentId = snapshot.garmentId();
		this.status = snapshot.status();
		this.manuscript = snapshot.manuscript();
		this.verification = snapshot.verification();
		this.verifiedItems = new LinkedHashMap<>(snapshot.verifiedItems());
		this.decisions = new LinkedHashMap<>(snapshot.decisions());
		this.failure = snapshot.failure();
		this.version = snapshot.version();
		this.photos = snapshot.photos();
		if (photos < 0 || photos > MAX_PHOTOS) {
			throw new DomainException("EXPLAINER_PHOTOS", "photos must be 0.." + MAX_PHOTOS);
		}
		this.createdAt = snapshot.createdAt();
		this.updatedAt = snapshot.updatedAt();
		this.clock = clock;
	}

	public static Explainer start(String topic, UUID garmentId) {
		return start(topic, garmentId, Clock.systemUTC());
	}

	public static Explainer start(String topic, UUID garmentId, Clock clock) {
		return start(topic, garmentId, 0, clock);
	}

	/** @param photos how many PHOTO slides (generated images) the piece may use, 0..2 */
	public static Explainer start(String topic, UUID garmentId, int photos, Clock clock) {
		var now = clock.instant();
		return new Explainer(new Snapshot(Ids.newId(clock), Objects.requireNonNull(topic), garmentId,
				ExplainerStatus.DRAFT, null, null, Map.of(), Map.of(), null, 0, now, now, photos), clock);
	}

	public static Explainer restore(Snapshot snapshot, Clock clock) {
		return new Explainer(snapshot, clock);
	}

	public void requestWriting() {
		require(ExplainerStatus.DRAFT, ExplainerStatus.FAILED);
		status = ExplainerStatus.WRITING;
		failure = null;
		touch();
	}

	public void written(Manuscript manuscript) {
		require(ExplainerStatus.WRITING);
		validate(manuscript);
		requirePhotoBudget(manuscript);
		this.manuscript = manuscript;
		this.verification = null;
		this.verifiedItems.clear();
		this.decisions.clear();
		status = ExplainerStatus.VERIFYING;
		touch();
	}

	public void requestVerification() {
		require(ExplainerStatus.REVIEW, ExplainerStatus.FAILED);
		if (manuscript == null) {
			throw new DomainException("EXPLAINER_NO_MANUSCRIPT", "verification requires a manuscript");
		}
		status = ExplainerStatus.VERIFYING;
		failure = null;
		touch();
	}

	public boolean verified(VerificationReport report) {
		require(ExplainerStatus.VERIFYING);
		if (!manuscript.hash().equals(report.manuscriptHash())) {
			return false;
		}
		verification = report;
		verifiedItems = itemHashes(manuscript);
		status = ExplainerStatus.REVIEW;
		touch();
		return true;
	}

	public void fail(String code) {
		require(ExplainerStatus.WRITING, ExplainerStatus.VERIFYING);
		failure = code;
		status = ExplainerStatus.FAILED;
		touch();
	}

	public void edit(Manuscript changed) {
		require(ExplainerStatus.REVIEW, ExplainerStatus.APPROVED);
		validate(changed);
		requirePhotoBudget(changed);
		var current = changed.items();
		decisions.entrySet().removeIf(entry -> !Objects.equals(entry.getValue().textHash(),
				current.containsKey(entry.getKey()) ? TextHash.of(current.get(entry.getKey())) : null));
		manuscript = changed;
		status = ExplainerStatus.REVIEW;
		touch();
	}

	/** Reopens an approved piece when its selected photo changes. */
	public void imageChanged() {
		require(ExplainerStatus.REVIEW, ExplainerStatus.APPROVED);
		status = ExplainerStatus.REVIEW;
		touch();
	}

	public void decide(String itemId, Choice choice) {
		require(ExplainerStatus.REVIEW);
		var items = manuscript.items();
		if (!items.containsKey(itemId)) {
			throw new DomainException("EXPLAINER_UNKNOWN_ITEM", itemId);
		}
		if (choice == Choice.DELETE) {
			var slides = new ArrayList<SlideDraft>();
			boolean deleted = false;
			for (var slide : manuscript.slides()) {
				var sentences = slide.sentences().stream().filter(s -> !s.id().equals(itemId)).toList();
				deleted |= sentences.size() != slide.sentences().size();
				slides.add(new SlideDraft(slide.id(), slide.position(), slide.kind(), slide.title(), sentences, slide.diagram(),
						slide.photo(), slide.labelEn()));
			}
			if (!deleted) {
				throw new DomainException("EXPLAINER_DELETE_REQUIRES_SENTENCE", itemId);
			}
			edit(manuscript.withSlides(slides));
		} else {
			decisions.put(itemId, new Decision(itemId, TextHash.of(items.get(itemId)), choice));
			touch();
		}
	}

	public List<String> pendingItems() {
		if (manuscript == null) {
			return List.of();
		}
		var items = manuscript.items();
		var pending = new ArrayList<String>();
		var findings = new LinkedHashMap<String, Verdict>();
		if (verification != null) {
			verification.byItem(manuscript).forEach((item, f) -> findings.put(item, f.verdict()));
		}
		for (var entry : items.entrySet()) {
			var decision = decisions.get(entry.getKey());
			boolean resolved = decision != null && decision.textHash().equals(TextHash.of(entry.getValue()));
			boolean care = manuscript.slides().stream().anyMatch(s -> s.kind() == SlideKind.CARE
					&& s.sentences().stream().anyMatch(t -> t.id().equals(entry.getKey())));
			boolean changed = !Objects.equals(verifiedItems.get(entry.getKey()), TextHash.of(entry.getValue()));
			boolean questioned = findings.getOrDefault(entry.getKey(), Verdict.CHECK) != Verdict.OK;
			if (!resolved && (verification == null || changed || questioned || care)) {
				pending.add(entry.getKey());
			}
		}
		return List.copyOf(pending);
	}

	public void approve(boolean confirmWrong) {
		require(ExplainerStatus.REVIEW);
		if (verification == null || !pendingItems().isEmpty()) {
			throw new DomainException("EXPLAINER_PENDING_ITEMS", "review all pending items first");
		}
		boolean keptWrong = verification.byItem(manuscript).values().stream().anyMatch(f -> f.verdict() == Verdict.WRONG
				&& decisions.containsKey(f.itemId()) && decisions.get(f.itemId()).choice() == Choice.KEEP_CONFIRMED);
		if (keptWrong && !confirmWrong) {
			throw new DomainException("EXPLAINER_CONFIRM_WRONG", "confirm a wrong claim again");
		}
		status = ExplainerStatus.APPROVED;
		touch();
	}

	private static void validate(Manuscript manuscript) {
		if (!manuscript.problems().isEmpty()) {
			throw new DomainException("EXPLAINER_INVALID_MANUSCRIPT", String.join(", ", manuscript.problems()));
		}
	}

	private void require(ExplainerStatus... allowed) {
		for (var value : allowed) {
			if (status == value) {
				return;
			}
		}
		throw new DomainException("EXPLAINER_INVALID_STATE", "state is " + status);
	}

	/** The version is the one loaded from storage; the repository checks and raises it (optimistic locking). */
	/** Photos are paid per image: the piece says up front how many it may use (0..2). */
	private void requirePhotoBudget(Manuscript m) {
		if (m.photoCount() > photos) {
			throw new DomainException("EXPLAINER_INVALID_MANUSCRIPT", "PHOTOS_TOO_MANY:" + m.photoCount() + ">" + photos);
		}
	}

	private void touch() {
		updatedAt = clock.instant();
	}

	private static Map<String, String> itemHashes(Manuscript manuscript) {
		var hashes = new LinkedHashMap<String, String>();
		manuscript.items().forEach((id, text) -> hashes.put(id, TextHash.of(text)));
		return hashes;
	}

	public Snapshot snapshot() {
		return new Snapshot(id, topic, garmentId, status, manuscript, verification, Map.copyOf(verifiedItems), Map.copyOf(decisions), failure,
				version, createdAt, updatedAt, photos);
	}

	public UUID id() { return id; }
	public String topic() { return topic; }
	public UUID garmentId() { return garmentId; }
	public ExplainerStatus status() { return status; }
	public Manuscript manuscript() { return manuscript; }
	public VerificationReport verification() { return verification; }
	public Map<String, Decision> decisions() { return Map.copyOf(decisions); }
	public String failure() { return failure; }
	public int version() { return version; }
	public int photos() { return photos; }
	public Instant createdAt() { return createdAt; }
	public Instant updatedAt() { return updatedAt; }

	/** Carries the aggregate through persistence without exposing mutable collections. */
	public record Snapshot(UUID id, String topic, UUID garmentId, ExplainerStatus status, Manuscript manuscript,
			VerificationReport verification, Map<String, String> verifiedItems, Map<String, Decision> decisions, String failure, int version,
			Instant createdAt, Instant updatedAt, int photos) { }
}
