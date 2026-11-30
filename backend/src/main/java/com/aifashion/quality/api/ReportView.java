package com.aifashion.quality.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ReportView(Verdict verdict, Map<String, EvaluationResult.Score> scores, String summaryKo,
		List<String> fixHints, Instant createdAt) {
}
