package com.aifashion.analysis.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A size chart reading as other modules and the phone see it. Widths are flat (half) values in cm.
 * status: PENDING, READY (ask the bought size), NEEDS_REVIEW (show the table), CONFIRMED, SUPERSEDED, FAILED.
 */
public record SizeChartView(UUID id, UUID garmentId, UUID sourceImageId, String status, List<MeasuredSize> rows, String ownedSize,
		List<String> warnings, boolean userEdited, String model, String errorCode, UUID jobId, Instant updatedAt) {

	/** cm keys: LENGTH, SHOULDER, CHEST, SLEEVE, WAIST, HIP, RISE, THIGH, HEM, INSEAM */
	public record MeasuredSize(String label, Map<String, Double> cm) {
	}

}
