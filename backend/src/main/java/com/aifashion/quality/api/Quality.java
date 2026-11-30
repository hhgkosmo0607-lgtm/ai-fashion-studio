package com.aifashion.quality.api;

/**
 * G3 image gate (QUALITY-GATES §3). Runs the judge, measures color, applies the verdict rules and keeps the report.
 */
public interface Quality {

	/** @throws QualityException when the judge could not run; the caller decides whether to retry */
	EvaluationResult evaluate(EvaluationInput input);

	java.util.Optional<ReportView> latest(java.util.UUID assetId);

}
