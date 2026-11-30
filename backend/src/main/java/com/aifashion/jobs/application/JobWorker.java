package com.aifashion.jobs.application;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.aifashion.jobs.api.FailureKind;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.application.port.JobRepository;
import com.aifashion.jobs.domain.BudgetDecision;
import com.aifashion.jobs.domain.GenerationJob;
import com.aifashion.jobs.domain.RetryPolicy;
import com.aifashion.platform.money.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.annotation.PreDestroy;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Claims jobs in a short transaction, runs the handler with no transaction open (calls can take minutes),
 * then applies the outcome, its state changes and the ledger entries in a second short transaction.
 */
@Service
public class JobWorker {

	private static final Logger log = LoggerFactory.getLogger(JobWorker.class);

	private final JobRepository jobs;
	private final BudgetGuard budgetGuard;
	private final Map<JobType, JobHandler> handlers = new EnumMap<>(JobType.class);
	private final JobsProperties properties;
	private final TransactionTemplate tx;
	private final Clock clock;
	private final JobEndings endings;
	private final RetryPolicy retryPolicy = RetryPolicy.DEFAULT;
	private final Semaphore slots;
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
	/**
	 * How many lease lengths of renewing a single attempt gets. Renewals come three per lease, and the last one
	 * still gives a whole lease, so a hanging handler is let go after seven leases (70 minutes at the default ten).
	 */
	static final int MAX_RENEWALS = 6;
	/** Tries this process is running now, with the number of renewals each has had. */
	private final Map<UUID, AtomicInteger> inFlight = new java.util.concurrent.ConcurrentHashMap<>();
	private volatile boolean stopping;
	private final ScheduledExecutorService renewer = Executors.newSingleThreadScheduledExecutor(
			Thread.ofPlatform().daemon().name("job-lease-renewer").factory());
	private final String workerId = "worker-" + UUID.randomUUID().toString().substring(0, 8);

	JobWorker(JobRepository jobs, BudgetGuard budgetGuard, List<JobHandler> handlers, JobsProperties properties,
			TransactionTemplate tx, Clock clock, JobEndings endings) {
		this.jobs = jobs;
		this.endings = endings;
		this.budgetGuard = budgetGuard;
		this.properties = properties;
		this.tx = tx;
		this.clock = clock;
		this.slots = new Semaphore(properties.workers());
		for (JobHandler handler : handlers) {
			if (this.handlers.put(handler.type(), handler) != null) {
				throw new IllegalStateException("two handlers for " + handler.type());
			}
		}
	}

	/** Fills free worker slots with runnable jobs; called by the scheduler adapter. */
	public void poll() {
		while (slots.tryAcquire()) {
			Optional<Claimed> claimed;
			try {
				claimed = claimNext();
			}
			catch (RuntimeException e) {
				slots.release();
				throw e;
			}
			if (claimed.isEmpty()) {
				slots.release();
				return;
			}
			executor.submit(() -> {
				try {
					run(claimed.get());
				}
				finally {
					slots.release();
				}
			});
		}
	}

	/** Claims and runs at most one job on the calling thread. For tests and manual runs. */
	public boolean runOnce() {
		Optional<Claimed> claimed = claimNext();
		claimed.ifPresent(this::run);
		return claimed.isPresent();
	}

	Optional<Claimed> claimNext() {
		return tx.execute(status -> {
			Instant now = clock.instant();
			while (true) {
				Optional<GenerationJob> next = jobs.lockNextRunnable(now);
				if (next.isEmpty()) {
					return Optional.empty();
				}
				GenerationJob job = next.get();
				if (budgetGuard.decide(job) instanceof BudgetDecision.Block block) {
					job.blockForBudget(block.reasonCode(), now);
					jobs.update(job);
					log.info("job {} blocked by budget: {}", job.id(), block.reasonCode());
					continue;
				}
				job.start(workerId, properties.lease(), now);
				jobs.update(job);
				var s = job.snapshot();
				return Optional.of(new Claimed(job.id(), new JobContext(s.id(), s.type(), s.attemptCount(), s.lookbookId(),
						s.targetType(), s.targetId(), s.input()), now));
			}
		});
	}

	private void run(Claimed claimed) {
		JobContext context = claimed.context();
		JobOutcome outcome;
		JobHandler handler = handlers.get(context.type());
		if (handler == null) {
			outcome = JobOutcome.failed(FailureKind.PERMANENT, "NO_HANDLER", "no handler for " + context.type());
		}
		else {
			AtomicInteger renewals = new AtomicInteger();
			inFlight.put(claimed.jobId(), renewals);
			ScheduledFuture<?> renewal = keepLease(claimed, renewals);
			try {
				outcome = handler.handle(context);
			}
			catch (RuntimeException e) {
				log.warn("handler for job {} threw", context.jobId(), e);
				outcome = JobOutcome.failed(FailureKind.TRANSIENT, "HANDLER_EXCEPTION", e.getClass().getSimpleName());
			}
			finally {
				renewal.cancel(false);
			}
		}
		try {
			if (stopping && outcome instanceof JobOutcome.Failed) {
				// the app is closing and cut the handler short: this is not the job's failure. The job stays RUNNING
				// and the next start takes it back (LeaseReaper.takeBackAfterRestart).
				log.info("job {} was cut by the app closing; it runs again after the restart", context.jobId());
				return;
			}
			record(claimed, outcome);
		}
		finally {
			inFlight.remove(claimed.jobId());
		}
	}

