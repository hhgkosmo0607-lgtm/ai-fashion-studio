package com.aifashion.styling.adapter.out.weather;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.aifashion.styling.application.port.WeatherForecast;
import com.aifashion.styling.application.port.WeatherPlaces;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Today's and tomorrow's weather from Open-Meteo (free, no key, non-commercial use; CC BY 4.0, so the app credits it
 * next to the line). The place is read on every ask (saved, or the configured one: work unit CL-10); the answer is kept
 * in memory for that place, so a new place asks again. When {@code app.closet.weather.enabled} is false (tests) it never
 * calls out and answers empty.
 */
@Component
class OpenMeteoWeather implements WeatherForecast {

	private static final Logger log = LoggerFactory.getLogger(OpenMeteoWeather.class);

	private static final Duration TIMEOUT = Duration.ofSeconds(10);

	private static final String DAILY = "temperature_2m_max,temperature_2m_min,apparent_temperature_min,apparent_temperature_max,"
			+ "precipitation_probability_max,precipitation_sum,weather_code";

	/** In {@link DayWeather} order. */
	private static final String[] FIELDS = { "temperature_2m_min", "temperature_2m_max", "apparent_temperature_min",
			"apparent_temperature_max", "precipitation_probability_max", "precipitation_sum", "weather_code" };

	private final boolean enabled;
	private final String baseUrl;
	private final ZoneId zone;
	private final WeatherPlaces places;
	private final JsonMapper json;
	private final HttpClient http;
	private final Map<LocalDate, DayWeather> days = new HashMap<>();
	/** The coordinates {@link #days} are for: part of the cache key, so a changed place is asked again at once. */
	private String daysFor;
	/** Forecasts change through the day; yesterday's "tomorrow" is not used as today's. */
	private static final Duration FRESH_FOR = Duration.ofHours(3);
	private long fetchedAt;

	@Autowired
	OpenMeteoWeather(@Value("${app.closet.weather.enabled:true}") boolean enabled,
			@Value("${app.closet.weather.base-url:https://api.open-meteo.com}") String baseUrl,
			@Value("${app.closet.zone:Asia/Seoul}") ZoneId zone, WeatherPlaces places, JsonMapper json) {
		this(enabled, baseUrl, zone, places, json, HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
	}

	OpenMeteoWeather(boolean enabled, String baseUrl, ZoneId zone, WeatherPlaces places, JsonMapper json, HttpClient http) {
		this.enabled = enabled;
		this.baseUrl = baseUrl.replaceAll("/+$", "");
		this.zone = zone;
		this.places = places;
		this.json = json;
		this.http = http;
	}

	@Override
	public synchronized Optional<DayWeather> forecast(LocalDate day) {
		if (!enabled) {
			return Optional.empty();
		}
		WeatherPlaces.Place place;
		try {
			place = places.currentOrFallback();
		}
		catch (RuntimeException e) {
			// the forecast never throws: a database hiccup reads as no weather, like a network one
			log.warn("Weather place unavailable: {}", e.getClass().getSimpleName());
			return Optional.empty();
		}
		String at = "latitude=" + place.latitude() + "&longitude=" + place.longitude();
		DayWeather known = at.equals(daysFor) ? days.get(day) : null;
		if (known != null && System.nanoTime() - fetchedAt < FRESH_FOR.toNanos()) {
			return Optional.of(known);
		}
		URI uri = URI.create(baseUrl + "/v1/forecast?" + at + "&daily=" + DAILY + "&timezone="
				+ URLEncoder.encode(zone.getId(), StandardCharsets.UTF_8) + "&forecast_days=2");
		try {
			HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri).timeout(TIMEOUT).GET().build(),
					HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			if (response.statusCode() != 200) {
				log.warn("Weather unavailable: HTTP {}", response.statusCode());
				return Optional.empty();
			}
			Map<LocalDate, DayWeather> fresh = read(json.readTree(response.body()));
			// the answer covers today and tomorrow: older days are dropped so the map stays two entries
			days.clear();
			days.putAll(fresh);
			daysFor = at;
			fetchedAt = System.nanoTime();
			return Optional.ofNullable(days.get(day));
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return Optional.empty();
		}
		catch (Exception e) {
			// the class only: a message could carry the address with the coordinates
			log.warn("Weather unavailable: {}", e.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	private static Map<LocalDate, DayWeather> read(JsonNode root) {
		JsonNode d = root.path("daily");
		JsonNode time = d.path("time");
		if (!time.isArray() || time.isEmpty()) {
			throw new IllegalArgumentException("no daily.time");
		}
		Map<LocalDate, DayWeather> out = new HashMap<>();
		for (int i = 0; i < time.size(); i++) {
			// a day with a missing value is left out rather than read as 0°C
			double[] v = new double[FIELDS.length];
			boolean complete = true;
			for (int f = 0; f < FIELDS.length && complete; f++) {
				JsonNode n = d.path(FIELDS[f]).path(i);
				complete = n.isNumber();
				v[f] = n.asDouble();
			}
			if (complete) {
				out.put(LocalDate.parse(time.get(i).asString()),
						new DayWeather(v[0], v[1], v[2], v[3], (int) Math.round(v[4]), v[5], (int) v[6]));
			}
		}
		return out;
	}

}
