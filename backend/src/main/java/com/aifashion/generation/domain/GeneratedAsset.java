package com.aifashion.generation.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.aifashion.platform.DomainException;

/**
 * One generated image. The pixels never change (GA2); only its standing does: candidate, selected or rejected,
 * plus the automatic and human verdicts.
 */
public final class GeneratedAsset {

	public enum AutoVerdict {

		PASS, WARN, FAIL

	}

	private final UUID id;
	private final UUID lookbookId;
	private final UUID jobId;
	private final AssetKind kind;
	private final UUID outfitId;
	private final Integer outfitRevision;
	private final UUID modelProfileId;
	private final int assetVersion;
	private final UUID supersedesId;
	private final String storageKey;
	private final String sha256;
	private final int width;
	private final int height;
	private final PromptSpec promptSpec;
	private final Instant createdAt;
	private AssetStatus status;
	private boolean stale;
	private AutoVerdict autoVerdict;
	private boolean autoRegenerated;
	private Instant updatedAt;

	public GeneratedAsset(UUID id, UUID lookbookId, UUID jobId, AssetKind kind, UUID outfitId, Integer outfitRevision,
			UUID modelProfileId, int assetVersion, UUID supersedesId, String storageKey, String sha256, int width, int height,
			PromptSpec promptSpec, AssetStatus status, boolean stale, AutoVerdict autoVerdict, boolean autoRegenerated,
			Instant createdAt, Instant updatedAt) {
		this.id = Objects.requireNonNull(id);
		this.lookbookId = Objects.requireNonNull(lookbookId);
		this.jobId = jobId;
		this.kind = Objects.requireNonNull(kind);
		this.outfitId = outfitId;
		this.outfitRevision = outfitRevision;
		this.modelProfileId = modelProfileId;
		this.assetVersion = assetVersion;
		this.supersedesId = supersedesId;
		this.storageKey = Objects.requireNonNull(storageKey);
		this.sha256 = sha256;
		this.width = width;
		this.height = height;
		this.promptSpec = Objects.requireNonNull(promptSpec);
		this.status = Objects.requireNonNull(status);
		this.stale = stale;
		this.autoVerdict = autoVerdict;
		this.autoRegenerated = autoRegenerated;
		this.createdAt = createdAt;
		this.updatedAt = updatedAt;
		if (kind == AssetKind.OUTFIT && outfitId == null) {
			throw new IllegalArgumentException("an outfit image needs its outfit");
		}
		if (kind == AssetKind.MODEL_REFERENCE && modelProfileId == null) {
			throw new IllegalArgumentException("a model reference needs its profile");
		}
	}

	/** GA1 is kept by the caller deselecting the previous one first; GA3: a FAIL may be chosen by hand. */
	public void select(Instant now) {
		if (status == AssetStatus.REJECTED) {
			throw new DomainException("ASSET_REJECTED", "a rejected image cannot be selected");
		}
		status = AssetStatus.SELECTED;
		updatedAt = now;
	}

	public void deselect(Instant now) {
		if (status == AssetStatus.SELECTED) {
			status = AssetStatus.CANDIDATE;
			updatedAt = now;
		}
	}

	public void reject(Instant now) {
		status = AssetStatus.REJECTED;
		updatedAt = now;
	}

	public void recordVerdict(AutoVerdict verdict, Instant now) {
		autoVerdict = verdict;
		updatedAt = now;
	}

	/** At most one automatic regeneration per image (IMAGE-PIPELINE §2.7); returns false when already used. */
	public boolean claimAutoRegeneration(Instant now) {
		if (autoRegenerated || supersedesId != null) {
			return false;
		}
		autoRegenerated = true;
		updatedAt = now;
		return true;
	}

	/** The outfit changed after this image was made (O2). It is kept for history but no longer selected. */
	public boolean markStaleIfOlderThan(int outfitRevision, Instant now) {
		if (stale || this.outfitRevision == null || this.outfitRevision >= outfitRevision) {
			return false;
		}
		stale = true;
		deselect(now);
		updatedAt = now;
		return true;
	}

	public boolean usable() {
		return !stale && status != AssetStatus.REJECTED;
	}

	public UUID id() { return id; }
	public UUID lookbookId() { return lookbookId; }
	public UUID jobId() { return jobId; }
	public AssetKind kind() { return kind; }
	public UUID outfitId() { return outfitId; }
	public Integer outfitRevision() { return outfitRevision; }
	public UUID modelProfileId() { return modelProfileId; }
	public int assetVersion() { return assetVersion; }
	public UUID supersedesId() { return supersedesId; }
	public String storageKey() { return storageKey; }
	public String sha256() { return sha256; }
	public int width() { return width; }
	public int height() { return height; }
	public PromptSpec promptSpec() { return promptSpec; }
	public AssetStatus status() { return status; }
	public boolean stale() { return stale; }
	public AutoVerdict autoVerdict() { return autoVerdict; }
	public boolean autoRegenerated() { return autoRegenerated; }
	public Instant createdAt() { return createdAt; }
	public Instant updatedAt() { return updatedAt; }

}
