package com.aifashion.styling.adapter.out.weather;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.aifashion.styling.application.port.PlaceSearch;
import com.aifashion.styling.application.port.WeatherPlaces.Place;
import com.aifashion.styling.application.port.WeatherPlaces.Source;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * City search through Open-Meteo's geocoding (same terms as the forecast: free, no key, CC BY 4.0). The phone asks the
 * server rather than the service so the app talks to one host. Nothing the user typed goes into the log.
 */
@Component
class OpenMeteoPlaceSearch implements PlaceSearch {

	private static final Logger log = LoggerFactory.getLogger(OpenMeteoPlaceSearch.class);

	private static final Duration TIMEOUT = Duration.ofSeconds(10);

	private final boolean enabled;
	private final String baseUrl;
	private final JsonMapper json;
	private final HttpClient http;

	@Autowired
	OpenMeteoPlaceSearch(@Value("${app.closet.weather.enabled:true}") boolean enabled,
			@Value("${app.closet.weather.geocoding-url:https://geocoding-api.open-meteo.com}") String baseUrl, JsonMapper json) {
		this(enabled, baseUrl, json, HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
	}

	OpenMeteoPlaceSearch(boolean enabled, String baseUrl, JsonMapper json, HttpClient http) {
		this.enabled = enabled;
		this.baseUrl = baseUrl.replaceAll("/+$", "");
		this.json = json;
		this.http = http;
	}

	@Override
	public List<Place> search(String query) {
		if (!enabled || query == null || query.isBlank()) {
			return List.of();
		}
		URI uri = URI.create(baseUrl + "/v1/search?name=" + URLEncoder.encode(query.strip(), StandardCharsets.UTF_8)
				+ "&count=" + MAX_RESULTS + "&language=ko&format=json");
		try {
			HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri).timeout(TIMEOUT).GET().build(),
					HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			if (response.statusCode() != 200) {
				log.warn("Place search unavailable: HTTP {}", response.statusCode());
				return List.of();
			}
			return read(json.readTree(response.body()));
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return List.of();
		}
		catch (Exception e) {
			// the class only: a message could carry the address with the search words
			log.warn("Place search unavailable: {}", e.getClass().getSimpleName());
			return List.of();
		}
	}

	/** No match comes back as an answer without {@code results}. A result missing a name or a coordinate is skipped. */
	private static List<Place> read(JsonNode root) {
		List<Place> out = new ArrayList<>();
		for (JsonNode r : root.path("results")) {
			JsonNode lat = r.path("latitude");
			JsonNode lon = r.path("longitude");
			String name = text(r, "name");
			if (name == null || !lat.isNumber() || !lon.isNumber()) {
				continue;
			}
			try {
				out.add(new Place(label(name, text(r, "admin1"), text(r, "country")), lat.asDouble(), lon.asDouble(),
						Source.CITY));
			}
			catch (IllegalArgumentException e) {
				continue;
			}
			if (out.size() == MAX_RESULTS) {
				break;
			}
		}
		return out;
	}

	/** "서울특별시 · 대한민국": the region only when it differs from the name, cut to what a place name may hold. */
	static String label(String name, String region, String country) {
		Set<String> parts = new LinkedHashSet<>();
		parts.add(name);
		if (region != null) {
			parts.add(region);
		}
		if (country != null) {
			parts.add(country);
		}
		String label = String.join(" · ", parts);
		return label.length() <= Place.MAX_NAME ? label : label.substring(0, Place.MAX_NAME).strip();
	}

	private static String text(JsonNode node, String field) {
		JsonNode n = node.path(field);
		return n.isString() && !n.asString().isBlank() ? n.asString().strip() : null;
	}

}
