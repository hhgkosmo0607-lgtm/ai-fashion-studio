package com.aifashion.jobs.application;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobInput;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.domain.GenerationJob;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.platform.money.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.jobs.lease=5m", "app.budget.daily-usd=1.00",
		"app.budget.monthly-usd=20.00", "app.budget.per-lookbook-usd=1.00", "app.storage.root=${java.io.tmpdir}/aifs-test" })
@Import({ TestcontainersConfiguration.class, JobQueueIntegrationTest.Fakes.class })
class JobQueueIntegrationTest {

	@Autowired
	Jobs jobs;

	@Autowired
	com.aifashion.jobs.application.port.JobRepository repository;

	@Autowired
	BudgetGuard budgetGuard;

	@Autowired
	JobsProperties properties;

	@Autowired
	org.springframework.transaction.support.TransactionTemplate tx;

	JobWorker worker;

	LeaseReaper reaper;

	LeaseReaper restarted;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	MutableClock clock;

	@Autowired
	ScriptedHandler handler;

	@BeforeEach
	void clean() {
		var handlers = java.util.Arrays.stream(JobType.values()).map(t -> Fakes.handler(t, handler)).toList();
		var endings = new JobEndings(handlers, tx);
		worker = new JobWorker(repository, budgetGuard, handlers, properties, tx, clock, endings);
		reaper = new LeaseReaper(repository, tx, clock, endings, worker);
		// the app after a restart: its own worker, which holds none of the jobs the first one was running
		restarted = new LeaseReaper(repository, tx, clock, endings,
				new JobWorker(repository, budgetGuard, handlers, properties, tx, clock, endings));
		jdbc.sql("DELETE FROM generation_attempts").update();
		jdbc.sql("DELETE FROM generation_jobs").update();
		handler.reset();
	}

	@Test
	void sameIdempotencyKeyReturnsTheSameJob() {
		var first = jobs.enqueue(JobRequest.free(JobType.RENDER_CAROUSEL, "render:1", JobInput.of("x", "1")));
		var second = jobs.enqueue(JobRequest.free(JobType.RENDER_CAROUSEL, "render:1", JobInput.of("x", "2")));
		assertThat(second.id()).isEqualTo(first.id());
		assertThat(count("SELECT count(*) FROM generation_jobs")).isEqualTo(1);
	}

	@Test
	void secondActiveJobForSameTargetReturnsTheRunningOne() {
		UUID asset = UUID.randomUUID();
		var first = jobs.enqueue(request(JobType.GENERATE_OUTFIT_IMAGE, "gen:a", asset, "0"));
		var second = jobs.enqueue(request(JobType.GENERATE_OUTFIT_IMAGE, "gen:b", asset, "0"));
		assertThat(second.id()).isEqualTo(first.id());
	}

	@Test
	void twoWorkersNeverRunTheSameJob() throws Exception {
		for (int i = 0; i < 30; i++) {
			jobs.enqueue(JobRequest.free(JobType.RENDER_CAROUSEL, "render:" + i, JobInput.EMPTY));
		}
		handler.behave(ctx -> {
			sleep(5);
			return JobOutcome.succeeded();
		});
		ExecutorService pool = Executors.newFixedThreadPool(2);
		CountDownLatch go = new CountDownLatch(1);
		List<Future<Integer>> results = new ArrayList<>();
		for (int w = 0; w < 2; w++) {
			results.add(pool.submit(() -> {
				go.await();
				int n = 0;
				while (worker.runOnce()) {
					n++;
				}
				return n;
			}));
		}
		go.countDown();
		int total = results.get(0).get() + results.get(1).get();
		pool.shutdown();

		assertThat(total).isEqualTo(30);
		assertThat(handler.runsPerJob.values()).allMatch(runs -> runs.get() == 1);
		assertThat(handler.runsPerJob).hasSize(30);
		assertThat(count("SELECT count(*) FROM generation_jobs WHERE status = 'SUCCEEDED'")).isEqualTo(30);
	}

