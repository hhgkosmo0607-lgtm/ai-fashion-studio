package com.aifashion.quality.application.port;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.aifashion.quality.api.EvaluationResult;
import com.aifashion.quality.api.Verdict;

public interface QualityReportRepository {

	void save(UUID subjectId, String evaluator, String criteriaVersion, Map<String, EvaluationResult.Score> scores,
			Verdict verdict, String summary, List<String> fixHints);

	java.util.Optional<com.aifashion.quality.api.ReportView> latest(UUID subjectId);

}
