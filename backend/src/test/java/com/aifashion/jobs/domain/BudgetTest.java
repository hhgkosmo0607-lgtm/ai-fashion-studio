package com.aifashion.jobs.domain;

import java.time.Duration;

import com.aifashion.platform.money.Money;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BudgetTest {

	private final Budget budget = new Budget(Money.usd("1.00"), Money.usd("20.00"), Money.usd("1.00"));

	private static Spending spent(String today, String month, String lookbook, String reserved, String lookbookReserved) {
		return new Spending(Money.usd(today), Money.usd(month), Money.usd(lookbook), Money.usd(reserved),
				Money.usd(lookbookReserved));
	}

	@Test
	void allowsWhenEverythingFits() {
		assertThat(budget.decide(Money.usd("0.10"), Spending.NONE, true).allowed()).isTrue();
	}

	@Test
	void reachingTheLimitExactlyIsAllowedGoingOverIsNot() {
		assertThat(budget.decide(Money.usd("0.10"), spent("0.90", "0.90", "0", "0", "0"), true).allowed()).isTrue();
		assertThat(budget.decide(Money.usd("0.100001"), spent("0.90", "0.90", "0", "0", "0"), true))
			.isEqualTo(new BudgetDecision.Block("DAILY_LIMIT"));
	}

	@Test
	void runningJobsReserveTheirEstimate() {
		assertThat(budget.decide(Money.usd("0.30"), spent("0.50", "0.50", "0", "0.30", "0"), false))
			.isEqualTo(new BudgetDecision.Block("DAILY_LIMIT"));
	}

	@Test
	void monthlyLimit() {
		assertThat(budget.decide(Money.usd("0.10"), spent("0", "19.95", "0", "0", "0"), false))
			.isEqualTo(new BudgetDecision.Block("MONTHLY_LIMIT"));
	}

	@Test
	void lookbookLimitAppliesOnlyToLookbookJobs() {
		Spending s = spent("0", "0", "0.80", "0", "0.15");
		assertThat(budget.decide(Money.usd("0.10"), s, true)).isEqualTo(new BudgetDecision.Block("LOOKBOOK_LIMIT"));
		assertThat(budget.decide(Money.usd("0.10"), s, false).allowed()).isTrue();
	}

	@Test
	void hardCapStopsPaidWorkOnceOverButSubscriptionWorkContinues() {
		Spending over = spent("1.20", "1.20", "0", "0", "0");
		assertThat(budget.decide(Money.usd("0.000001"), over, false).allowed()).isFalse();
		assertThat(budget.decide(Money.ZERO, over, false).allowed()).isTrue();
	}

	@Test
	void retryBackoffDoublesUpToMax() {
		var policy = new RetryPolicy(Duration.ofSeconds(30), Duration.ofMinutes(2));
		assertThat(policy.backoff(1)).isEqualTo(Duration.ofSeconds(30));
		assertThat(policy.backoff(2)).isEqualTo(Duration.ofSeconds(60));
		assertThat(policy.backoff(3)).isEqualTo(Duration.ofSeconds(120));
		assertThat(policy.backoff(10)).isEqualTo(Duration.ofSeconds(120));
	}

}
