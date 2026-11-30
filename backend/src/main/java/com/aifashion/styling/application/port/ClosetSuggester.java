package com.aifashion.styling.application.port;

import java.util.List;
import java.util.UUID;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.styling.domain.ClosetLook;
import com.aifashion.styling.domain.ClosetSet;
import com.aifashion.styling.domain.SelectionViolation;
import com.aifashion.styling.domain.WardrobeSnapshot;

/** Port to the styling model for closet looks. One call returns every look of a set; the policy decides what is kept. */
public interface ClosetSuggester {

	/** @throws SuggesterException on failure, classified for the job worker */
	Result suggest(Request request);

	/**
	 * @param anchorGarmentId the garment every look is built around, or null
	 * @param season "winter", "spring", ... from the date
	 * @param weather the day's forecast as one line ({@link WeatherForecast.DayWeather#summary()}), or null when unknown
	 * @param avoid the outfits of the last days, as lists of garment ids, not to repeat (TODAY)
	 * @param previousViolations non-empty on the one allowed retry
	 */
	record Request(ClosetSet.Kind kind, UUID anchorGarmentId, WardrobeSnapshot wardrobe, String userNotes, String season,
			String weather, List<List<UUID>> avoid, List<SelectionViolation> previousViolations) {
	}

	record Result(List<ClosetLook> looks, AttemptRecord attempt) {
	}

}
