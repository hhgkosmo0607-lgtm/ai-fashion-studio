package com.aifashion.styling.adapter.out.persistence;

import java.math.BigDecimal;
import java.util.Map;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.styling.application.port.WeatherPlaces;
import com.aifashion.styling.application.port.WeatherPlaces.Place;
import com.aifashion.styling.application.port.WeatherPlaces.Source;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Work unit CL-10: one saved place, rounded to one decimal on the way in, Seoul until one is chosen. */
@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-test" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class WeatherPlaceIntegrationTest {

	@Autowired
	WeatherPlaces places;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	MockMvc mvc;

	@BeforeEach
	void nothingSaved() {
		jdbc.sql("DELETE FROM weather_place").update();
	}

	@Test
	void savedPlaceRoundTripsAndReplacesTheLastOne() {
		assertThat(places.current()).isEmpty();
		assertThat(places.currentOrFallback()).isEqualTo(new Place("서울", 37.6, 127.0, Source.DEFAULT));

		places.save(new Place("강남구", 37.49791, 127.02762, Source.DEVICE));
		places.save(new Place("부산광역시 · 대한민국", 35.1796, 129.0756, Source.CITY));

		assertThat(places.current()).contains(new Place("부산광역시 · 대한민국", 35.2, 129.1, Source.CITY));
		Map<String, Object> row = jdbc.sql("SELECT latitude, longitude FROM weather_place").query().singleRow();
		assertThat((BigDecimal) row.get("latitude")).isEqualByComparingTo("35.2");
		assertThat(((BigDecimal) row.get("longitude")).scale()).isEqualTo(1);
		assertThat(jdbc.sql("SELECT count(*) FROM weather_place").query(Integer.class).single()).isEqualTo(1);
	}

	@Test
	void theDefaultIsNeverSaved() {
		assertThatThrownBy(() -> places.save(places.fallback())).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void placeOverHttp() throws Exception {
		mvc.perform(get("/api/v1/closet/place"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("서울"))
			.andExpect(jsonPath("$.source").value("DEFAULT"));

		mvc.perform(put("/api/v1/closet/place").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"현재 위치\",\"latitude\":37.51234,\"longitude\":127.05987,\"source\":\"DEVICE\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.latitude").value(37.5))
			.andExpect(jsonPath("$.longitude").value(127.1));
		mvc.perform(get("/api/v1/closet/place"))
			.andExpect(jsonPath("$.name").value("현재 위치"))
			.andExpect(jsonPath("$.latitude").value(37.5))
			.andExpect(jsonPath("$.source").value("DEVICE"));
		mvc.perform(get("/api/v1/closet/weather")).andExpect(jsonPath("$.place").value("현재 위치"));

		for (String bad : new String[] {
				"{\"name\":\"x\",\"latitude\":91,\"longitude\":0,\"source\":\"CITY\"}",
				"{\"name\":\"x\",\"latitude\":0,\"longitude\":180.5,\"source\":\"CITY\"}",
				"{\"name\":\"\",\"latitude\":0,\"longitude\":0,\"source\":\"CITY\"}",
				"{\"name\":\"x\",\"latitude\":0,\"longitude\":0,\"source\":\"DEFAULT\"}",
				"{\"name\":\"x\",\"latitude\":0,\"longitude\":0}",
				"{\"name\":\"x\",\"longitude\":0,\"source\":\"CITY\"}" }) {
			mvc.perform(put("/api/v1/closet/place").contentType(MediaType.APPLICATION_JSON).content(bad))
				.andExpect(status().isBadRequest());
		}
		assertThat(places.current().orElseThrow().name()).isEqualTo("현재 위치");
	}

	@Test
	void searchChecksTheQuery() throws Exception {
		// the search is off in tests (app.closet.weather.enabled=false): an empty list, no call out
		mvc.perform(get("/api/v1/closet/places").param("q", "서울")).andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get("/api/v1/closet/places").param("q", " ")).andExpect(status().isBadRequest());
		mvc.perform(get("/api/v1/closet/places").param("q", "가".repeat(61))).andExpect(status().isBadRequest());
	}

}
