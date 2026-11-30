package com.aifashion.styling.adapter.out.persistence;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.styling.application.port.StylePrefs;
import com.aifashion.styling.application.port.StylePrefs.ColdSensitivity;
import com.aifashion.styling.application.port.StylePrefs.Prefs;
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

/** Work unit SR-11: one row of settings, NORMAL without thermal underwear until it is saved. */
@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-test" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class StylePrefsIntegrationTest {

	@Autowired
	StylePrefs prefs;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	MockMvc mvc;

	@BeforeEach
	void nothingSaved() {
		jdbc.sql("DELETE FROM style_prefs").update();
	}

	@Test
	void savedPrefsRoundTripAndReplaceTheLastOnes() {
		assertThat(prefs.current()).isEmpty();
		assertThat(prefs.currentOrDefault()).isEqualTo(new Prefs(ColdSensitivity.NORMAL, false));

		prefs.save(new Prefs(ColdSensitivity.COLD, true));
		prefs.save(new Prefs(ColdSensitivity.HEAT, false));

		assertThat(prefs.current()).contains(new Prefs(ColdSensitivity.HEAT, false));
		assertThat(jdbc.sql("SELECT count(*) FROM style_prefs").query(Integer.class).single()).isEqualTo(1);
	}

	@Test
	void theTableHoldsOnlyKnownValues() {
		assertThatThrownBy(() -> jdbc.sql("""
				INSERT INTO style_prefs (id, cold_sensitivity, thermal_underwear, updated_at)
				VALUES (1, 'FREEZING', false, now())""").update()).isNotNull();
		assertThatThrownBy(() -> jdbc.sql("""
				INSERT INTO style_prefs (id, cold_sensitivity, thermal_underwear, updated_at)
				VALUES (2, 'COLD', false, now())""").update()).isNotNull();
	}

	@Test
	void prefsOverHttp() throws Exception {
		mvc.perform(get("/api/v1/closet/prefs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.coldSensitivity").value("NORMAL"))
			.andExpect(jsonPath("$.thermalUnderwear").value(false));

		mvc.perform(put("/api/v1/closet/prefs").contentType(MediaType.APPLICATION_JSON)
			.content("{\"coldSensitivity\":\"COLD\",\"thermalUnderwear\":true}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.coldSensitivity").value("COLD"))
			.andExpect(jsonPath("$.thermalUnderwear").value(true));
		mvc.perform(get("/api/v1/closet/prefs"))
			.andExpect(jsonPath("$.coldSensitivity").value("COLD"))
			.andExpect(jsonPath("$.thermalUnderwear").value(true));

		for (String bad : new String[] { "{\"coldSensitivity\":\"FREEZING\",\"thermalUnderwear\":false}",
				"{\"coldSensitivity\":\"cold\",\"thermalUnderwear\":false}", "{\"thermalUnderwear\":false}",
				"{\"coldSensitivity\":\"HEAT\"}", "{}" }) {
			mvc.perform(put("/api/v1/closet/prefs").contentType(MediaType.APPLICATION_JSON).content(bad))
				.andExpect(status().isBadRequest());
		}
		assertThat(prefs.current()).contains(new Prefs(ColdSensitivity.COLD, true));
	}

}
