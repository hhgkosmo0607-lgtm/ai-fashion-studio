package com.aifashion.jobs.api;

import com.aifashion.platform.money.Money;

public record CostSummary(Money spentToday, Money dailyLimit, Money spentThisMonth, Money monthlyLimit,
		Money reserved) {
}
