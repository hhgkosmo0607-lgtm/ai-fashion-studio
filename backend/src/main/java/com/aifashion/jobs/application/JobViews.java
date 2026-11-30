package com.aifashion.jobs.application;

import com.aifashion.jobs.api.JobView;
import com.aifashion.jobs.domain.GenerationJob;

final class JobViews {

	private JobViews() {
	}

	static JobView of(GenerationJob job) {
		var s = job.snapshot();
		return new JobView(s.id(), s.type(), s.status(), s.lookbookId(), s.targetId(), s.attemptCount(), s.maxAttempts(),
				s.estimatedCost(), s.actualCost(), s.lastErrorCode(), s.lastErrorMessage(), s.createdAt(), s.finishedAt());
	}

}
