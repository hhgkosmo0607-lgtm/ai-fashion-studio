package com.aifashion.jobs.api;

import com.aifashion.platform.money.Money;

/**
 * One call to an external provider, as written to the cost ledger.
 */
public record AttemptRecord(String provider, String model, Operation operation, String requestHash,
		String providerRequestId, Integer inputTokens, Integer outputTokens, int imageCount, Money cost,
		CostSource costSource, long latencyMs) {

	public enum Operation {

		GENERATE, EDIT, JUDGE, CHAT, RENDER

	}

	public enum CostSource {

		PROVIDER_REPORTED, ESTIMATED_FROM_PRICE_TABLE,
		/** ChatGPT subscription via Codex CLI: no money, only the image count matters */
		SUBSCRIPTION

	}

	public AttemptRecord {
		cost = cost == null ? Money.ZERO : cost;
	}

}
