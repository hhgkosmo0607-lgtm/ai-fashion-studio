package com.aifashion.jobs.application;

import java.math.BigDecimal;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.jobs")
public record JobsProperties(int workers, Duration pollInterval, Duration lease, Duration reaperInterval,
		Boolean scheduling) {

	public JobsProperties {
		scheduling = scheduling == null || scheduling;
		if (workers < 1) {
			throw new IllegalArgumentException("app.jobs.workers must be >= 1");
		}
	}

	@ConfigurationProperties("app.budget")
	public record BudgetProperties(BigDecimal dailyUsd, BigDecimal monthlyUsd, BigDecimal perLookbookUsd) {
	}

}
