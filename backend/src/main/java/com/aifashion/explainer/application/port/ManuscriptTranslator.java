package com.aifashion.explainer.application.port;

import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.jobs.api.AttemptRecord;

/** Translates an approved manuscript into Simplified Chinese; the structure must come back unchanged. */
public interface ManuscriptTranslator {

	Result translate(Manuscript manuscript);

	record Result(Manuscript manuscript, AttemptRecord attempt) { }
}
