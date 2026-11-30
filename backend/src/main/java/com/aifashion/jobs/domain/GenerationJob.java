package com.aifashion.jobs.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.aifashion.jobs.api.FailureKind;
import com.aifashion.jobs.api.JobInput;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.JobType;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.money.Money;

/**
 * A unit of background work, usually one paid external call. Owns its state machine; the worker only
 * asks it to change state.
 *
 * <pre>
 * QUEUED → RUNNING → SUCCEEDED
 *            ├─→ QUEUED (retryable failure or expired lease, attempts left)
 *            ├─→ FAILED
 *            └─→ BLOCKED_QUOTA → QUEUED (resume)
 * QUEUED → BLOCKED_BUDGET → QUEUED (resume)
 * QUEUED / BLOCKED_* → CANCELLED
 * FAILED / CANCELLED → QUEUED (asked for again: revive)
 * </pre>
 */
public final class GenerationJob {

	/** How long a quota-blocked job waits before it tries again on its own. */
	public static final Duration QUOTA_RECHECK = Duration.ofMinutes(30);
	static final String RESTARTED = "RESTARTED";

	private final UUID id;
	private final JobType type;
	private final String idempotencyKey;
	private final UUID lookbookId;
	private final String targetType;
	private final UUID targetId;
	private final JobInput input;
	private final int priority;
	private int maxAttempts;
	private final boolean billable;
	private final Money estimatedCost;
	private final Instant createdAt;
	private final int version;

	private JobStatus status;
	private int attemptCount;
	private Instant nextRunAt;
	private String lockedBy;
	private Instant lockedUntil;
	private Money actualCost;
	private String lastErrorCode;
	private String lastErrorMessage;
	private Instant startedAt;
	private Instant finishedAt;
	private Instant updatedAt;

	private GenerationJob(Snapshot s) {
		this.id = Objects.requireNonNull(s.id());
		this.type = Objects.requireNonNull(s.type());
		this.idempotencyKey = Objects.requireNonNull(s.idempotencyKey());
		this.lookbookId = s.lookbookId();
		this.targetType = s.targetType();
		this.targetId = s.targetId();
		this.input = s.input();
		this.priority = s.priority();
		this.maxAttempts = s.maxAttempts();
		this.billable = s.billable();
		this.estimatedCost = s.estimatedCost();
		this.createdAt = s.createdAt();
		this.version = s.version();
		this.status = s.status();
		this.attemptCount = s.attemptCount();
		this.nextRunAt = s.nextRunAt();
		this.lockedBy = s.lockedBy();
		this.lockedUntil = s.lockedUntil();
		this.actualCost = s.actualCost();
		this.lastErrorCode = s.lastErrorCode();
		this.lastErrorMessage = s.lastErrorMessage();
		this.startedAt = s.startedAt();
		this.finishedAt = s.finishedAt();
		this.updatedAt = s.updatedAt();
		if (maxAttempts < 1 || attemptCount > maxAttempts) {
			throw new IllegalStateException("attempts out of range: " + attemptCount + "/" + maxAttempts);
		}
	}

	public static GenerationJob queue(UUID id, JobType type, String idempotencyKey, UUID lookbookId, String targetType,
			UUID targetId, JobInput input, int priority, boolean billable, Money estimatedCost, Instant now) {
		return new GenerationJob(new Snapshot(id, type, idempotencyKey, lookbookId, targetType, targetId, input, priority,
				type.defaultMaxAttempts(), billable, estimatedCost, now, 0, JobStatus.QUEUED, 0, now, null, null,
				Money.ZERO, null, null, null, null, now));
	}

	public static GenerationJob restore(Snapshot snapshot) {
		return new GenerationJob(snapshot);
	}

	public void start(String workerId, Duration lease, Instant now) {
		requireStatus(JobStatus.QUEUED);
		if (attemptCount >= maxAttempts) {
			throw new DomainException("JOB_ATTEMPTS_EXHAUSTED", "job " + id + " used all " + maxAttempts + " attempts");
		}
		attemptCount++;
		status = JobStatus.RUNNING;
		lockedBy = Objects.requireNonNull(workerId);
		lockedUntil = now.plus(lease);
		if (startedAt == null) {
			startedAt = now;
		}
		updatedAt = now;
	}

	public void succeed(Money cost, Instant now) {
		requireStatus(JobStatus.RUNNING);
		actualCost = actualCost.plus(cost);
		status = JobStatus.SUCCEEDED;
		lastErrorCode = null;
		lastErrorMessage = null;
		finish(now);
	}

	public void fail(FailureKind kind, String code, String message, Money cost, RetryPolicy retryPolicy, Instant now) {
		requireStatus(JobStatus.RUNNING);
		actualCost = actualCost.plus(cost);
		lastErrorCode = code;
		lastErrorMessage = message;
		unlock(now);
		switch (kind) {
			case QUOTA_EXHAUSTED -> {
				// the plan refused before doing any work: this try does not count, and the job waits for the reset.
				// The count is not taken back: a number used twice would lose the second ledger row and reuse the
				// first try's work folder. One more try is allowed instead.
				maxAttempts++;
				status = JobStatus.BLOCKED_QUOTA;
				nextRunAt = now.plus(QUOTA_RECHECK);
			}
			case TRANSIENT, TIMEOUT -> retryOrFail(now.plus(retryPolicy.backoff(attemptCount)), now);
			case POLICY_REJECTED, PERMANENT -> {
				status = JobStatus.FAILED;
				finishedAt = now;
			}
		}
	}

