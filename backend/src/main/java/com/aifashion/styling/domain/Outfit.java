package com.aifashion.styling.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One of the six looks, inside a {@link StylingRequest}. Its ID stays stable across edits because generated
 * images point at it.
 */
public final class Outfit {

	private final UUID id;
	private final Instant createdAt;
	private OutfitDraft content;
	private OutfitStatus status;
	private int revision;
	private boolean assetsStale;
	private Instant updatedAt;

	Outfit(UUID id, OutfitDraft content, OutfitStatus status, int revision, boolean assetsStale, Instant createdAt,
			Instant updatedAt) {
		this.id = Objects.requireNonNull(id);
		this.content = Objects.requireNonNull(content);
		this.status = Objects.requireNonNull(status);
		this.revision = revision;
		this.assetsStale = assetsStale;
		this.createdAt = createdAt;
		this.updatedAt = updatedAt;
	}

	public static Outfit restore(UUID id, OutfitDraft content, OutfitStatus status, int revision, boolean assetsStale,
			Instant createdAt, Instant updatedAt) {
		return new Outfit(id, content, status, revision, assetsStale, createdAt, updatedAt);
	}

	/** O2: changing an approved outfit sends it back for approval and marks images made for the old version stale. */
	void replaceContent(OutfitDraft newContent, Instant now) {
		if (status == OutfitStatus.APPROVED) {
			assetsStale = true;
		}
		content = newContent;
		status = OutfitStatus.PROPOSED;
		revision++;
		updatedAt = now;
	}

	void approve(Instant now) {
		status = OutfitStatus.APPROVED;
		updatedAt = now;
	}

	void reject(Instant now) {
		status = OutfitStatus.REJECTED;
		updatedAt = now;
	}

	public UUID id() {
		return id;
	}

	public int position() {
		return content.position();
	}

	public OutfitDraft content() {
		return content;
	}

	public OutfitStatus status() {
		return status;
	}

	public int revision() {
		return revision;
	}

	public boolean assetsStale() {
		return assetsStale;
	}

	public Instant createdAt() {
		return createdAt;
	}

	public Instant updatedAt() {
		return updatedAt;
	}

}
