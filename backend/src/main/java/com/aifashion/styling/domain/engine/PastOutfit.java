package com.aifashion.styling.domain.engine;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** An outfit worn on a day (H11, P3, P5). */
public record PastOutfit(LocalDate day, Set<UUID> items) {

	public PastOutfit {
		items = Set.copyOf(items);
	}

}
