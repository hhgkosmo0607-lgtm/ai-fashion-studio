package com.aifashion.jobs.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.application.port.JobRepository;
import com.aifashion.jobs.domain.GenerationJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Returns jobs whose worker died (lease ran out) to the queue, or fails them when no attempts are left.
 */
@Service
public class LeaseReaper {

	private static final Logger log = LoggerFactory.getLogger(LeaseReaper.class);

	private final JobRepository jobs;
	private final TransactionTemplate tx;
	private final Clock clock;
	private final JobEndings endings;

	private final JobWorker worker;

	LeaseReaper(JobRepository jobs, TransactionTemplate tx, Clock clock, JobEndings endings, JobWorker worker) {
		this.worker = worker;
		this.jobs = jobs;
		this.endings = endings;
		this.tx = tx;
		this.clock = clock;
	}


	public int reap() {
		int reaped = 0;
		for (UUID id : jobs.findExpiredLeases(clock.instant())) {
			if (worker.holds(id)) {
				continue;
			}
			// one job at a time: a lease renewed in between, or a lost update, must not stop the others
			try {
				GenerationJob expired = tx.execute(status -> jobs.findById(id).filter(job -> job.status() == JobStatus.RUNNING)
					.map(job -> {
						job.expireLease(clock.instant());
						jobs.update(job);
						log.warn("job {} lease expired, now {}", id, job.status());
						return job;
					}).orElse(null));
				if (expired != null) {
					reaped++;
					endings.tell(expired);
				}
			}
			catch (RuntimeException e) {
				log.warn("could not take back job {}", id, e);
			}
		}
		return reaped;
	}

	/**
	 * There is one process, so a running job that this process does not hold was cut when the app last closed or
	 * died. Called once at start: such jobs go back in the queue at once instead of waiting for their lease.
	 */
	public int takeBackAfterRestart() {
		int taken = 0;
		for (UUID id : jobs.findRunningNotHeldBy(worker.workerId())) {
			try {
				GenerationJob cut = tx.execute(status -> jobs.findById(id).filter(job -> job.status() == JobStatus.RUNNING)
					.map(job -> {
						job.cutByRestart(clock.instant());
						jobs.update(job);
						log.info("job {} was running when the app closed, now {}", id, job.status());
						return job;
					}).orElse(null));
				if (cut != null) {
					taken++;
					endings.tell(cut);
				}
			}
			catch (RuntimeException e) {
				log.warn("could not take back job {}", id, e);
			}
		}
		return taken;
	}

	/**
	 * Quota-blocked jobs try again after a while, one at a time and only when nothing else is waiting or running:
	 * the one let in asks the plan, and if it is refused again every blocked job waits anew (JobWorker). Letting all
	 * of them in together would start Codex once per job only to be refused each time.
	 */
	public int resumeAfterQuotaWait() {
		int resumed = 0;
		List<UUID> due = jobs.findQuotaBlockedDue(clock.instant());
		if (due.isEmpty() || jobs.anyQueuedOrRunning()) {
			return 0;
		}
		for (UUID id : due.subList(0, 1)) {
			try {
				GenerationJob job = tx.execute(status -> jobs.findById(id).filter(j -> j.quotaWaitOver(clock.instant())).map(j -> {
					j.resume(clock.instant());
					jobs.update(j);
					return j;
				}).orElse(null));
				if (job != null) {
					resumed++;
					endings.tell(job);
				}
			}
			catch (RuntimeException e) {
				log.warn("could not resume job {}", id, e);
			}
		}
		return resumed;
	}

}
