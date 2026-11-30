package com.aifashion.analysis.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.aifashion.platform.DomainException;

/**
 * One reading of a shop size chart for a garment, and the size the user bought. Aggregate root.
 * A clean reading with a known size is saved without asking; anything the checks flag waits for the user.
 *
 * <pre>PENDING → READY | NEEDS_REVIEW | CONFIRMED | FAILED, READY | NEEDS_REVIEW → CONFIRMED → SUPERSEDED</pre>
 */
public final class SizeChart {

	private final UUID id;
	private final UUID garmentId;
	private final UUID sourceImageId;
	private final Instant createdAt;
	private final int version;
	private SizeChartStatus status;
	private List<SizeRow> rows;
	private String ownedSize;
	private List<String> warnings;
	private String aiRaw;
	private boolean userEdited;
	private String model;
	private String promptVersion;
	private UUID jobId;
	private String errorCode;
	private Instant updatedAt;

	private SizeChart(Snapshot s) {
		this.id = Objects.requireNonNull(s.id());
		this.garmentId = Objects.requireNonNull(s.garmentId());
		this.sourceImageId = Objects.requireNonNull(s.sourceImageId());
		this.createdAt = s.createdAt();
		this.version = s.version();
		this.status = Objects.requireNonNull(s.status());
		this.rows = List.copyOf(s.rows());
		this.ownedSize = blankToNull(s.ownedSize());
		this.warnings = List.copyOf(s.warnings());
		this.aiRaw = s.aiRaw();
		this.userEdited = s.userEdited();
		this.model = s.model();
		this.promptVersion = s.promptVersion();
		this.jobId = s.jobId();
		this.errorCode = s.errorCode();
		this.updatedAt = s.updatedAt();
	}

	/** @param ownedSize the size the user said they bought, or null */
	public static SizeChart pending(UUID id, UUID garmentId, UUID sourceImageId, String ownedSize, Instant now) {
		return new SizeChart(new Snapshot(id, garmentId, sourceImageId, SizeChartStatus.PENDING, List.of(), ownedSize,
				List.of(), null, false, null, null, null, null, now, now, 0));
	}

	public static SizeChart restore(Snapshot snapshot) {
		return new SizeChart(snapshot);
	}

	public void attachJob(UUID jobId) {
		this.jobId = Objects.requireNonNull(jobId);
	}

	/**
	 * Stores the AI's reading. A single-size chart (e.g. FREE) needs no size choice.
	 * @param warnings from {@link SizeChartCheck}; any warning sends the chart to the user
	 */
	public void complete(List<SizeRow> rows, List<String> warnings, String aiRaw, String model, String promptVersion,
			Instant now) {
		require(SizeChartStatus.PENDING);
		this.rows = List.copyOf(rows);
		this.warnings = List.copyOf(warnings);
		this.aiRaw = aiRaw;
		this.model = model;
		this.promptVersion = promptVersion;
		if (ownedSize == null && rows.size() == 1) {
			ownedSize = rows.get(0).label();
		}
		if (!warnings.isEmpty()) {
			status = SizeChartStatus.NEEDS_REVIEW;
		}
		else if (ownedSize == null) {
			status = SizeChartStatus.READY;
		}
		else {
			status = SizeChartStatus.CONFIRMED;
		}
		updatedAt = now;
	}

	/** The user picked the size they bought from a clean reading. */
	public void chooseSize(String label, Instant now) {
		if (status != SizeChartStatus.READY && status != SizeChartStatus.CONFIRMED) {
			throw new DomainException("SIZE_CHART_NOT_READY", "size chart " + id + " is " + status);
		}
		ownedSize = requireLabel(rows, label);
		status = SizeChartStatus.CONFIRMED;
		updatedAt = now;
	}

	/** The user looked at the table (and maybe fixed numbers); from now on it is the truth. */
	public void confirm(List<SizeRow> edited, String owned, Instant now) {
		if (status == SizeChartStatus.PENDING || status == SizeChartStatus.FAILED || status == SizeChartStatus.SUPERSEDED) {
			throw new DomainException("SIZE_CHART_NOT_READY", "size chart " + id + " is " + status);
		}
		if (edited != null && !edited.equals(rows)) {
			if (edited.isEmpty()) {
				throw new DomainException("SIZE_CHART_EMPTY", "a size chart needs at least one size");
			}
			rows = List.copyOf(edited);
			userEdited = true;
		}
		ownedSize = requireLabel(rows, owned);
		warnings = List.of();
		status = SizeChartStatus.CONFIRMED;
		updatedAt = now;
	}

	public void supersede(Instant now) {
		require(SizeChartStatus.CONFIRMED);
		status = SizeChartStatus.SUPERSEDED;
		updatedAt = now;
	}

	public void fail(String code, Instant now) {
		require(SizeChartStatus.PENDING);
		status = SizeChartStatus.FAILED;
		errorCode = code;
		updatedAt = now;
	}

	/** Measurements of the size the user bought, when known. */
	public java.util.Optional<SizeRow> owned() {
		return rows.stream().filter(r -> r.label().equals(ownedSize)).findFirst();
	}

	private void require(SizeChartStatus expected) {
		if (status != expected) {
			throw new DomainException("SIZE_CHART_STATE", "size chart " + id + " is " + status + ", expected " + expected);
		}
	}

	private static String requireLabel(List<SizeRow> rows, String label) {
		String wanted = blankToNull(label);
		if (wanted == null || rows.stream().noneMatch(r -> r.label().equals(wanted))) {
			throw new DomainException("SIZE_NOT_IN_CHART", "size " + label + " is not in the chart");
		}
		return wanted;
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.strip();
	}

	public UUID id() {
		return id;
	}

	public UUID garmentId() {
		return garmentId;
	}

	public SizeChartStatus status() {
		return status;
	}

	public Snapshot snapshot() {
		return new Snapshot(id, garmentId, sourceImageId, status, rows, ownedSize, warnings, aiRaw, userEdited, model,
				promptVersion, jobId, errorCode, createdAt, updatedAt, version);
	}

	public record Snapshot(UUID id, UUID garmentId, UUID sourceImageId, SizeChartStatus status, List<SizeRow> rows,
			String ownedSize, List<String> warnings, String aiRaw, boolean userEdited, String model,
			String promptVersion, UUID jobId, String errorCode, Instant createdAt, Instant updatedAt, int version) {
	}

}