	@Test
	void expiredLeaseIsRecoveredAndCountedAsAnAttempt() {
		var job = jobs.enqueue(JobRequest.free(JobType.RENDER_REEL, "reel:1", JobInput.EMPTY));
		// simulate a worker that claimed the job and then died
		var claimed = worker.claimNext().orElseThrow();
		assertThat(claimed.jobId()).isEqualTo(job.id());

		clock.advance(Duration.ofMinutes(4));
		assertThat(reaper.reap()).isZero();
		clock.advance(Duration.ofMinutes(2));
		assertThat(reaper.reap()).isEqualTo(1);

		var after = jobs.find(job.id()).orElseThrow();
		assertThat(after.status()).isEqualTo(JobStatus.QUEUED);
		assertThat(after.attemptCount()).isEqualTo(1);
		assertThat(after.lastErrorCode()).isEqualTo("LEASE_EXPIRED");

		handler.behave(ctx -> JobOutcome.succeeded());
		assertThat(worker.runOnce()).isTrue();
		assertThat(jobs.find(job.id()).orElseThrow().status()).isEqualTo(JobStatus.SUCCEEDED);
	}

	@Test
	void transientFailuresStopAtMaxAttempts() {
		var job = jobs.enqueue(JobRequest.free(JobType.RENDER_REEL, "reel:fail", JobInput.EMPTY));
		handler.behave(ctx -> JobOutcome.failed(FailureKind.TRANSIENT, "FFMPEG_CRASH", "exit 1"));
		for (int i = 0; i < 5; i++) {
			worker.runOnce();
			clock.advance(Duration.ofMinutes(15));
		}
		var after = jobs.find(job.id()).orElseThrow();
		assertThat(after.status()).isEqualTo(JobStatus.FAILED);
		assertThat(after.attemptCount()).isEqualTo(JobType.RENDER_REEL.defaultMaxAttempts());
		assertThat(handler.runsPerJob.get(job.id()).get()).isEqualTo(2);
		// the handler hears about the end once, so its target does not stay "in progress"
		assertThat(handler.abandoned).containsExactly(job.id() + " FFMPEG_CRASH");
	}

	@Test
	void aJobWhoseWorkerDiedOnItsLastTryTellsItsHandler() {
		var job = jobs.enqueue(JobRequest.free(JobType.PUBLISH_INSTAGRAM, "post:1", JobInput.EMPTY));
		worker.claimNext().orElseThrow();
		clock.advance(Duration.ofMinutes(6));
		assertThat(reaper.reap()).isEqualTo(1);
		assertThat(jobs.find(job.id()).orElseThrow().status()).isEqualTo(JobStatus.FAILED);
		assertThat(handler.abandoned).containsExactly(job.id() + " LEASE_EXPIRED");
	}

	@Test
	void askingAgainForFailedWorkRunsItAgainAndFinishedWorkStaysFinished() {
		var job = jobs.enqueue(JobRequest.free(JobType.RENDER_REEL, "reel:again", JobInput.EMPTY));
		handler.behave(ctx -> JobOutcome.failed(FailureKind.PERMANENT, "BROKEN", "no", new AttemptRecord("local", "ffmpeg",
				AttemptRecord.Operation.CHAT, null, null, null, null, 0, Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, 1)));
		worker.runOnce();
		assertThat(jobs.find(job.id()).orElseThrow().status()).isEqualTo(JobStatus.FAILED);

		var again = jobs.enqueue(JobRequest.free(JobType.RENDER_REEL, "reel:again", JobInput.EMPTY));
		assertThat(again.id()).isEqualTo(job.id());
		assertThat(again.status()).isEqualTo(JobStatus.QUEUED);
		handler.behave(ctx -> JobOutcome.succeeded(new AttemptRecord("local", "ffmpeg", AttemptRecord.Operation.CHAT, null, null,
				null, null, 0, Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, 1)));
		assertThat(worker.runOnce()).isTrue();
		var done = jobs.find(job.id()).orElseThrow();
		assertThat(done.status()).isEqualTo(JobStatus.SUCCEEDED);
		// the second run has its own number, so both are in the ledger
		assertThat(done.attemptCount()).isEqualTo(2);
		assertThat(count("SELECT count(*) FROM generation_attempts WHERE job_id = '" + job.id() + "'")).isEqualTo(2);

		assertThat(jobs.enqueue(JobRequest.free(JobType.RENDER_REEL, "reel:again", JobInput.EMPTY)).status())
			.isEqualTo(JobStatus.SUCCEEDED);
		assertThat(worker.runOnce()).isFalse();
	}

