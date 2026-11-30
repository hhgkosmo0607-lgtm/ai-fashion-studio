package com.aifashion.platform.storage;

import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Inbound adapter: the clock empties old job folders, which otherwise only grow (about 600 MB in three weeks). */
@Component
class WorkAreaSweeper {

	private static final Logger log = LoggerFactory.getLogger(WorkAreaSweeper.class);

	private final WorkArea workArea;
	private final Duration retention;
	private final boolean scheduling;
	private final Clock clock;

	WorkAreaSweeper(WorkArea workArea, @Value("${app.work-retention:7d}") Duration retention,
			@Value("${app.scheduling.enabled:true}") boolean scheduling, Clock clock) {
		this.workArea = workArea;
		this.retention = retention;
		this.scheduling = scheduling;
		this.clock = clock;
	}

	@Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT6H")
	void sweep() {
		if (!scheduling) {
			return;
		}
		try {
			int removed = workArea.sweep(clock.instant().minus(retention));
			if (removed > 0) {
				log.info("removed {} job folders older than {}", removed, retention);
			}
		}
		catch (RuntimeException e) {
			log.warn("could not clean the work folders", e);
		}
	}

}
