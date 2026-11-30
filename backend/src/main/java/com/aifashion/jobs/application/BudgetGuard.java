package com.aifashion.jobs.application;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

import com.aifashion.jobs.api.CostSummary;
import com.aifashion.jobs.application.port.JobRepository;
import com.aifashion.jobs.domain.Budget;
import com.aifashion.jobs.domain.BudgetDecision;
import com.aifashion.jobs.domain.GenerationJob;
import com.aifashion.jobs.domain.Spending;
import com.aifashion.platform.money.Money;

import org.springframework.stereotype.Component;

/**
 * Applies the budget to a job about to start. Days and months follow Korean time, which is how the user thinks about them.
 */
@Component
class BudgetGuard {

	static final ZoneId BUDGET_ZONE = ZoneId.of("Asia/Seoul");

	private final JobRepository jobs;
	private final Budget budget;
	private final Clock clock;

	BudgetGuard(JobRepository jobs, JobsProperties.BudgetProperties properties, Clock clock) {
		this.jobs = jobs;
		this.budget = new Budget(Money.usd(properties.dailyUsd()), Money.usd(properties.monthlyUsd()),
				Money.usd(properties.perLookbookUsd()));
		this.clock = clock;
	}

	BudgetDecision decide(GenerationJob job) {
		if (!job.billable()) {
			return new BudgetDecision.Allow();
		}
		return budget.decide(job.estimatedCost(), spending(job.lookbookId()), job.lookbookId() != null);
	}

	CostSummary summary() {
		Spending s = spending(null);
		return new CostSummary(s.today(), budget.daily(), s.thisMonth(), budget.monthly(), s.reserved());
	}

	private Spending spending(UUID lookbookId) {
		ZonedDateTime now = ZonedDateTime.now(clock.withZone(BUDGET_ZONE));
		ZonedDateTime dayStart = now.toLocalDate().atStartOfDay(BUDGET_ZONE);
		ZonedDateTime monthStart = now.toLocalDate().withDayOfMonth(1).atStartOfDay(BUDGET_ZONE);
		return jobs.spending(dayStart.toInstant(), monthStart.toInstant(), lookbookId);
	}

}