	@Test
	void costsGoToTheLedgerAndTheBudgetBlocksTheNextPaidJob() {
		UUID lookbook = UUID.randomUUID();
		handler.behave(ctx -> JobOutcome.succeeded(new AttemptRecord("anthropic", "claude-sonnet-5-5",
				AttemptRecord.Operation.CHAT, null, "req-1", 1000, 200, 0, Money.usd("0.60"),
				AttemptRecord.CostSource.PROVIDER_REPORTED, 1200)));
		var paid = jobs.enqueue(new JobRequest(JobType.SUGGEST_OUTFITS, "suggest:1", lookbook, "lookbook", lookbook, JobInput.EMPTY,
				0, true, Money.usd("0.50")));
		worker.runOnce();
		assertThat(jobs.find(paid.id()).orElseThrow().actualCost()).isEqualTo(Money.usd("0.60"));
		assertThat(count("SELECT count(*) FROM generation_attempts WHERE job_id = '" + paid.id() + "'")).isEqualTo(1);

		var next = jobs.enqueue(new JobRequest(JobType.ANALYZE_GARMENT, "analyze:1", lookbook, "garment",
				UUID.randomUUID(), JobInput.EMPTY, 0, true, Money.usd("0.50")));
		assertThat(worker.runOnce()).isFalse();
		var blocked = jobs.find(next.id()).orElseThrow();
		assertThat(blocked.status()).isEqualTo(JobStatus.BLOCKED_BUDGET);
		assertThat(blocked.lastErrorCode()).isEqualTo("DAILY_LIMIT");
		assertThat(blocked.attemptCount()).isZero();
	}

	@Test
	void subscriptionQuotaBlocksWithoutRetrying() {
		handler.behave(ctx -> JobOutcome.failed(FailureKind.QUOTA_EXHAUSTED, "USAGE_LIMIT", "try again at 3:41 PM",
				new AttemptRecord("openai", "gpt-image-2", AttemptRecord.Operation.EDIT, null, null, 66000, 500, 0,
						Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, 59000)));
		var job = jobs.enqueue(request(JobType.GENERATE_OUTFIT_IMAGE, "gen:q", UUID.randomUUID(), "0"));
		worker.runOnce();
		assertThat(worker.runOnce()).isFalse();
		var after = jobs.find(job.id()).orElseThrow();
		assertThat(after.status()).isEqualTo(JobStatus.BLOCKED_QUOTA);
		assertThat(count("SELECT count(*) FROM generation_attempts WHERE status = 'QUOTA_EXHAUSTED'")).isEqualTo(1);

		// the refused try keeps its number (and its ledger row); one more try is allowed instead
		assertThat(after.attemptCount()).isEqualTo(1);
		assertThat(after.maxAttempts()).isEqualTo(JobType.GENERATE_OUTFIT_IMAGE.defaultMaxAttempts() + 1);
		assertThat(reaper.resumeAfterQuotaWait()).isZero();
		clock.advance(com.aifashion.jobs.domain.GenerationJob.QUOTA_RECHECK);
		assertThat(reaper.resumeAfterQuotaWait()).isEqualTo(1);
		handler.behave(ctx -> JobOutcome.succeeded());
		assertThat(worker.runOnce()).isTrue();
		assertThat(jobs.find(job.id()).orElseThrow().status()).isEqualTo(JobStatus.SUCCEEDED);
	}

	@Test
	void aRunningHandlerKeepsItsLeaseSoALongJobIsNotHandedOut() {
		var job = jobs.enqueue(JobRequest.free(JobType.RENDER_REEL, "reel:long", JobInput.EMPTY));
		var claimed = worker.claimNext().orElseThrow();
		var renewals = new AtomicInteger();

		clock.advance(Duration.ofMinutes(4));
		assertThat(worker.renewLease(claimed, renewals)).isTrue();
		clock.advance(Duration.ofMinutes(4));
		assertThat(reaper.reap()).as("eight minutes in, past the first five-minute lease").isZero();
		assertThat(jobs.find(job.id()).orElseThrow().status()).isEqualTo(JobStatus.RUNNING);

		// a worker that stops renewing (it died) loses the job as before
		clock.advance(Duration.ofMinutes(2));
		assertThat(reaper.reap()).isEqualTo(1);
		assertThat(worker.renewLease(claimed, renewals)).as("the attempt is over; nothing to renew").isFalse();

		// and a handler that never returns is not kept forever
		renewals.set(JobWorker.MAX_RENEWALS * 3);
		assertThat(worker.renewLease(worker.claimNext().orElseThrow(), renewals)).isFalse();
	}

