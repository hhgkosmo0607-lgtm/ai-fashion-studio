package com.aifashion.jobs.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Entry point for other modules. Paid external calls must go through here (budget, ledger, idempotency).
 */
public interface Jobs {

	/** Returns the existing job when the idempotency key, or an active job for the same target, already exists. */
	JobView enqueue(JobRequest request);

	Optional<JobView> find(UUID jobId);

	/** Every job of a lookbook, oldest first. */
	java.util.List<JobView> forLookbook(UUID lookbookId);

	/** Puts a BLOCKED_BUDGET or BLOCKED_QUOTA job back in the queue. */
	JobView resume(UUID jobId);

	JobView cancel(UUID jobId);

	CostSummary costSummary();

	/** Jobs waiting for the subscription limit to reset. */
	QuotaWait quotaWait();

}
