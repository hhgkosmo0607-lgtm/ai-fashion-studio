package com.aifashion.generation.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.aifashion.platform.DomainException;

/**
 * The person who wears every look in one lookbook (M1–M3). Aggregate root.
 */
public final class ModelProfile {

	public enum Slot {

		PRIMARY, SECONDARY

	}

	public enum Status {

		DRAFT, GENERATING, APPROVED, REJECTED

	}

	private final UUID id;
	private final UUID lookbookId;
	private final Slot slot;
	private final AppearanceSpec appearance;
	private final Instant createdAt;
	private final int version;
	private Status status;
	private UUID referenceAssetId;
	private Instant updatedAt;

	private ModelProfile(UUID id, UUID lookbookId, Slot slot, AppearanceSpec appearance, Status status,
			UUID referenceAssetId, Instant createdAt, Instant updatedAt, int version) {
		this.id = Objects.requireNonNull(id);
		this.lookbookId = Objects.requireNonNull(lookbookId);
		this.slot = Objects.requireNonNull(slot);
		this.appearance = Objects.requireNonNull(appearance);
		this.status = Objects.requireNonNull(status);
		this.referenceAssetId = referenceAssetId;
		this.createdAt = createdAt;
		this.updatedAt = updatedAt;
		this.version = version;
	}

	public static ModelProfile draft(UUID id, UUID lookbookId, Slot slot, AppearanceSpec appearance, Instant now) {
		return new ModelProfile(id, lookbookId, slot, appearance, Status.DRAFT, null, now, now, 0);
	}

	public static ModelProfile restore(UUID id, UUID lookbookId, Slot slot, AppearanceSpec appearance, Status status,
			UUID referenceAssetId, Instant createdAt, Instant updatedAt, int version) {
		return new ModelProfile(id, lookbookId, slot, appearance, status, referenceAssetId, createdAt, updatedAt, version);
	}

	public void startGenerating(Instant now) {
		if (status == Status.APPROVED) {
			throw new DomainException("MODEL_ALREADY_APPROVED", "the model of this lookbook is already approved");
		}
		status = Status.GENERATING;
		updatedAt = now;
	}

	/** The user picked one candidate; from now on every look is generated from it. */
	public void approve(UUID assetId, Instant now) {
		referenceAssetId = Objects.requireNonNull(assetId);
		status = Status.APPROVED;
		updatedAt = now;
	}

	/** M2 */
	public void requireApproved() {
		if (status != Status.APPROVED || referenceAssetId == null) {
			throw new DomainException("MODEL_NOT_APPROVED", "approve a model before generating looks");
		}
	}

	public UUID id() {
		return id;
	}

	public UUID lookbookId() {
		return lookbookId;
	}

	public Slot slot() {
		return slot;
	}

	public AppearanceSpec appearance() {
		return appearance;
	}

	public Status status() {
		return status;
	}

	public UUID referenceAssetId() {
		return referenceAssetId;
	}

	public Instant createdAt() {
		return createdAt;
	}

	public Instant updatedAt() {
		return updatedAt;
	}

	public int version() {
		return version;
	}

}
