package com.aifashion.jobs.domain;

import com.aifashion.platform.money.Money;

/**
 * Money already recorded in the ledger, plus the estimates of billable jobs that are running right now
 * ({@code reserved}) and so have not reached the ledger yet.
 */
public record Spending(Money today, Money thisMonth, Money lookbook, Money reserved, Money lookbookReserved) {

	public static final Spending NONE = new Spending(Money.ZERO, Money.ZERO, Money.ZERO, Money.ZERO, Money.ZERO);

}
