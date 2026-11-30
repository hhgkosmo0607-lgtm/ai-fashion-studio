package com.aifashion.jobs.domain;

public sealed interface BudgetDecision {

	record Allow() implements BudgetDecision {
	}

	/** @param reasonCode DAILY_LIMIT, MONTHLY_LIMIT or LOOKBOOK_LIMIT */
	record Block(String reasonCode) implements BudgetDecision {
	}

	default boolean allowed() {
		return this instanceof Allow;
	}

}
