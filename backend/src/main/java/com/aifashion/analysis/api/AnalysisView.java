package com.aifashion.analysis.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * @param measuredHex dominant color measured from the pixels (k-means), shown next to the AI's guess
 * @param colorMismatch the AI color and the measured color differ by more than ΔE00 12; the user should pick
 * @param garmentBox, faceBoxes fractions of the source image [x0, y0, x1, y1]
 */
public record AnalysisView(UUID id, UUID garmentId, UUID sourceImageId, int version, String status,
		GarmentAttributes attributes, String measuredHex, boolean colorMismatch, List<Double> garmentBox,
		List<List<Double>> faceBoxes, String visibleText, double confidence, boolean userEdited, String model,
		String errorCode, UUID jobId, Instant updatedAt) {
}
