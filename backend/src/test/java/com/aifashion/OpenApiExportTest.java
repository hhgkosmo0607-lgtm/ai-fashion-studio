package com.aifashion;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Writes the OpenAPI document the web app generates its types from ({@code npm run api} in web/).
 * A changed file in git is the signal that the frontend types need regenerating.
 */
@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-test" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiExportTest {

	@Autowired
	MockMvc mvc;

	@Test
	void exportOpenApi() throws Exception {
		String json = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		assertThat(json).contains("\"/api/v1/jobs/{id}\"");
		Path target = Path.of("../web/openapi.json");
		Files.writeString(target, json.replaceAll("\"servers\":\\[[^\\]]*\\],", ""));
	}

}
