package com.aifashion.analysis.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.platform.DomainException;

/**
 * One AI reading of a garment image, which the user corrects and confirms.
 *
 * <pre>PENDING → DRAFT → CONFIRMED → SUPERSEDED, PENDING → FAILED</pre>
 */
public final class GarmentAnalysis {

	private final UUID id;
	private final UUID garmentId;
	private final UUID sourceImageId;
	private final int analysisVersion;
	private final Instant createdAt;
	private final int version;
	private AnalysisStatus status;
	private GarmentAttributes attributes;
	private Detection detection;
	private String aiRaw;
	private boolean userEdited;
	private String provider;
	private String model;
	private String promptVersion;
	private UUID jobId;
	private String errorCode;
	private Instant confirmedAt;
	private Instant updatedAt;

	private GarmentAnalysis(Snapshot s) {
		this.id = Objects.requireNonNull(s.id());
		this.garmentId = Objects.requireNonNull(s.garmentId());
		this.sourceImageId = Objects.requireNonNull(s.sourceImageId());
		this.analysisVersion = s.analysisVersion();
		this.createdAt = s.createdAt();
		this.version = s.version();
		this.status = s.status();
		this.attributes = s.attributes();
		this.detection = s.detection();
		this.aiRaw = s.aiRaw();
		this.userEdited = s.userEdited();
		this.provider = s.provider();
		this.model = s.model();
		this.promptVersion = s.promptVersion();
		this.jobId = s.jobId();
		this.errorCode = s.errorCode();
		this.confirmedAt = s.confirmedAt();
		this.updatedAt = s.updatedAt();
	}

	public static GarmentAnalysis pending(UUID id, UUID garmentId, UUID sourceImageId, int analysisVersion, Instant now) {
		return new GarmentAnalysis(new Snapshot(id, garmentId, sourceImageId, analysisVersion, AnalysisStatus.PENDING,
				null, null, null, false, null, null, null, null, null, null, now, now, 0));
	}

	/** A user correction of an already confirmed reading becomes a new version; the old one is superseded. */
	public static GarmentAnalysis correctionOf(GarmentAnalysis confirmed, UUID id, int analysisVersion,
			GarmentAttributes edited, Instant now) {
		var c = confirmed.snapshot();
		if (c.status() != AnalysisStatus.CONFIRMED) {
			throw new DomainException("ANALYSIS_INVALID_STATE", "only a confirmed analysis can be corrected");
		}
		return new GarmentAnalysis(new Snapshot(id, c.garmentId(), c.sourceImageId(), analysisVersion, AnalysisStatus.DRAFT,
				Objects.requireNonNull(edited), c.detection(), c.aiRaw(), true, c.provider(), c.model(), c.promptVersion(),
				c.jobId(), null, null, now, now, 0));
	}

	public static GarmentAnalysis restore(Snapshot s) {
		return new GarmentAnalysis(s);
	}

	public void attachJob(UUID jobId) {
		this.jobId = jobId;
	}

	public void complete(GarmentAttributes attributes, Detection detection, String aiRaw, String provider, String model,
			String promptVersion, Instant now) {
		requireStatus(AnalysisStatus.PENDING);
		this.attributes = Objects.requireNonNull(attributes);
		this.detection = detection;
		this.aiRaw = aiRaw;
		this.provider = provider;
		this.model = model;
		this.promptVersion = promptVersion;
		this.status = AnalysisStatus.DRAFT;
		this.updatedAt = now;
	}

	public void fail(String errorCode, Instant now) {
		requireStatus(AnalysisStatus.PENDING);
		this.errorCode = errorCode;
		this.status = AnalysisStatus.FAILED;
		this.updatedAt = now;
	}

	/** The user's corrections replace the AI's reading; confirming happens separately. */
	public void edit(GarmentAttributes edited, Instant now) {
		requireStatus(AnalysisStatus.DRAFT);
		if (!edited.equals(attributes)) {
			this.attributes = edited;
			this.userEdited = true;
		}
		this.updatedAt = now;
	}

	/** A1 is completed by the caller superseding the previously confirmed analysis first. */
	public void confirm(Instant now) {
		requireStatus(AnalysisStatus.DRAFT);
		this.status = AnalysisStatus.CONFIRMED;
		this.confirmedAt = now;
		this.updatedAt = now;
	}

	public void supersede(Instant now) {
		requireStatus(AnalysisStatus.CONFIRMED);
		this.status = AnalysisStatus.SUPERSEDED;
		this.updatedAt = now;
	}

	private void requireStatus(AnalysisStatus expected) {
		if (status != expected) {
			throw new DomainException("ANALYSIS_INVALID_STATE", "analysis " + id + " is " + status + ", expected " + expected);
		}
	}

	public UUID id() {
		return id;
	}

	public UUID garmentId() {
		return garmentId;
	}

	public UUID sourceImageId() {
		return sourceImageId;
	}

	public AnalysisStatus status() {
		return status;
	}

	public GarmentAttributes attributes() {
		return attributes;
	}

	public Snapshot snapshot() {
		return new Snapshot(id, garmentId, sourceImageId, analysisVersion, status, attributes, detection, aiRaw, userEdited,
				provider, model, promptVersion, jobId, errorCode, confirmedAt, createdAt, updatedAt, version);
	}

	public record Snapshot(UUID id, UUID garmentId, UUID sourceImageId, int analysisVersion, AnalysisStatus status,
			GarmentAttributes attributes, Detection detection, String aiRaw, boolean userEdited, String provider,
			String model, String promptVersion, UUID jobId, String errorCode, Instant confirmedAt, Instant createdAt,
			Instant updatedAt, int version) {
	}

}
