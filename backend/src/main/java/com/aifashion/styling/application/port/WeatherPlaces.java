package com.aifashion.styling.application.port;

import java.util.Optional;

/** Port to the one place the closet weather is read for (work unit CL-10): saved, or the configured one. */
public interface WeatherPlaces {

	/** The saved place; empty until one is chosen. */
	Optional<Place> current();

	/** Replaces the saved place: there is only ever one, and old ones are not kept. */
	void save(Place place);

	/** The configured place ({@code app.closet.weather.*}, Seoul) used while nothing is saved. */
	Place fallback();

	default Place currentOrFallback() {
		return current().orElseGet(this::fallback);
	}

	/** DEFAULT is the configured place: it is shown, never saved. */
	enum Source {
		CITY, DEVICE, DEFAULT
	}

	/**
	 * Coordinates are always rounded to one decimal (about 10 km) here, so nothing finer is stored or asked for,
	 * whatever the caller sends.
	 */
	record Place(String name, double latitude, double longitude, Source source) {

		public static final int MAX_NAME = 80;

		public Place {
			if (name == null || name.isBlank() || name.strip().length() > MAX_NAME) {
				throw new IllegalArgumentException("place name is 1-" + MAX_NAME + " characters");
			}
			if (!(latitude >= -90 && latitude <= 90) || !(longitude >= -180 && longitude <= 180)) {
				throw new IllegalArgumentException("latitude is -90..90 and longitude -180..180");
			}
			if (source == null) {
				throw new IllegalArgumentException("source is CITY or DEVICE");
			}
			name = name.strip();
			latitude = round(latitude);
			longitude = round(longitude);
		}

		static double round(double degrees) {
			// + 0.0 turns -0.0 into 0.0 so a rounded value near zero compares and prints as 0.0
			return Math.round(degrees * 10) / 10.0 + 0.0;
		}

	}

}
