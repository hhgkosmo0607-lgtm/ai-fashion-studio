package com.aifashion.styling.application.port;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.styling.domain.ClosetSet;

public interface ClosetRepository {

	/** @return false when a daily set for that kind and day already exists */
	boolean insert(ClosetSet set);

	void update(ClosetSet set);

	Optional<ClosetSet> findById(UUID id);

	Optional<ClosetSet> daily(ClosetSet.Kind kind, LocalDate day);

	/** Newest first. */
	List<ClosetSet> recent(ClosetSet.Kind kind, int limit);

	/** @param garmentIds what was worn that day; a second tap the same day replaces the first */
	void worn(LocalDate day, UUID setId, int position, List<UUID> garmentIds, java.time.Instant now);

	/** The look of this set worn on {@code day}, if that is what the user wore that day. */
	Optional<Integer> wornPosition(LocalDate day, UUID setId);

	/** Garment ids worn on each day from {@code since} on, newest first. */
	List<List<UUID>> wornSince(LocalDate since);

	/** What was worn on each day from {@code since} on, with the day (the rule engine's wear history), newest first. */
	List<WornDay> wornDays(LocalDate since);

	record WornDay(LocalDate day, List<UUID> garmentIds) {
	}

}
