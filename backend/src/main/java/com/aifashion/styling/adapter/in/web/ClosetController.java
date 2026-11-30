package com.aifashion.styling.adapter.in.web;

import java.util.List;
import java.util.UUID;

import com.aifashion.platform.DomainException;
import com.aifashion.styling.api.ClosetSetView;
import com.aifashion.styling.application.ClosetPrefs;
import com.aifashion.styling.application.ClosetService;
import com.aifashion.styling.application.ClosetWeather;
import com.aifashion.styling.application.port.StylePrefs;
import com.aifashion.styling.application.port.WeatherPlaces;
import com.aifashion.styling.domain.ClosetLook;
import com.aifashion.styling.domain.ClosetSet;
import com.aifashion.wardrobe.api.GarmentView;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Closet looks for the phone app (docs/PLAN-CLOSET.md): sets on request, today's outfit, the day's pick. */
@RestController
@RequestMapping("/api/v1/closet")
class ClosetController {

	private final ClosetService closet;
	private final ClosetWeather weather;
	private final ClosetPrefs prefs;

	ClosetController(ClosetService closet, ClosetWeather weather, ClosetPrefs prefs) {
		this.closet = closet;
		this.weather = weather;
		this.prefs = prefs;
	}

	/**
	 * @param summary today's weather in one line, or null when the forecast could not be had (the app then shows nothing)
	 * @param place the name of the place the weather is for
	 */
	record WeatherView(String summary, String place, String attribution, String attributionUrl) {
	}

	/** Open-Meteo's CC BY 4.0 asks for the credit next to the data, so it travels with the line. */
	@GetMapping("/weather")
	WeatherView weather() {
		return new WeatherView(weather.todaySummary().orElse(null), weather.place().name(), "Weather data by Open-Meteo.com",
				"https://open-meteo.com/");
	}

	/** @param source CITY or DEVICE when saved, DEFAULT for the configured place (Seoul) */
	record PlaceView(String name, double latitude, double longitude, String source) {

		static PlaceView of(WeatherPlaces.Place p) {
			return new PlaceView(p.name(), p.latitude(), p.longitude(), p.source().name());
		}

	}

	/** Coordinates the server is sent are rounded to one decimal before anything else, whatever the phone did. */
	record PlaceRequest(String name, Double latitude, Double longitude, String source) {
	}

	@GetMapping("/place")
	PlaceView place() {
		return PlaceView.of(weather.place());
	}

	@PutMapping("/place")
	PlaceView savePlace(@RequestBody PlaceRequest request) {
		return PlaceView.of(weather.savePlace(request.name(), request.latitude(), request.longitude(), request.source()));
	}

	/** @param coldSensitivity COLD (추위를 잘 탐, −3 °C), NORMAL or HEAT (더위를 잘 탐, +3 °C) */
	record PrefsView(String coldSensitivity, boolean thermalUnderwear) {

		static PrefsView of(StylePrefs.Prefs p) {
			return new PrefsView(p.coldSensitivity().name(), p.thermalUnderwear());
		}

	}

	/** Both fields are required: the app always sends the whole card. */
	record PrefsRequest(String coldSensitivity, Boolean thermalUnderwear) {
	}

	@GetMapping("/prefs")
	PrefsView prefs() {
		return PrefsView.of(prefs.prefs());
	}

	@PutMapping("/prefs")
	PrefsView savePrefs(@RequestBody PrefsRequest request) {
		return PrefsView.of(prefs.save(request.coldSensitivity(), request.thermalUnderwear()));
	}

	/** Up to five cities, "서울특별시 · 대한민국"; empty when none matched or the search could not be reached. */
	@GetMapping("/places")
	List<PlaceView> searchPlaces(@RequestParam String q) {
		return weather.searchPlaces(q).stream().map(PlaceView::of).toList();
	}

	/** @param anchorGarmentId build every look around this garment, or null for the whole closet */
	record SetRequest(UUID anchorGarmentId, String userNotes) {
	}

	record RatingRequest(String rating) {
	}

	@PostMapping("/sets")
	ClosetSetView request(@RequestBody(required = false) SetRequest request) {
		return closet.request(request == null ? null : request.anchorGarmentId(), request == null ? null : request.userNotes());
	}

	@GetMapping("/sets")
	List<ClosetSetView> recent(@RequestParam(defaultValue = "10") int limit) {
		return closet.recent(limit);
	}

	@GetMapping("/sets/{id}")
	ClosetSetView find(@PathVariable UUID id) {
		return closet.find(id);
	}

	/** Today's outfit from owned clothes; 204 when it is not made yet (the clock makes it in the morning). */
	@GetMapping("/today")
	ResponseEntity<ClosetSetView> today() {
		return closet.daily(ClosetSet.Kind.TODAY, closet.today()).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
	}

	/**
	 * Makes today's outfit now if the morning clock has not (the app opened before it, or the server was down), or
	 * once more when today's failed.
	 */
	@PostMapping("/today")
	ResponseEntity<ClosetSetView> makeToday() {
		return closet.ensureDaily(ClosetSet.Kind.TODAY, closet.today(), true).map(ResponseEntity::ok)
			.orElseThrow(() -> new DomainException("WARDROBE_INSUFFICIENT", "register more owned tops and bottoms first"));
	}

	/** The day's "worth buying"; 204 before midday. */
	@GetMapping("/pick")
	ResponseEntity<ClosetSetView> pick() {
		return closet.daily(ClosetSet.Kind.PICK, closet.today()).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
	}

	@PostMapping("/sets/{id}/looks/{position}/rating")
	ClosetSetView rate(@PathVariable UUID id, @PathVariable int position, @RequestBody RatingRequest request) {
		ClosetLook.Rating rating;
		try {
			rating = ClosetLook.Rating.valueOf(request.rating());
		}
		catch (IllegalArgumentException | NullPointerException e) {
			throw new DomainException("CLOSET_RATING", "rating is LIKE or DISLIKE");
		}
		return closet.rate(id, position, rating);
	}

	/** "사고 싶은 옷에 넣기" for a described item of the set's "살 만한 것" (index from 0). */
	@PostMapping("/sets/{id}/picks/{index}/wishlist")
	GarmentView keepPick(@PathVariable UUID id, @PathVariable int index) {
		return closet.keepPick(id, index);
	}

	@PostMapping("/sets/{id}/looks/{position}/worn")
	ClosetSetView worn(@PathVariable UUID id, @PathVariable int position) {
		return closet.worn(id, position);
	}

}
