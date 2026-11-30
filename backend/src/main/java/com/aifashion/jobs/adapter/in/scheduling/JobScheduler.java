package com.aifashion.jobs.adapter.in.scheduling;

import com.aifashion.jobs.application.JobWorker;
import com.aifashion.jobs.application.JobsProperties;
import com.aifashion.jobs.application.LeaseReaper;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Inbound adapter: the clock drives the worker and the reaper. Tests switch it off and drive them by hand; the switch
 * is checked here too because a library may enable scheduling on its own.
 */
@Component
class JobScheduler {

	private final JobWorker worker;
	private final LeaseReaper reaper;
	private final JobsProperties properties;

	JobScheduler(JobWorker worker, LeaseReaper reaper, JobsProperties properties) {
		this.worker = worker;
		this.reaper = reaper;
		this.properties = properties;
	}

	@org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
	void started() {
		if (properties.scheduling()) {
			reaper.takeBackAfterRestart();
		}
	}

	@Scheduled(fixedDelayString = "${app.jobs.poll-interval}")
	void poll() {
		if (properties.scheduling()) {
			worker.poll();
		}
	}

	@Scheduled(fixedDelayString = "${app.jobs.reaper-interval}")
	void housekeeping() {
		if (properties.scheduling()) {
			reaper.reap();
			reaper.resumeAfterQuotaWait();
		}
	}

}
