package com.aifashion.explainer.application.port;

import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.explainer.domain.VerificationReport;
import com.aifashion.jobs.api.AttemptRecord;

/** Runs an independent claim review against one fixed manuscript. */
public interface FactVerifier {
	Result verify(Manuscript manuscript);

	/** Keeps the provider response and cost record together. */
	record Result(VerificationReport report, String raw, AttemptRecord attempt) { }
}
