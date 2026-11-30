package com.aifashion.quality.api;

import java.util.List;
import java.util.Map;

import com.aifashion.jobs.api.AttemptRecord;

/**
 * @param scores criterion id (C1, C2, ...) → score and note, for the UI badge and the report
 * @param fixHints short English instructions for an automatic retry, e.g. "keep both hands in the coat pockets"
 */
public record EvaluationResult(Verdict verdict, double softScore, Map<String, Score> scores, String summaryKo,
		List<String> fixHints, AttemptRecord attempt) {

	public record Score(double value, double max, boolean hard, boolean passed, String note) {
	}

}
