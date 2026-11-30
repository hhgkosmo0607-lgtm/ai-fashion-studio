package com.aifashion.jobs.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.domain.GenerationJob;
import com.aifashion.jobs.domain.Spending;

public interface JobRepository {

	/** Inserts unless the idempotency key or an active job for the same target already exists. */
	boolean insertIfAbsent(GenerationJob job);

	Optional<GenerationJob> findById(UUID id);

	Optional<GenerationJob> findByIdempotencyKey(String key);

	List<GenerationJob> findByLookbook(UUID lookbookId);

	Optional<GenerationJob> findActive(JobType type, UUID targetId);

	/** Optimistic: fails if someone else changed the job since it was read. */
	void update(GenerationJob job);

	/** Locks the next runnable job for the current transaction, skipping rows other workers hold. */
	Optional<GenerationJob> lockNextRunnable(Instant now);

	/**
	 * Moves the lease of an attempt that is still running. Leaves the row's version alone, so the worker's own update
	 * at the end is not disturbed.
	 *
	 * @return false when the job is no longer this worker's running attempt
	 */
	boolean extendLease(UUID id, int attemptNo, String workerId, Instant until);

	List<UUID> findExpiredLeases(Instant now);

	List<UUID> findQuotaBlockedDue(Instant now);

	/** Running jobs held by a worker other than the given one: after a restart, the tries the old process left. */
	List<UUID> findRunningNotHeldBy(String workerId);

	/** Jobs that could start now or are running: while there are any, no quota-blocked job is let back in. */
	boolean anyQueuedOrRunning();

	/** Every quota-blocked job waits at least until the given time. Leaves the rows' versions alone. */
	void postponeQuotaBlocked(Instant until);

	/** How many jobs are BLOCKED_QUOTA and the earliest time one of them is tried again. */
	com.aifashion.jobs.api.QuotaWait quotaWait();

	/** @param callNo order of the call within the attempt; one attempt may call a provider more than once */
	void insertAttempt(UUID jobId, int attemptNo, int callNo, UUID lookbookId, AttemptRecord attempt, String status,
			String errorCode, String errorDetail, Instant startedAt, Instant finishedAt);

	Spending spending(Instant dayStart, Instant monthStart, UUID lookbookId);

}
