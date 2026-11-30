package com.aifashion.styling.adapter.in.scheduling;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import com.aifashion.styling.application.ClosetService;
import com.aifashion.styling.domain.ClosetSet;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** PLAN §0.1: the morning outfit from 7:00 until evening, the pick from noon; a server down at seven catches up. */
class ClosetClockTest {

	static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
	final ClosetService closet = mock(ClosetService.class);
	final ClosetClock clock = new ClosetClock(closet, Clock.systemUTC(), SEOUL, LocalTime.of(7, 0), LocalTime.of(12, 0), true);
	final LocalDate day = LocalDate.of(2026, 12, 1);

	ZonedDateTime at(int hour, int minute) {
		return ZonedDateTime.of(day, LocalTime.of(hour, minute), SEOUL);
	}

	@Test
	void nothingIsDueBeforeSeven() {
		clock.due(at(6, 55));
		verify(closet, never()).ensureDaily(any(), any());
	}

	@Test
	void theMorningOutfitFromSevenAndThePickFromNoon() {
		clock.due(at(7, 0));
		verify(closet).ensureDaily(ClosetSet.Kind.TODAY, day);
		verify(closet, never()).ensureDaily(eq(ClosetSet.Kind.PICK), any());
		clock.due(at(12, 5));
		verify(closet).ensureDaily(ClosetSet.Kind.PICK, day);
	}

	@Test
	void aMorningMissedUntilEveningIsNotMadeAnyMore() {
		clock.due(at(19, 0));
		verify(closet, never()).ensureDaily(eq(ClosetSet.Kind.TODAY), any());
		verify(closet).ensureDaily(ClosetSet.Kind.PICK, day);
	}

}
