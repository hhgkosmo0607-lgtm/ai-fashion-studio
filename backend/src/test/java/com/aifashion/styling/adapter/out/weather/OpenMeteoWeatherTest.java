package com.aifashion.styling.adapter.out.weather;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.aifashion.styling.application.port.WeatherForecast.DayWeather;
import com.aifashion.styling.application.port.WeatherPlaces;
import com.aifashion.styling.application.port.WeatherPlaces.Place;
import com.aifashion.styling.application.port.WeatherPlaces.Source;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** Against a local stand-in for api.open-meteo.com: never the real service. */
class OpenMeteoWeatherTest {

	static final LocalDate TODAY = LocalDate.of(2026, 11, 29);

	/** The shape of a real answer (2026-11-29, Seoul), trimmed to the daily part. */
	static final String FORECAST = """
			{"latitude":37.55,"longitude":127.0,"timezone":"Asia/Seoul",
			 "daily_units":{"time":"iso8601","temperature_2m_max":"°C"},
			 "daily":{"time":["2026-11-29","2026-11-30"],
			  "temperature_2m_max":[6.2,8.0],"temperature_2m_min":[-3.4,-1.0],
			  "apparent_temperature_min":[-6.3,-4.1],"apparent_temperature_max":[2.9,5.0],
			  "precipitation_probability_max":[0,70],"precipitation_sum":[0.00,3.40],"weather_code":[3,61]}}""";

	private final List<String> calls = new ArrayList<>();
	private HttpServer server;
	private int status = 200;
	private String response = FORECAST;
	private OpenMeteoWeather weather;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			calls.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
			byte[] out = response.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status, out.length);
			exchange.getResponseBody().write(out);
			exchange.close();
		});
		server.start();
		weather = weather(true);
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	private OpenMeteoWeather weather(boolean enabled) {
		return new OpenMeteoWeather(enabled, "http://127.0.0.1:" + server.getAddress().getPort() + "/", ZoneId.of("Asia/Seoul"),
				places, new JsonMapper(), HttpClient.newHttpClient());
	}

	/** Nothing saved at first: the configured Seoul, rounded like any place. */
	private final FakePlaces places = new FakePlaces();

	static final class FakePlaces implements WeatherPlaces {

		Place saved;

		@Override
		public Optional<Place> current() {
			return Optional.ofNullable(saved);
		}

		@Override
		public void save(Place place) {
			saved = place;
		}

		@Override
		public Place fallback() {
			return new Place("서울", 37.566, 126.978, Source.DEFAULT);
		}

	}

	@Test
	void aNewPlaceIsAskedForAtOnce() {
		assertThat(weather.forecast(TODAY)).isPresent();
		places.save(new Place("부산", 35.1796, 129.0756, Source.DEVICE));
		assertThat(weather.forecast(TODAY)).isPresent();
		assertThat(weather.forecast(TODAY)).isPresent();
		assertThat(calls).hasSize(2);
		assertThat(calls.get(0)).startsWith("GET /v1/forecast?latitude=37.6&longitude=127.0&");
		assertThat(calls.get(1)).startsWith("GET /v1/forecast?latitude=35.2&longitude=129.1&");
		// back to the first place: the cache holds one place only, so it is asked again
		places.save(new Place("서울", 37.6, 127.0, Source.CITY));
		assertThat(weather.forecast(TODAY)).isPresent();
		assertThat(calls).hasSize(3);
	}

	@Test
	void theDayIsReadAndAskedForOnce() {
		DayWeather today = weather.forecast(TODAY).orElseThrow();
		assertThat(today).isEqualTo(new DayWeather(-3.4, 6.2, -6.3, 2.9, 0, 0.0, 3));
		assertThat(today.summary()).isEqualTo("최저 -3°C (체감 -6°C), 최고 6°C, 비 확률 0%, 강수 0mm");
		assertThat(weather.forecast(TODAY)).contains(today);
		// tomorrow came with the same answer
		assertThat(weather.forecast(TODAY.plusDays(1)).orElseThrow().summary())
			.isEqualTo("최저 -1°C (체감 -4°C), 최고 8°C, 비 확률 70%, 강수 3.4mm");
		assertThat(calls).containsExactly("GET /v1/forecast?latitude=37.6&longitude=127.0&daily=temperature_2m_max,"
				+ "temperature_2m_min,apparent_temperature_min,apparent_temperature_max,precipitation_probability_max,"
				+ "precipitation_sum,weather_code&timezone=Asia%2FSeoul&forecast_days=2");
	}

	@Test
	void aServerErrorIsNoWeather() {
		status = 500;
		response = "{\"error\":true,\"reason\":\"boom\"}";
		assertThat(weather.forecast(TODAY)).isEmpty();
		// a failure is not kept: the next ask tries again
		status = 200;
		response = FORECAST;
		assertThat(weather.forecast(TODAY)).isPresent();
		assertThat(calls).hasSize(2);
	}

	@Test
	void anOddAnswerIsNoWeather() {
		response = "not json";
		assertThat(weather.forecast(TODAY)).isEmpty();
		response = "{\"daily\":{\"time\":[]}}";
		assertThat(weather.forecast(TODAY)).isEmpty();
		// a missing value leaves that day out rather than reading it as 0°C
		response = FORECAST.replace("[-3.4,-1.0]", "[null,-1.0]");
		assertThat(weather.forecast(TODAY)).isEmpty();
		assertThat(weather.forecast(TODAY.plusDays(1))).isPresent();
		// a day the answer does not cover
		assertThat(weather.forecast(TODAY.minusDays(5))).isEmpty();
	}

	@Test
	void offMeansNoCall() {
		assertThat(weather(false).forecast(TODAY)).isEmpty();
		assertThat(calls).isEmpty();
	}

}
