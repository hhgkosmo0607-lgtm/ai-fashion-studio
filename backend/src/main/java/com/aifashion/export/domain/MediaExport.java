package com.aifashion.export.domain;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One rendering of the carousel or the reel. A failed reel never touches a ready carousel (RENDERING-PIPELINE §5.5).
 */
public final class MediaExport {

	public enum Kind {

		CAROUSEL, REEL,
		/** the carousel of an explainer's Simplified Chinese edition */
		CAROUSEL_ZH

	}

	public enum Status {

		QUEUED, RENDERING, READY, FAILED

	}

	/** One produced file; {@code storageKey} is where its bytes are. */
	public record File(String name, String storageKey, String sha256, long bytes, int width, int height) {
	}

	private final UUID id;
	private final ExportOwner owner;
	private final Kind kind;
	private final String inputHash;
	private final Instant createdAt;
	private Status status;
	private UUID jobId;
	private List<File> files;
	private Map<String, Object> checks;
	private String error;
	private Instant updatedAt;

	public MediaExport(UUID id, ExportOwner owner, Kind kind, String inputHash, Status status, UUID jobId, List<File> files,
			Map<String, Object> checks, String error, Instant createdAt, Instant updatedAt) {
		this.id = Objects.requireNonNull(id);
		this.owner = Objects.requireNonNull(owner);
		this.kind = Objects.requireNonNull(kind);
		this.inputHash = inputHash;
		this.status = status;
		this.jobId = jobId;
		this.files = List.copyOf(files);
		this.checks = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(checks));
		this.error = error;
		this.createdAt = createdAt;
		this.updatedAt = updatedAt;
	}

	public MediaExport(UUID id, UUID lookbookId, Kind kind, String inputHash, Status status, UUID jobId, List<File> files,
			Map<String, Object> checks, String error, Instant createdAt, Instant updatedAt) {
		this(id, ExportOwner.lookbook(lookbookId), kind, inputHash, status, jobId, files, checks, error, createdAt, updatedAt);
	}

	public static MediaExport queue(UUID id, ExportOwner owner, Kind kind, String inputHash, Instant now) {
		return new MediaExport(id, owner, kind, inputHash, Status.QUEUED, null, List.of(), Map.of(), null, now, now);
	}

	public static MediaExport queue(UUID id, UUID lookbookId, Kind kind, String inputHash, Instant now) {
		return queue(id, ExportOwner.lookbook(lookbookId), kind, inputHash, now);
	}

	public void attachJob(UUID jobId) {
		this.jobId = jobId;
	}

	/** A queued export starts; a retry after a crash finds it still RENDERING and continues. */
	public void start(Instant now) {
		if (status != Status.QUEUED && status != Status.RENDERING) {
			throw new com.aifashion.platform.DomainException("EXPORT_INVALID_STATE", "export " + id + " is " + status);
		}
		status = Status.RENDERING;
		updatedAt = now;
	}

	public void finish(List<File> files, Map<String, Object> checks, Instant now) {
		requireRendering();
		this.files = List.copyOf(files);
		this.checks = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(checks));
		this.status = Status.READY;
		this.error = null;
		this.updatedAt = now;
	}

	public void fail(String error, Map<String, Object> checks, Instant now) {
		requireRendering();
		this.status = Status.FAILED;
		this.error = error;
		this.checks = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(checks));
		this.updatedAt = now;
	}

	private void requireRendering() {
		if (status != Status.RENDERING) {
			throw new com.aifashion.platform.DomainException("EXPORT_INVALID_STATE", "export " + id + " is " + status);
		}
	}

	public UUID id() { return id; }
	public ExportOwner owner() { return owner; }
	public UUID lookbookId() { return owner.kind() == ExportOwner.Kind.LOOKBOOK ? owner.id() : null; }
	public Kind kind() { return kind; }
	public String inputHash() { return inputHash; }
	public Status status() { return status; }
	public UUID jobId() { return jobId; }
	public List<File> files() { return files; }
	public Map<String, Object> checks() { return checks; }
	public String error() { return error; }
	public Instant createdAt() { return createdAt; }
	public Instant updatedAt() { return updatedAt; }

}
