package com.aifashion.jobs.api;

import java.util.Objects;
import java.util.UUID;

import com.aifashion.platform.money.Money;

/**
 * @param idempotencyKey same key, same job (J1); e.g. {@code GEN_OUTFIT:{outfitId}:{promptHash}:{requestSeq}}
 * @param estimatedCost what the budget check reserves before the job runs
 */
public record JobRequest(JobType type, String idempotencyKey, UUID lookbookId, String targetType, UUID targetId,
		JobInput input, int priority, boolean billable, Money estimatedCost) {

	public JobRequest {
		Objects.requireNonNull(type, "type");
		if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 200) {
			throw new IllegalArgumentException("idempotency key must be 1..200 chars");
		}
		input = input == null ? JobInput.EMPTY : input;
		estimatedCost = estimatedCost == null ? Money.ZERO : estimatedCost;
	}

	public static JobRequest free(JobType type, String idempotencyKey, JobInput input) {
		return new JobRequest(type, idempotencyKey, null, null, null, input, 0, false, Money.ZERO);
	}

}
