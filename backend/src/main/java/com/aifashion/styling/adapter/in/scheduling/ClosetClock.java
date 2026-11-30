package com.aifashion.styling.adapter.in.scheduling;

import java.time.Clock;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import com.aifashion.styling.application.ClosetService;
import com.aifashion.styling.domain.ClosetSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The two daily sets (docs/PLAN-CLOSET.md §0.1): the morning outfit from {@code today-at}, the midday pick from
 * {@code pick-at}. Checked every five minutes rather than fired once, so a server that was down at seven still makes
 * the morning outfit when it comes back; the day index keeps it to one set per day.
 */
@Component
class ClosetClock {

	private static final Logger log = LoggerFactory.getLogger(ClosetClock.class);

	private final ClosetService closet;
	private final Clock clock;
	private final ZoneId zone;
	private final LocalTime todayAt;
	private final LocalTime pickAt;
	private final boolean scheduling;

	ClosetClock(ClosetService closet, Clock clock, @Value("${app.closet.zone:Asia/Seoul}") ZoneId zone,
			@Value("${app.closet.today-at:07:00}") LocalTime todayAt, @Value("${app.closet.pick-at:12:00}") LocalTime pickAt,
			@Value("${app.scheduling.enabled:true}") boolean scheduling) {
		this.closet = closet;
		this.clock = clock;
		this.zone = zone;
		this.todayAt = todayAt;
		this.pickAt = pickAt;
		this.scheduling = scheduling;
	}

	@Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT5M")
	void tick() {
		if (scheduling) {
			due(ZonedDateTime.now(clock.withZone(zone)));
		}
	}

	/** Visible for tests: what is due at {@code now}. */
	void due(ZonedDateTime now) {
		LocalTime time = now.toLocalTime();
		// the morning outfit is no use in the evening: after 18:00 a missed one is not made any more
		if (!time.isBefore(todayAt) && time.isBefore(LocalTime.of(18, 0))) {
			make(ClosetSet.Kind.TODAY, now);
		}
		if (!time.isBefore(pickAt)) {
			make(ClosetSet.Kind.PICK, now);
		}
	}

	private void make(ClosetSet.Kind kind, ZonedDateTime now) {
		try {
			closet.ensureDaily(kind, now.toLocalDate());
		}
		catch (RuntimeException e) {
			// tried again in five minutes
			log.warn("could not start the {} set for {}", kind, now.toLocalDate(), e);
		}
	}

}
