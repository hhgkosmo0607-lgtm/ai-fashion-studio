package com.aifashion.jobs.application;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.jobs.api.CostSummary;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobView;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.jobs.application.port.JobRepository;
import com.aifashion.jobs.domain.GenerationJob;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class JobsService implements Jobs {

	private final JobRepository jobs;
	private final BudgetGuard budgetGuard;
	private final Clock clock;
	private final JobEndings endings;

	JobsService(JobRepository jobs, BudgetGuard budgetGuard, Clock clock, JobEndings endings) {
		this.jobs = jobs;
		this.endings = endings;
		this.budgetGuard = budgetGuard;
		this.clock = clock;
	}

	@Override
	@Transactional
	public JobView enqueue(JobRequest request) {
		GenerationJob job = GenerationJob.queue(Ids.newId(clock), request.type(), request.idempotencyKey(),
				request.lookbookId(), request.targetType(), request.targetId(), request.input(), request.priority(),
				request.billable(), request.estimatedCost(), clock.instant());
		if (jobs.insertIfAbsent(job)) {
			return JobViews.of(job);
		}
		Optional<GenerationJob> active = request.targetId() == null ? Optional.empty()
				: jobs.findActive(request.type(), request.targetId());
		Optional<GenerationJob> same = jobs.findByIdempotencyKey(request.idempotencyKey());
		if (same.isPresent() && same.get().abandoned() && active.isEmpty()) {
			// asking again for work that failed or was cancelled runs it again: before, the dead job came back and
			// nothing happened, so a cover that failed three times could never be made (review of 2026-11-27).
			// Finished work still comes back as it is: asking twice never pays twice.
			GenerationJob again = same.get();
			again.revive(clock.instant());
			jobs.update(again);
			return JobViews.of(again);
		}
		return same.or(() -> active)
			.map(JobViews::of)
			.orElseThrow(() -> new DomainException("JOB_CONFLICT", "job could not be queued: " + request.idempotencyKey()));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<JobView> find(UUID jobId) {
		return jobs.findById(jobId).map(JobViews::of);
	}

	@Override
	@Transactional(readOnly = true)
	public java.util.List<JobView> forLookbook(UUID lookbookId) {
		return jobs.findByLookbook(lookbookId).stream().map(JobViews::of).toList();
	}

	@Override
	@Transactional
	public JobView resume(UUID jobId) {
		GenerationJob job = load(jobId);
		job.resume(clock.instant());
		jobs.update(job);
		endings.tell(job);
		return JobViews.of(job);
	}

	@Override
	@Transactional
	public JobView cancel(UUID jobId) {
		GenerationJob job = load(jobId);
		job.cancel(clock.instant());
		jobs.update(job);
		endings.tell(job);
		return JobViews.of(job);
	}

	@Override
	@Transactional(readOnly = true)
	public CostSummary costSummary() {
		return budgetGuard.summary();
	}

	@Override
	public com.aifashion.jobs.api.QuotaWait quotaWait() {
		return jobs.quotaWait();
	}

	private GenerationJob load(UUID jobId) {
		return jobs.findById(jobId).orElseThrow(() -> new NotFoundException("job", jobId));
	}

}
