package com.aifashion.jobs.api;

import java.time.Instant;
import java.util.UUID;

import com.aifashion.platform.money.Money;

public record JobView(UUID id, JobType type, JobStatus status, UUID lookbookId, UUID targetId, int attemptCount,
		int maxAttempts, Money estimatedCost, Money actualCost, String lastErrorCode, String lastErrorMessage,
		Instant createdAt, Instant finishedAt) {
}
