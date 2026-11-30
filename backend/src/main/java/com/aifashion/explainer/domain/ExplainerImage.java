package com.aifashion.explainer.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import com.aifashion.platform.DomainException;
import com.aifashion.platform.id.Ids;

/** One paid attempt for one PHOTO slide. */
public final class ExplainerImage {
	public enum Status { GENERATING, READY, ACCEPTED, REJECTED, FAILED }

	/** The automatic look at a photo; UNCHECKED when the check itself could not be done. */
	public enum Quality { PASS, FAIL, UNCHECKED }

	private final UUID id;
	private final UUID explainerId;
	private final String slideId;
	private final int attempt;
	private final Instant createdAt;
	private final Clock clock;
	private Status status;
	private String storageKey;
	private String sha256;
	private int width;
	private int height;
	private String failure;
	private Quality quality;
	private String qualityNote;
	private Instant updatedAt;
	private int version;

	private ExplainerImage(Snapshot s, Clock clock) {
		if (s.attempt() < 1 || s.attempt() > 3) {
			throw new DomainException("EXPLAINER_PHOTO_LIMIT", "attempt must be 1..3");
		}
		this.id = s.id(); this.explainerId = s.explainerId(); this.slideId = s.slideId(); this.attempt = s.attempt();
		this.status = s.status(); this.storageKey = s.storageKey(); this.sha256 = s.sha256();
		this.width = s.width(); this.height = s.height(); this.failure = s.failure();
		this.quality = s.quality(); this.qualityNote = s.qualityNote();
		this.createdAt = s.createdAt(); this.updatedAt = s.updatedAt(); this.version = s.version(); this.clock = clock;
	}

	public static ExplainerImage start(UUID explainerId, String slideId, int attempt, Clock clock) {
		Instant now = clock.instant();
		return new ExplainerImage(new Snapshot(Ids.newId(clock), explainerId, slideId, attempt, Status.GENERATING,
				null, null, 0, 0, null, now, now, 0, null, null), clock);
	}

	public static ExplainerImage restore(Snapshot snapshot, Clock clock) { return new ExplainerImage(snapshot, clock); }

	public void ready(String key, String hash, int width, int height) {
		require(Status.GENERATING);
		if (key == null || hash == null || width < 1 || height < 1) {
			throw new IllegalArgumentException("stored image required");
		}
		storageKey = key; sha256 = hash; this.width = width; this.height = height; status = Status.READY; touch();
	}

	public void fail(String code) { require(Status.GENERATING); failure = code; status = Status.FAILED; touch(); }
	/** Records the automatic look; the photo stays READY, whoever uses it decides what a FAIL means. */
	public void checked(Quality quality, String note) {
		require(Status.READY);
		this.quality = java.util.Objects.requireNonNull(quality); this.qualityNote = note == null || note.isBlank() ? null : note; touch();
	}
	public void accept() { require(Status.READY); status = Status.ACCEPTED; touch(); }
	public void reject() { require(Status.READY, Status.ACCEPTED); status = Status.REJECTED; touch(); }

	private void require(Status... allowed) {
		for (Status value : allowed) if (status == value) return;
		throw new DomainException("EXPLAINER_IMAGE_STATE", "state is " + status);
	}

	private void touch() { updatedAt = clock.instant(); }
	public Snapshot snapshot() { return new Snapshot(id, explainerId, slideId, attempt, status, storageKey, sha256,
			width, height, failure, createdAt, updatedAt, version, quality, qualityNote); }
	public UUID id() { return id; }
	public UUID explainerId() { return explainerId; }
	public String slideId() { return slideId; }
	public int attempt() { return attempt; }
	public Status status() { return status; }
	public String storageKey() { return storageKey; }
	public String failure() { return failure; }
	public Quality quality() { return quality; }
	public String qualityNote() { return qualityNote; }
	public record Snapshot(UUID id, UUID explainerId, String slideId, int attempt, Status status,
			String storageKey, String sha256, int width, int height, String failure, Instant createdAt,
			Instant updatedAt, int version, Quality quality, String qualityNote) { }
}
