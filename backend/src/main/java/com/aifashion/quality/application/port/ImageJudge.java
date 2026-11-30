package com.aifashion.quality.application.port;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.quality.api.EvaluationInput;
import com.aifashion.quality.domain.JudgeReading;

/** Port to a vision model that reads an image against its references. */
public interface ImageJudge {

	/** @throws com.aifashion.quality.api.QualityException on failure */
	Reading judge(EvaluationInput input);

	record Reading(JudgeReading reading, String raw, AttemptRecord attempt) {
	}

}
