package com.aifashion.styling.application.port;

import java.util.List;

import com.aifashion.styling.application.port.WeatherPlaces.Place;

/** Port to a city search for the weather place (work unit CL-10); kept apart from {@link WeatherPlaces}, which stores. */
public interface PlaceSearch {

	int MAX_RESULTS = 5;

	/** Up to {@link #MAX_RESULTS} cities as {@link WeatherPlaces.Source#CITY} places; empty when none or unreachable, never throws. */
	List<Place> search(String query);

}
