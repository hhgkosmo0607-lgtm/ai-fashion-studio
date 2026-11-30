package com.aifashion.jobs.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.aifashion.jobs.api.FailureKind;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.JobType;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.money.Money;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GenerationJobTest {

	private static final Instant T0 = Instant.parse("2026-11-04T10:00:00Z");
	private static final Duration LEASE = Duration.ofMinutes(10);
	private static final RetryPolicy RETRY = new RetryPolicy(Duration.ofSeconds(30), Duration.ofMinutes(10));

	private GenerationJob newJob() {
		return GenerationJob.queue(UUID.randomUUID(), JobType.GENERATE_OUTFIT_IMAGE, "k", null, "outfit",
				UUID.randomUUID(), com.aifashion.jobs.api.JobInput.EMPTY, 0, true, Money.usd("0.10"), T0);
	}

	@Test
	void happyPath() {
		var job = newJob();
		job.start("w1", LEASE, T0);
		assertThat(job.status()).isEqualTo(JobStatus.RUNNING);
		assertThat(job.attemptCount()).isEqualTo(1);
		job.succeed(Money.usd("0.08"), T0.plusSeconds(60));
		assertThat(job.status()).isEqualTo(JobStatus.SUCCEEDED);
		assertThat(job.snapshot().actualCost()).isEqualTo(Money.usd("0.08"));
		assertThat(job.snapshot().lockedBy()).isNull();
	}

	@Test
	void transientFailureRequeuesWithBackoffThenFailsWhenAttemptsRunOut() {
		var job = newJob();
		job.start("w1", LEASE, T0);
		job.fail(FailureKind.TRANSIENT, "HTTP_503", "busy", Money.ZERO, RETRY, T0);
		assertThat(job.status()).isEqualTo(JobStatus.QUEUED);
		assertThat(job.snapshot().nextRunAt()).isEqualTo(T0.plusSeconds(30));

		job.start("w1", LEASE, T0);
		job.fail(FailureKind.TIMEOUT, "TIMEOUT", "slow", Money.ZERO, RETRY, T0);
		assertThat(job.snapshot().nextRunAt()).isEqualTo(T0.plusSeconds(60));

		job.start("w1", LEASE, T0);
		job.fail(FailureKind.TRANSIENT, "HTTP_503", "busy", Money.ZERO, RETRY, T0);
		assertThat(job.status()).isEqualTo(JobStatus.FAILED);
		assertThat(job.attemptCount()).isEqualTo(3);
		assertThat(job.snapshot().finishedAt()).isEqualTo(T0);
	}

	@Test
	void cannotStartBeyondMaxAttempts() {
		var exhausted = GenerationJob.restore(withAttempts(newJob().snapshot(), 3));
		assertThatThrownBy(() -> exhausted.start("w1", LEASE, T0)).isInstanceOf(DomainException.class)
			.hasMessageContaining("used all 3 attempts");
	}

	@Test
	void policyRejectionIsNotRetried() {
		var job = newJob();
		job.start("w1", LEASE, T0);
		job.fail(FailureKind.POLICY_REJECTED, "SAFETY", "refused", Money.usd("0.01"), RETRY, T0);
		assertThat(job.status()).isEqualTo(JobStatus.FAILED);
		assertThat(job.snapshot().actualCost()).isEqualTo(Money.usd("0.01"));
	}

	@Test
	void quotaExhaustionBlocksAndCanResume() {
		var job = newJob();
		job.start("w1", LEASE, T0);
		job.fail(FailureKind.QUOTA_EXHAUSTED, "USAGE_LIMIT", "try again at 3:41 PM", Money.ZERO, RETRY, T0);
		assertThat(job.status()).isEqualTo(JobStatus.BLOCKED_QUOTA);
		assertThat(job.snapshot().maxAttempts() - job.attemptCount()).as("a refused try does not use up an attempt")
			.isEqualTo(newJob().snapshot().maxAttempts());
		assertThat(job.quotaWaitOver(T0.plusSeconds(60))).isFalse();
		assertThat(job.quotaWaitOver(T0.plus(GenerationJob.QUOTA_RECHECK))).isTrue();
		job.resume(T0.plusSeconds(3600));
		assertThat(job.status()).isEqualTo(JobStatus.QUEUED);
		assertThat(job.snapshot().nextRunAt()).isEqualTo(T0.plusSeconds(3600));
	}

	@Test
	void expiredLeaseCountsAsAnAttempt() {
		var job = newJob();
		job.start("w1", LEASE, T0);
		assertThatThrownBy(() -> job.expireLease(T0.plusSeconds(60))).isInstanceOf(DomainException.class);
		job.expireLease(T0.plus(LEASE).plusSeconds(1));
		assertThat(job.status()).isEqualTo(JobStatus.QUEUED);
		assertThat(job.attemptCount()).isEqualTo(1);
		assertThat(job.snapshot().lastErrorCode()).isEqualTo("LEASE_EXPIRED");
	}

	@Test
	void budgetBlockOnlyFromQueuedAndCancelAfterwards() {
		var job = newJob();
		job.blockForBudget("DAILY_LIMIT", T0);
		assertThat(job.status()).isEqualTo(JobStatus.BLOCKED_BUDGET);
		job.cancel(T0);
		assertThat(job.status()).isEqualTo(JobStatus.CANCELLED);
		assertThatThrownBy(() -> job.resume(T0)).isInstanceOf(DomainException.class);
	}

	@Test
	void runningJobCannotBeCancelled() {
		var job = newJob();
		job.start("w1", LEASE, T0);
		assertThatThrownBy(() -> job.cancel(T0)).isInstanceOf(DomainException.class);
	}

	private static GenerationJob.Snapshot withAttempts(GenerationJob.Snapshot s, int attempts) {
		return new GenerationJob.Snapshot(s.id(), s.type(), s.idempotencyKey(), s.lookbookId(), s.targetType(),
				s.targetId(), s.input(), s.priority(), s.maxAttempts(), s.billable(), s.estimatedCost(), s.createdAt(),
				s.version(), s.status(), attempts, s.nextRunAt(), s.lockedBy(), s.lockedUntil(), s.actualCost(),
				s.lastErrorCode(), s.lastErrorMessage(), s.startedAt(), s.finishedAt(), s.updatedAt());
	}

}
