package com.aifashion.platform.web;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import com.aifashion.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/** The lock is checked over real HTTP: the bypass of 2026-11-27 lived in how the server decodes an address. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "app.scheduling.enabled=false", "app.security.password=lock-test", "app.telegram.enabled=false" })
@Import(TestcontainersConfiguration.class)
class AppLockHttpTest {

	@Value("${local.server.port}") int port;

	private final HttpClient http = HttpClient.newHttpClient();

	@ParameterizedTest
	@ValueSource(strings = { "/api/v1/lookbooks", "/api;x/v1/lookbooks", "/%61pi/v1/lookbooks", "/api/v1;x/lookbooks",
			"/api/%761/lookbooks", "/v3/api-docs", "/actuator/modulith", "/swagger-ui/index.html", "/actuator;x/modulith" })
	void lockedWithoutASession(String path) throws Exception {
		assertThat(status(path)).isEqualTo(401);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/", "/api/v1/auth/status", "/actuator/health", "/lookbooks" })
	void openWithoutASession(String path) throws Exception {
		assertThat(status(path)).isNotEqualTo(401);
	}

	@Test
	void decidesOnTheDecodedPath() {
		assertThat(AppLockConfig.open("/api;jsessionid=1/v1/jobs")).isFalse();
		assertThat(AppLockConfig.open("/API/v1/jobs")).isFalse();
		assertThat(AppLockConfig.open("/api/v1/auth/login")).isTrue();
		assertThat(AppLockConfig.open("/api/v1/auth;x/../jobs")).isFalse();
		assertThat(AppLockConfig.open("/assets/index.js")).isTrue();
	}

	/** The phone app logs in with the same password, gets the token in the body and sends it as a bearer header. */
	@Test
	void thePhoneAppLogsInWithABearerToken() throws Exception {
		var wrong = http.send(HttpRequest.newBuilder(new URI("http://localhost:" + port + "/api/v1/auth/app-login"))
			.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{\"password\":\"nope\"}")).build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(wrong.statusCode()).isEqualTo(401);
		var login = http.send(HttpRequest.newBuilder(new URI("http://localhost:" + port + "/api/v1/auth/app-login"))
			.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{\"password\":\"lock-test\"}")).build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(login.statusCode()).isEqualTo(200);
		String token = login.body().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
		assertThat(token).isNotBlank().doesNotContain("{");
		assertThat(http.send(HttpRequest.newBuilder(new URI("http://localhost:" + port + "/api/v1/garments"))
			.header("Authorization", "Bearer " + token).build(), HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
		assertThat(http.send(HttpRequest.newBuilder(new URI("http://localhost:" + port + "/api/v1/garments"))
			.header("Authorization", "Bearer " + token + "x").build(), HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(401);
	}

	/** No other origin may call the API from a browser unless it is listed (it is not, here). */
	@Test
	void otherOriginsGetNoCorsHeaders() throws Exception {
		var response = http.send(HttpRequest.newBuilder(new URI("http://localhost:" + port + "/api/v1/auth/status"))
			.header("Origin", "http://localhost:8081").build(), HttpResponse.BodyHandlers.discarding());
		assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
	}

	private int status(String path) throws Exception {
		return http.send(HttpRequest.newBuilder(new URI("http://localhost:" + port + path)).build(),
				HttpResponse.BodyHandlers.discarding()).statusCode();
	}

}
