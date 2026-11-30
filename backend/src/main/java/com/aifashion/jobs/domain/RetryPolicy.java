package com.aifashion.jobs.domain;

import java.time.Duration;

/**
 * Exponential backoff between automatic retries. The number of retries is bounded by the job's max attempts (J2).
 */
public record RetryPolicy(Duration base, Duration max) {

	public static final RetryPolicy DEFAULT = new RetryPolicy(Duration.ofSeconds(30), Duration.ofMinutes(10));

	public RetryPolicy {
		if (base.isNegative() || base.isZero() || max.compareTo(base) < 0) {
			throw new IllegalArgumentException("need 0 < base <= max");
		}
	}

	/** Delay before the next try, after {@code attemptsDone} attempts. */
	public Duration backoff(int attemptsDone) {
		int exponent = Math.max(0, Math.min(attemptsDone - 1, 20));
		Duration delay = base.multipliedBy(1L << exponent);
		return delay.compareTo(max) > 0 ? max : delay;
	}

}