	/** The worker died or hung. The paid call may already have gone out, so the attempt still counts. */
	public void expireLease(Instant now) {
		requireStatus(JobStatus.RUNNING);
		if (lockedUntil.isAfter(now)) {
			throw new DomainException("JOB_LEASE_ACTIVE", "lease of job " + id + " runs until " + lockedUntil);
		}
		lastErrorCode = "LEASE_EXPIRED";
		lastErrorMessage = "worker " + lockedBy + " did not finish before " + lockedUntil;
		unlock(now);
		retryOrFail(now, now);
	}

	/**
	 * The app was closed or restarted while this try ran. The try keeps its number, and once in a row it is not
	 * counted against the job: closing the app is not the job's failure. A second cut in a row counts, so a job
	 * that brings the app down cannot run for ever.
	 */
	public void cutByRestart(Instant now) {
		requireStatus(JobStatus.RUNNING);
		boolean again = RESTARTED.equals(lastErrorCode);
		lastErrorCode = RESTARTED;
		lastErrorMessage = "the app was closed while worker " + lockedBy + " ran this try";
		unlock(now);
		if (!again) {
			maxAttempts++;
		}
		retryOrFail(now, now);
	}

	/** Other jobs wait with the one the plan just refused, instead of each asking and being refused in turn. */
	public boolean waitsForQuota() {
		return status == JobStatus.BLOCKED_QUOTA;
	}

	public void blockForBudget(String reasonCode, Instant now) {
		requireStatus(JobStatus.QUEUED);
		status = JobStatus.BLOCKED_BUDGET;
		lastErrorCode = reasonCode;
		lastErrorMessage = "estimated " + estimatedCost + " would exceed the limit";
		updatedAt = now;
	}

	/** A quota block whose wait is over goes back in the queue by itself; budget blocks wait for the user. */
	public boolean quotaWaitOver(Instant now) {
		return status == JobStatus.BLOCKED_QUOTA && !nextRunAt.isAfter(now);
	}

	public void resume(Instant now) {
		if (status != JobStatus.BLOCKED_BUDGET && status != JobStatus.BLOCKED_QUOTA) {
			throw new DomainException("JOB_NOT_BLOCKED", "job " + id + " is " + status);
		}
		if (attemptCount >= maxAttempts) {
			status = JobStatus.FAILED;
			finish(now);
			return;
		}
		status = JobStatus.QUEUED;
		nextRunAt = now;
		updatedAt = now;
	}

	/** A failed or cancelled job that is asked for again runs again, with a fresh set of tries after the used ones. */
	public void revive(Instant now) {
		if (status != JobStatus.FAILED && status != JobStatus.CANCELLED) {
			throw new DomainException("JOB_NOT_ENDED", "job " + id + " is " + status);
		}
		maxAttempts = attemptCount + type.defaultMaxAttempts();
		status = JobStatus.QUEUED;
		nextRunAt = now;
		finishedAt = null;
		updatedAt = now;
	}

	/** Ended without a result: nothing will run it again unless somebody asks. */
	public boolean abandoned() {
		return status == JobStatus.FAILED || status == JobStatus.CANCELLED;
	}

	public void cancel(Instant now) {
		if (status != JobStatus.QUEUED && status != JobStatus.BLOCKED_BUDGET && status != JobStatus.BLOCKED_QUOTA) {
			throw new DomainException("JOB_NOT_CANCELLABLE", "job " + id + " is " + status);
		}
		status = JobStatus.CANCELLED;
		finish(now);
	}

	private void retryOrFail(Instant retryAt, Instant now) {
		if (attemptCount < maxAttempts) {
			status = JobStatus.QUEUED;
			nextRunAt = retryAt;
		}
		else {
			status = JobStatus.FAILED;
			finishedAt = now;
		}
	}

	private void finish(Instant now) {
		unlock(now);
		finishedAt = now;
	}

	private void unlock(Instant now) {
		lockedBy = null;
		lockedUntil = null;
		updatedAt = now;
	}

	private void requireStatus(JobStatus expected) {
		if (status != expected) {
			throw new DomainException("JOB_INVALID_STATE", "job " + id + " is " + status + ", expected " + expected);
		}
	}

	public UUID id() {
		return id;
	}

	public JobType type() {
		return type;
	}

	public JobStatus status() {
		return status;
	}

	public int attemptCount() {
		return attemptCount;
	}

	public boolean billable() {
		return billable;
	}

	public Money estimatedCost() {
		return estimatedCost;
	}

	public UUID lookbookId() {
		return lookbookId;
	}

	public Snapshot snapshot() {
		return new Snapshot(id, type, idempotencyKey, lookbookId, targetType, targetId, input, priority, maxAttempts,
				billable, estimatedCost, createdAt, version, status, attemptCount, nextRunAt, lockedBy, lockedUntil,
				actualCost, lastErrorCode, lastErrorMessage, startedAt, finishedAt, updatedAt);
	}

	/** Full state, for persistence and read models. */
	public record Snapshot(UUID id, JobType type, String idempotencyKey, UUID lookbookId, String targetType,
			UUID targetId, JobInput input, int priority, int maxAttempts, boolean billable, Money estimatedCost,
			Instant createdAt, int version, JobStatus status, int attemptCount, Instant nextRunAt, String lockedBy,
			Instant lockedUntil, Money actualCost, String lastErrorCode, String lastErrorMessage, Instant startedAt,
			Instant finishedAt, Instant updatedAt) {
	}

}
