package com.aifashion.jobs.application;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.domain.GenerationJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tells a job's handler that the job ended without a result (failed for good, or cancelled), whoever ended it: the
 * worker, the reaper or the user. Without this a piece, photo or lookbook stayed "in progress" for a job that was gone
 * (review of 2026-11-27).
 */
@Component
class JobEndings {

	private static final Logger log = LoggerFactory.getLogger(JobEndings.class);

	private final Map<JobType, JobHandler> handlers = new EnumMap<>(JobType.class);
	private final List<JobHandler> lazyHandlers;
	private final TransactionTemplate tx;

	// handlers enqueue through JobsService, which ends jobs through this class: the list is resolved on first use
	JobEndings(@Lazy List<JobHandler> handlers, TransactionTemplate tx) {
		this.lazyHandlers = handlers;
		this.tx = tx;
	}

	/**
	 * Call after the job's own change is committed. Runs in its own transaction: a handler that cannot settle its target
	 * must not undo the job's end, so its failure is logged and the job stays ended.
	 */
	void tell(GenerationJob job) {
		if (!job.abandoned()) {
			return;
		}
		var s = job.snapshot();
		JobHandler handler = handler(s.type());
		if (handler == null) {
			return;
		}
		JobContext context = new JobContext(s.id(), s.type(), s.attemptCount(), s.lookbookId(), s.targetType(), s.targetId(),
				s.input());
		String code = s.status() == com.aifashion.jobs.api.JobStatus.CANCELLED ? "CANCELLED"
				: s.lastErrorCode() == null ? "FAILED" : s.lastErrorCode();
		try {
			tx.executeWithoutResult(status -> handler.abandoned(context, code));
		}
		catch (RuntimeException e) {
			log.warn("could not settle the target of ended job {} ({})", s.id(), s.type(), e);
		}
	}

	private synchronized JobHandler handler(JobType type) {
		if (handlers.isEmpty()) {
			lazyHandlers.forEach(h -> handlers.put(h.type(), h));
		}
		return handlers.get(type);
	}

}