	@Test
	void aJobThisProcessIsRunningIsNotTakenAwayWhenItsLeaseRanOutWhileTheMacSlept() {
		var job = jobs.enqueue(JobRequest.free(JobType.RENDER_REEL, "reel:sleep", JobInput.EMPTY));
		var reaped = new AtomicInteger(-1);
		handler.behave(ctx -> {
			// the wall clock jumped past the lease; the renewal timer has not fired yet
			clock.advance(Duration.ofMinutes(30));
			reaped.set(reaper.reap());
			return JobOutcome.succeeded();
		});
		worker.runOnce();
		assertThat(reaped).hasValue(0);
		assertThat(jobs.find(job.id()).orElseThrow().status()).isEqualTo(JobStatus.SUCCEEDED);
		assertThat(handler.runsPerJob.get(job.id()).get()).isEqualTo(1);
	}

	@Test
	void aJobCutByARestartRunsAgainAtOnceWithoutLosingATry() {
		var job = jobs.enqueue(request(JobType.GENERATE_OUTFIT_IMAGE, "gen:restart", UUID.randomUUID(), "0"));
		int tries = JobType.GENERATE_OUTFIT_IMAGE.defaultMaxAttempts();
		worker.claimNext().orElseThrow();

		assertThat(reaper.takeBackAfterRestart()).as("the process that runs it does not take it back").isZero();
		assertThat(restarted.takeBackAfterRestart()).isEqualTo(1);
		var after = jobs.find(job.id()).orElseThrow();
		assertThat(after.status()).isEqualTo(JobStatus.QUEUED);
		assertThat(after.attemptCount()).isEqualTo(1);
		assertThat(after.maxAttempts()).isEqualTo(tries + 1);

		// cut again on the very next try: that one counts, so a job that brings the app down ends
		worker.claimNext().orElseThrow();
		assertThat(restarted.takeBackAfterRestart()).isEqualTo(1);
		assertThat(jobs.find(job.id()).orElseThrow().maxAttempts()).isEqualTo(tries + 1);
	}

	@Test
	void quotaBlockedJobsComeBackOneAtATimeAndWaitTogetherWhenRefusedAgain() {
		handler.behave(ctx -> JobOutcome.failed(FailureKind.QUOTA_EXHAUSTED, "USAGE_LIMIT", "usage limit"));
		var first = jobs.enqueue(request(JobType.GENERATE_OUTFIT_IMAGE, "gen:q1", UUID.randomUUID(), "0"));
		worker.runOnce();
		clock.advance(Duration.ofMinutes(20));
		var second = jobs.enqueue(request(JobType.GENERATE_OUTFIT_IMAGE, "gen:q2", UUID.randomUUID(), "0"));
		worker.runOnce();

		// the second refusal moved the first job's wait as well
		clock.advance(Duration.ofMinutes(15));
		assertThat(reaper.resumeAfterQuotaWait()).isZero();
		clock.advance(Duration.ofMinutes(15));
		assertThat(reaper.resumeAfterQuotaWait()).isEqualTo(1);
		assertThat(reaper.resumeAfterQuotaWait()).as("one asks the plan; the other waits for its answer").isZero();
		assertThat(jobs.find(first.id()).orElseThrow().status()).isEqualTo(JobStatus.QUEUED);
		assertThat(jobs.find(second.id()).orElseThrow().status()).isEqualTo(JobStatus.BLOCKED_QUOTA);

		// refused again: both wait another round, and Codex was started once, not twice
		worker.runOnce();
		assertThat(worker.runOnce()).isFalse();
		assertThat(reaper.resumeAfterQuotaWait()).isZero();

		clock.advance(GenerationJob.QUOTA_RECHECK);
		handler.behave(ctx -> JobOutcome.succeeded());
		assertThat(reaper.resumeAfterQuotaWait()).isEqualTo(1);
		worker.runOnce();
		assertThat(reaper.resumeAfterQuotaWait()).isEqualTo(1);
		worker.runOnce();
		assertThat(count("SELECT count(*) FROM generation_jobs WHERE status = 'SUCCEEDED'")).isEqualTo(2);
	}

