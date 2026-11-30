package com.aifashion.explainer.application.port;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.aifashion.explainer.domain.PhotoSpec;
import com.aifashion.jobs.api.AttemptRecord;

/** Looks at the generated photos of one piece for defects a reader would notice, in a single call. */
public interface PhotoChecker {

	/** At most this many photos are looked at in one call. */
	int MAX = 16;

	record Photo(UUID imageId, PhotoSpec spec, byte[] png) { }

	/** @param reason one short Korean sentence when the photo fails, else empty */
	record Verdict(boolean pass, String reason) { }

	/** @param verdicts by image id; a photo the answer left out is missing here */
	record Result(Map<UUID, Verdict> verdicts, AttemptRecord attempt) { }

	Result check(List<Photo> photos);
}
