package com.aifashion.jobs.adapter.in.web;

import java.util.UUID;

import com.aifashion.jobs.api.CostSummary;
import com.aifashion.jobs.api.JobView;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.jobs.api.QuotaWait;
import com.aifashion.platform.NotFoundException;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class JobController {

	private final Jobs jobs;

	JobController(Jobs jobs) {
		this.jobs = jobs;
	}

	@GetMapping("/jobs/{id}")
	JobView get(@PathVariable UUID id) {
		return jobs.find(id).orElseThrow(() -> new NotFoundException("job", id));
	}

	@PostMapping("/jobs/{id}/cancel")
	JobView cancel(@PathVariable UUID id) {
		return jobs.cancel(id);
	}

	/** For jobs stopped by the budget or the subscription quota. */
	@PostMapping("/jobs/{id}/resume")
	JobView resume(@PathVariable UUID id) {
		return jobs.resume(id);
	}

	/** For the notice "ChatGPT 한도에 걸려 기다리는 작업" in the web app. */
	@GetMapping("/jobs/quota-wait")
	QuotaWait quotaWait() {
		return jobs.quotaWait();
	}

	@GetMapping("/costs/summary")
	CostSummary costSummary() {
		return jobs.costSummary();
	}

}
