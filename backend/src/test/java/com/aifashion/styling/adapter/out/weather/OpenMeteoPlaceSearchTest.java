package com.aifashion.styling.adapter.out.weather;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.aifashion.styling.application.port.WeatherPlaces.Place;
import com.aifashion.styling.application.port.WeatherPlaces.Source;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** Against a local stand-in for geocoding-api.open-meteo.com: never the real service. */
class OpenMeteoPlaceSearchTest {

	/** The shape of a real answer (2026-11-29, "서울"), trimmed. */
	static final String SEOUL = """
			{"results":[
			 {"id":1835848,"name":"서울특별시","latitude":37.566,"longitude":126.9784,"country_code":"KR",
			  "country":"대한민국","admin1":"서울특별시"},
			 {"id":1,"name":"서울","latitude":35.1,"longitude":129.04,"country":"대한민국","admin1":"부산광역시"},
			 {"id":2,"name":"이름만","latitude":10.0,"longitude":20.0},
			 {"id":3,"name":"좌표 없음","country":"대한민국"},
			 {"id":4,"name":"범위 밖","latitude":95.0,"longitude":20.0,"country":"어딘가"}
			],"generationtime_ms":0.5}""";

	private final List<String> calls = new ArrayList<>();
	private HttpServer server;
	private int status = 200;
	private String response = SEOUL;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			calls.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getRawPath() + "?"
					+ exchange.getRequestURI().getRawQuery());
			byte[] out = response.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status, out.length);
			exchange.getResponseBody().write(out);
			exchange.close();
		});
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	private OpenMeteoPlaceSearch search(boolean enabled) {
		return new OpenMeteoPlaceSearch(enabled, "http://127.0.0.1:" + server.getAddress().getPort() + "/", new JsonMapper(),
				HttpClient.newHttpClient());
	}

	@Test
	void citiesAreNamedWithRegionAndCountryAndRounded() {
		assertThat(search(true).search(" 서울 ")).containsExactly(
				new Place("서울특별시 · 대한민국", 37.6, 127.0, Source.CITY),
				new Place("서울 · 부산광역시 · 대한민국", 35.1, 129.0, Source.CITY),
				new Place("이름만", 10.0, 20.0, Source.CITY));
		assertThat(calls).containsExactly("GET /v1/search?name=%EC%84%9C%EC%9A%B8&count=5&language=ko&format=json");
	}

	@Test
	void noMatchOrFailureIsAnEmptyList() {
		response = "{\"generationtime_ms\":0.3}";
		assertThat(search(true).search("없는곳")).isEmpty();
		response = "not json";
		assertThat(search(true).search("서울")).isEmpty();
		status = 500;
		response = "{\"error\":true}";
		assertThat(search(true).search("서울")).isEmpty();
	}

	@Test
	void atMostFiveAndNamesFitTheColumn() {
		StringBuilder many = new StringBuilder("{\"results\":[");
		for (int i = 0; i < 8; i++) {
			many.append(i == 0 ? "" : ",").append("{\"name\":\"").append("가".repeat(i == 0 ? 90 : 3))
				.append("\",\"latitude\":1,\"longitude\":2,\"country\":\"나라\"}");
		}
		response = many.append("]}").toString();
		List<Place> found = search(true).search("가");
		assertThat(found).hasSize(5);
		assertThat(found.getFirst().name()).hasSize(Place.MAX_NAME);
	}

	@Test
	void offMeansNoCall() {
		assertThat(search(false).search("서울")).isEmpty();
		assertThat(calls).isEmpty();
	}

}
