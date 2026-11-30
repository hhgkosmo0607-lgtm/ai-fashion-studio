package com.aifashion.styling.domain.engine;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * The day the outfit is for.
 *
 * @param seed orders outfits whose scores are within the tie width (with the garment ids), so one day and one user
 *     always get the same list
 * @param weather null skips every weather rule; the weather weight is then shared out among the others
 * @param recent outfits already worn, for H11, P3 and P5
 * @param coldOffsetC the user's cold sensitivity (WX-34), added to weather.designTempC
 * @param mustInclude null, or the garment every outfit of {@link StyleEngine#best} holds (the chosen garment of
 *     "코디 짜기", SR-7)
 */
public record Context(LocalDate day, long seed, Weather weather, Occasion occasion, List<PastOutfit> recent,
		double coldOffsetC, UUID mustInclude) {

	public Context(LocalDate day, long seed, Weather weather, Occasion occasion, List<PastOutfit> recent,
			double coldOffsetC) {
		this(day, seed, weather, occasion, recent, coldOffsetC, null);
	}

	public Context {
		Objects.requireNonNull(day, "day");
		occasion = occasion == null ? Occasion.DAILY : occasion;
		recent = recent == null ? List.of() : List.copyOf(recent);
	}

	/** Design (apparent minimum) temperature with the cold offset, the T of the weather rules. */
	double designTempC() {
		return weather.designTempC() + coldOffsetC;
	}

}