	@Test
	void resultOfAnAttemptWhoseLeaseExpiredIsNotApplied() {
		var job = jobs.enqueue(JobRequest.free(JobType.RENDER_REEL, "reel:late", JobInput.EMPTY));
		var applied = new java.util.concurrent.atomic.AtomicBoolean();
		handler.behave(ctx -> {
			// the worker's process is gone for the queue (another process reaps); its late result arrives anyway
			clock.advance(Duration.ofMinutes(6));
			restarted.reap();
			return JobOutcome.succeeded(new AttemptRecord("fake", "m", AttemptRecord.Operation.RENDER, null, null, 1, 1, 0,
					Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, 1)).withCommit(() -> applied.set(true));
		});
		worker.runOnce();
		assertThat(applied).as("late result must not be applied").isFalse();
		assertThat(jobs.find(job.id()).orElseThrow().status()).isEqualTo(JobStatus.QUEUED);
		assertThat(count("SELECT count(*) FROM generation_attempts WHERE job_id = '" + job.id() + "'"))
			.as("the call still happened and stays in the ledger").isEqualTo(1);
	}

	@Test
	void failingCommitLeavesNothingAndRetries() {
		var job = jobs.enqueue(JobRequest.free(JobType.RENDER_REEL, "reel:commit", JobInput.EMPTY));
		handler.behave(ctx -> JobOutcome.succeeded().withCommit(() -> {
			jdbc.sql("UPDATE generation_jobs SET priority = 99 WHERE id = :id").param("id", ctx.jobId()).update();
			throw new IllegalStateException("constraint broke");
		}));
		worker.runOnce();
		var after = jobs.find(job.id()).orElseThrow();
		assertThat(after.status()).isEqualTo(JobStatus.QUEUED);
		assertThat(after.lastErrorCode()).isEqualTo("COMMIT_FAILED");
		assertThat(count("SELECT priority FROM generation_jobs WHERE id = '" + job.id() + "'"))
			.as("the commit's own change was rolled back").isZero();
	}

	@Test
	void everyProviderCallOfAnAttemptIsInTheLedger() {
		var job = jobs.enqueue(JobRequest.free(JobType.SUGGEST_OUTFITS, "suggest:two", JobInput.EMPTY));
		var call = new AttemptRecord("fake", "m", AttemptRecord.Operation.CHAT, null, null, 10, 10, 0, Money.usd("0.01"),
				AttemptRecord.CostSource.PROVIDER_REPORTED, 1);
		handler.behave(ctx -> JobOutcome.succeeded(List.of(call, call)));
		worker.runOnce();
		assertThat(count("SELECT count(*) FROM generation_attempts WHERE job_id = '" + job.id() + "'")).isEqualTo(2);
		assertThat(jobs.find(job.id()).orElseThrow().actualCost()).isEqualTo(Money.usd("0.02"));
	}

	private JobRequest request(JobType type, String key, UUID target, String estimate) {
		return new JobRequest(type, key, null, "asset", target, JobInput.EMPTY, 0, true, Money.usd(estimate));
	}

	private long count(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	static class ScriptedHandler {

		final Map<UUID, AtomicInteger> runsPerJob = new ConcurrentHashMap<>();
		final AtomicReference<Function<JobContext, JobOutcome>> behaviour = new AtomicReference<>();
		final java.util.List<String> abandoned = new java.util.concurrent.CopyOnWriteArrayList<>();

		void reset() {
			runsPerJob.clear();
			abandoned.clear();
			behaviour.set(ctx -> JobOutcome.succeeded());
		}

		void behave(Function<JobContext, JobOutcome> f) {
			behaviour.set(f);
		}

		JobOutcome run(JobContext ctx) {
			runsPerJob.computeIfAbsent(ctx.jobId(), id -> new AtomicInteger()).incrementAndGet();
			return behaviour.get().apply(ctx);
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Fakes {

		@Bean
		@Primary
		MutableClock testClock() {
			return new MutableClock(Instant.parse("2026-11-04T01:00:00Z"));
		}

		@Bean
		ScriptedHandler scriptedHandler() {
			return new ScriptedHandler();
		}

		static JobHandler handler(JobType type, ScriptedHandler s) {
			return new JobHandler() {
				@Override
				public JobType type() {
					return type;
				}

				@Override
				public JobOutcome handle(JobContext context) {
					return s.run(context);
				}

				@Override
				public void abandoned(JobContext context, String code) {
					s.abandoned.add(context.jobId() + " " + code);
				}
			};
		}

	}

}
