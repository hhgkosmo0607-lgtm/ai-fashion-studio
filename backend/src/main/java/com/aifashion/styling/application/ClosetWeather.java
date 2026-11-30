package com.aifashion.styling.application;

import java.util.List;
import java.util.Optional;

import com.aifashion.styling.application.port.PlaceSearch;
import com.aifashion.styling.application.port.WeatherForecast;
import com.aifashion.styling.application.port.WeatherPlaces;
import com.aifashion.styling.application.port.WeatherPlaces.Place;
import com.aifashion.styling.application.port.WeatherPlaces.Source;

import org.springframework.stereotype.Service;

/**
 * The closet's weather place and today's line (work unit CL-10). The web adapter calls this instead of the weather
 * ports, so the rules on what may be saved or searched live here (review of 2026-11-30).
 */
@Service
public class ClosetWeather {

	static final int MAX_QUERY = 60;

	private final ClosetService closet;
	private final WeatherForecast forecast;
	private final WeatherPlaces places;
	private final PlaceSearch search;

	ClosetWeather(ClosetService closet, WeatherForecast forecast, WeatherPlaces places, PlaceSearch search) {
		this.closet = closet;
		this.forecast = forecast;
		this.places = places;
		this.search = search;
	}

	/** Today's weather in one line; empty when the forecast could not be had. */
	public Optional<String> todaySummary() {
		return forecast.forecast(closet.today()).map(WeatherForecast.DayWeather::summary);
	}

	/** The saved place, or the configured one while nothing is saved. */
	public Place place() {
		return places.currentOrFallback();
	}

	/**
	 * Saves the one place the weather is read for. Only a city the user picked or the phone's own location can be
	 * saved; the configured place is never stored.
	 * @param source the name of a {@link Source}, CITY or DEVICE
	 */
	public Place savePlace(String name, Double latitude, Double longitude, String source) {
		Source parsed;
		try {
			parsed = Source.valueOf(source);
		}
		catch (IllegalArgumentException | NullPointerException e) {
			parsed = null;
		}
		if (parsed != Source.CITY && parsed != Source.DEVICE) {
			throw new IllegalArgumentException("source is CITY or DEVICE");
		}
		if (latitude == null || longitude == null) {
			throw new IllegalArgumentException("latitude is -90..90 and longitude -180..180");
		}
		var place = new Place(name, latitude, longitude, parsed);
		places.save(place);
		return place;
	}

	/** Up to five cities; empty when none matched or the search could not be reached. */
	public List<Place> searchPlaces(String query) {
		if (query.isBlank() || query.strip().length() > MAX_QUERY) {
			throw new IllegalArgumentException("q is 1-" + MAX_QUERY + " characters");
		}
		return search.search(query.strip());
	}

}