	/**
	 * A handler may make several provider calls of some minutes each, so one fixed lease cannot fit every job. While
	 * the handler runs, the lease is moved forward; the reaper then only takes jobs whose worker really died. A handler
	 * that hangs is still let go after {@link #MAX_RENEWALS} leases.
	 */
	private ScheduledFuture<?> keepLease(Claimed claimed, AtomicInteger renewals) {
		long every = Math.max(1, properties.lease().toMillis() / 3);
		return renewer.scheduleAtFixedRate(() -> renewLease(claimed, renewals), every, every, TimeUnit.MILLISECONDS);
	}

	/**
	 * True while this process is running the job and has not given up on it. The reaper leaves such a job alone even
	 * when its lease has run out: after the Mac slept, the wall clock is past the lease before the renewal timer
	 * (which stood still with the machine) fires, and the handler is alive and about to renew.
	 */
	public boolean holds(UUID jobId) {
		AtomicInteger renewals = inFlight.get(jobId);
		return renewals != null && renewals.get() <= MAX_RENEWALS * 3;
	}

	public String workerId() {
		return workerId;
	}

	/** One renewal; false when the lease was left alone. */
	boolean renewLease(Claimed claimed, AtomicInteger renewals) {
		if (renewals.incrementAndGet() > MAX_RENEWALS * 3) {
			return false;
		}
		try {
			return jobs.extendLease(claimed.jobId(), claimed.context().attemptNo(), workerId, clock.instant().plus(properties.lease()));
		}
		catch (RuntimeException e) {
			log.warn("could not renew the lease of job {}", claimed.jobId(), e);
			return false;
		}
	}

	/**
	 * Applies the outcome only if the job still belongs to this attempt (the lease may have expired and the reaper moved
	 * on). The handler's state changes, the ledger rows and the job status commit together. If the state changes fail,
	 * nothing of them is kept and the attempt is recorded as a transient failure instead.
	 */
	private void record(Claimed claimed, JobOutcome outcome) {
		GenerationJob applied;
		try {
			applied = tx.execute(status -> apply(claimed, outcome, true));
		}
		catch (RuntimeException e) {
			log.warn("applying the result of job {} failed", claimed.jobId(), e);
			JobOutcome failed = JobOutcome.failed(FailureKind.TRANSIENT, "COMMIT_FAILED", e.getClass().getSimpleName(),
					outcome.attempts());
			applied = tx.execute(status -> apply(claimed, failed, false));
		}
		if (applied != null) {
			endings.tell(applied);
		}
	}

	/** @return the job as it was saved, or null when the result was discarded */
	private GenerationJob apply(Claimed claimed, JobOutcome outcome, boolean withCommit) {
		Instant now = clock.instant();
		GenerationJob job = jobs.findById(claimed.jobId()).orElseThrow();
		writeAttempts(claimed, outcome, now);
		if (job.status() != JobStatus.RUNNING || job.attemptCount() != claimed.context().attemptNo()) {
			// the provider was called and is in the ledger, but the result belongs to nobody now
			log.warn("job {} changed while running (now {}), result discarded", job.id(), job.status());
			return null;
		}
		if (withCommit) {
			outcome.commit().run();
		}
		Money cost = outcome.attempts().stream().map(a -> a.cost()).reduce(Money.ZERO, Money::plus);
		switch (outcome) {
			case JobOutcome.Succeeded ignored -> job.succeed(cost, now);
			case JobOutcome.Failed f -> job.fail(f.kind(), f.code(), f.message(), cost, retryPolicy, now);
		}
		jobs.update(job);
		if (job.waitsForQuota()) {
			// the plan is used up for every job, not only this one
			jobs.postponeQuotaBlocked(now.plus(GenerationJob.QUOTA_RECHECK));
		}
		return job;
	}

	private void writeAttempts(Claimed claimed, JobOutcome outcome, Instant now) {
		String status = switch (outcome) {
			case JobOutcome.Succeeded ignored -> "SUCCEEDED";
			case JobOutcome.Failed f -> switch (f.kind()) {
				case TIMEOUT -> "TIMEOUT";
				case POLICY_REJECTED -> "REJECTED_POLICY";
				case QUOTA_EXHAUSTED -> "QUOTA_EXHAUSTED";
				case TRANSIENT, PERMANENT -> "FAILED";
			};
		};
		String code = outcome instanceof JobOutcome.Failed f ? f.code() : null;
		String detail = outcome instanceof JobOutcome.Failed f ? f.message() : null;
		List<com.aifashion.jobs.api.AttemptRecord> attempts = outcome.attempts();
		for (int call = 0; call < attempts.size(); call++) {
			// earlier calls in the same attempt succeeded on their own; only the last carries the outcome
			boolean last = call == attempts.size() - 1;
			jobs.insertAttempt(claimed.jobId(), claimed.context().attemptNo(), call, claimed.context().lookbookId(),
					attempts.get(call), last ? status : "SUCCEEDED", last ? code : null, last ? detail : null,
					claimed.startedAt(), now);
		}
	}

	@PreDestroy
	void shutdown() {
		stopping = true;
		renewer.shutdownNow();
		executor.shutdownNow();
	}

	record Claimed(UUID jobId, JobContext context, Instant startedAt) {
	}

}
