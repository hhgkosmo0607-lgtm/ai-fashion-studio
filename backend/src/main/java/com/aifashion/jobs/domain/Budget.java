package com.aifashion.jobs.domain;

import java.util.Objects;

import com.aifashion.platform.money.Money;

/**
 * USD limits (PRD F9). A paid job may start only if, counting what is already spent and reserved,
 * its estimate still fits under every limit (J3). Limits are hard: reaching one exactly is allowed,
 * going over by a cent is not.
 */
public record Budget(Money daily, Money monthly, Money perLookbook) {

	public Budget {
		Objects.requireNonNull(daily);
		Objects.requireNonNull(monthly);
		Objects.requireNonNull(perLookbook);
	}

	public BudgetDecision decide(Money estimate, Spending spending, boolean forLookbook) {
		if (estimate.isZero()) {
			// subscription work costs nothing; its limit is the provider quota, not this budget
			return new BudgetDecision.Allow();
		}
		Money committed = spending.reserved().plus(estimate);
		if (spending.today().plus(committed).isGreaterThan(daily)) {
			return new BudgetDecision.Block("DAILY_LIMIT");
		}
		if (spending.thisMonth().plus(committed).isGreaterThan(monthly)) {
			return new BudgetDecision.Block("MONTHLY_LIMIT");
		}
		if (forLookbook && spending.lookbook().plus(spending.lookbookReserved()).plus(estimate).isGreaterThan(perLookbook)) {
			return new BudgetDecision.Block("LOOKBOOK_LIMIT");
		}
		return new BudgetDecision.Allow();
	}

}
