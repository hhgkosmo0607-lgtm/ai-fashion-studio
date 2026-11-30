package com.aifashion.explainer.application.port;

import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.jobs.api.AttemptRecord;

/** Isolates model authored copy from the editorial workflow. */
public interface ManuscriptWriter {
	/** @param photos PHOTO slides the draft may contain (0..2) */
	Result write(String topic, String context, int photos);

	/** Keeps raw output and cost evidence for the job ledger. */
	record Result(Manuscript manuscript, String raw, String model, String promptVersion, AttemptRecord attempt) { }
}
