package com.aifashion.publishing.adapter.out.instagram;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.aifashion.publishing.application.port.InstagramGateway.ContainerStatus;
import com.aifashion.publishing.application.port.PublishException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** Against a local stand-in for graph.instagram.com: never the real service. */
class InstagramClientTest {

	private static final String TOKEN = "IGTOKEN-SECRET";

	private final JsonMapper json = new JsonMapper();
	private final List<String> calls = new ArrayList<>();
	private final List<String> bodies = new ArrayList<>();
	private final List<String> authorization = new ArrayList<>();
	private HttpServer server;
	private int status = 200;
	private String response = "{\"id\":\"C1\"}";
	private InstagramClient client;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			calls.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
			bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			authorization.add(exchange.getRequestHeaders().getFirst("Authorization"));
			byte[] out = response.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status, out.length);
			exchange.getResponseBody().write(out);
			exchange.close();
		});
		server.start();
		client = new InstagramClient("http://127.0.0.1:" + server.getAddress().getPort() + "/v27.0/", "IGUSER", () -> TOKEN, json,
				HttpClient.newHttpClient());
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	@Test
	void aCarouselIsItemsThenAParentMarkedAsAiMade() {
		assertThat(client.carouselItem(URI.create("https://files.example/01.jpg"))).isEqualTo("C1");
		client.carousel(List.of("A", "B"), "캡션 #코디");
		assertThat(calls).containsExactly("POST /v27.0/IGUSER/media", "POST /v27.0/IGUSER/media");
		JsonNode item = json.readTree(bodies.get(0));
		assertThat(item.path("image_url").asText()).isEqualTo("https://files.example/01.jpg");
		assertThat(item.path("is_carousel_item").asBoolean()).isTrue();
		// the documentation says the flag on a child is an error
		assertThat(item.has("is_ai_generated")).isFalse();
		JsonNode parent = json.readTree(bodies.get(1));
		assertThat(parent.path("media_type").asText()).isEqualTo("CAROUSEL");
		assertThat(parent.path("children").asText()).isEqualTo("A,B");
		assertThat(parent.path("caption").asText()).isEqualTo("캡션 #코디");
		assertThat(parent.path("is_ai_generated").asBoolean()).isTrue();
		assertThat(authorization).containsOnly("Bearer " + TOKEN);
		assertThat(calls).noneMatch(call -> call.contains(TOKEN));
	}

	@Test
	void aReelIsAVideoContainer() {
		client.reel(URI.create("https://files.example/reel.mp4"), null);
		JsonNode body = json.readTree(bodies.getFirst());
		assertThat(body.path("media_type").asText()).isEqualTo("REELS");
		assertThat(body.path("video_url").asText()).isEqualTo("https://files.example/reel.mp4");
		assertThat(body.path("is_ai_generated").asBoolean()).isTrue();
		assertThat(body.has("caption")).isFalse();
	}

	@Test
	void statusPublishAndPermalink() {
		response = "{\"status_code\":\"IN_PROGRESS\"}";
		assertThat(client.status("C1")).isEqualTo(ContainerStatus.IN_PROGRESS);
		response = "{\"id\":\"M9\"}";
		assertThat(client.publish("C1")).isEqualTo("M9");
		assertThat(json.readTree(bodies.get(1)).path("creation_id").asText()).isEqualTo("C1");
		response = "{\"permalink\":\"https://www.instagram.com/p/abc/\"}";
		assertThat(client.permalink("M9")).contains("https://www.instagram.com/p/abc/");
		assertThat(calls).containsExactly("GET /v27.0/C1?fields=status_code", "POST /v27.0/IGUSER/media_publish",
				"GET /v27.0/M9?fields=permalink");
	}

	@Test
	void refreshingAsksTheUnversionedHostAndReadsTheNewTokenAndItsLife() {
		response = "{\"access_token\":\"NEW-TOKEN\",\"token_type\":\"bearer\",\"expires_in\":5183944}";
		var fresh = client.refreshToken();
		assertThat(fresh.accessToken()).isEqualTo("NEW-TOKEN");
		assertThat(fresh.expiresIn()).isEqualTo(java.time.Duration.ofSeconds(5183944));
		assertThat(calls).containsExactly("GET /refresh_access_token?grant_type=ig_refresh_token&access_token=" + TOKEN);

		status = 400;
		response = "{\"error\":{\"message\":\"Cannot refresh " + TOKEN + "\",\"code\":190}}";
		PublishException e = catchThrowableOfType(PublishException.class, () -> client.refreshToken());
		assertThat(e.getMessage()).doesNotContain(TOKEN).startsWith("refresh_access_token");
	}

	@Test
	void anErrorKeepsItsCodeAndNeverShowsTheToken() {
		status = 400;
		response = "{\"error\":{\"message\":\"Invalid token " + TOKEN + "\",\"code\":190}}";
		PublishException e = catchThrowableOfType(PublishException.class, () -> client.publish("C1"));
		assertThat(e.code()).isEqualTo("INSTAGRAM_190");
		assertThat(e.getMessage()).doesNotContain(TOKEN).contains("[redacted]");
		assertThat(e.retryable()).isFalse();
		// the post itself went up; a missing address is not a failure
		assertThat(client.permalink("M9")).isEmpty();
	}

}
