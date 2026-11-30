package com.aifashion.publishing.adapter.out.instagram;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import com.aifashion.publishing.application.port.InstagramGateway;
import com.aifashion.publishing.application.port.PublishException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Instagram API with Instagram Login (developers.facebook.com/docs/instagram-platform/content-publishing, checked
 * 2026-11-20): POST /{ig-id}/media makes a container from a public address, POST /{ig-id}/media_publish publishes
 * it, GET /{container}?fields=status_code says how far it is. Every post is marked as made with AI; on a carousel
 * the flag goes on the parent only. The token travels in the Authorization header, never in a message.
 * <p>
 * Refreshing the token (…/instagram-platform/reference/refresh_access_token, checked 2026-11-27) is the one call
 * documented with the token in the address: GET /refresh_access_token?grant_type=ig_refresh_token&amp;access_token=…
 * on the host without a version. The address is never logged or put in an exception.
 */
public class InstagramClient implements InstagramGateway {

	private final String baseUrl;
	private final String userId;
	private final Supplier<String> accessToken;
	private final JsonMapper json;
	private final HttpClient http;

	/**
	 * @param baseUrl host and version, e.g. https://graph.instagram.com/v27.0
	 * @param accessToken asked before every request: the token changes when it is refreshed
	 */
	public InstagramClient(String baseUrl, String userId, Supplier<String> accessToken, JsonMapper json, HttpClient http) {
		this.baseUrl = baseUrl.replaceAll("/+$", "");
		this.userId = userId;
		this.accessToken = accessToken;
		this.json = json;
		this.http = http;
	}

	@Override
	public String carouselItem(URI image) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("image_url", image.toString());
		body.put("is_carousel_item", true);
		return id("media", post(userId + "/media", body));
	}

	@Override
	public String carousel(List<String> items, String caption) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("media_type", "CAROUSEL");
		body.put("children", String.join(",", items));
		body.put("is_ai_generated", true);
		if (caption != null) {
			body.put("caption", caption);
		}
		return id("media", post(userId + "/media", body));
	}

	@Override
	public String reel(URI video, String caption) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("media_type", "REELS");
		body.put("video_url", video.toString());
		body.put("is_ai_generated", true);
		if (caption != null) {
			body.put("caption", caption);
		}
		return id("media", post(userId + "/media", body));
	}

	@Override
	public ContainerStatus status(String containerId) {
		String code = get(containerId + "?fields=status_code").path("status_code").asText("");
		try {
			return ContainerStatus.valueOf(code);
		}
		catch (IllegalArgumentException e) {
			throw new PublishException("INSTAGRAM_STATUS", "Instagram reported an unknown container status", true);
		}
	}

	@Override
	public String publish(String containerId) {
		return id("media_publish", post(userId + "/media_publish", Map.of("creation_id", containerId)));
	}

	@Override
	public Optional<String> permalink(String mediaId) {
		try {
			String link = get(mediaId + "?fields=permalink").path("permalink").asText("");
			return link.isBlank() ? Optional.empty() : Optional.of(link);
		}
		catch (PublishException e) {
			// the post is up; not knowing its address is not a failure
			return Optional.empty();
		}
	}

	@Override
	public RefreshedToken refreshToken() {
		String token = accessToken.get();
		String host = baseUrl.replaceAll("/v\\d+(\\.\\d+)?$", "");
		JsonNode root = send("refresh_access_token", HttpRequest.newBuilder(URI.create(host
				+ "/refresh_access_token?grant_type=ig_refresh_token&access_token="
				+ java.net.URLEncoder.encode(token, java.nio.charset.StandardCharsets.UTF_8))).GET(), token);
		String fresh = root.path("access_token").asText("");
		long seconds = root.path("expires_in").asLong(0);
		if (fresh.isBlank() || seconds <= 0) {
			throw new PublishException("INSTAGRAM_RESPONSE", "refresh_access_token: Instagram returned no token", false);
		}
		return new RefreshedToken(fresh, Duration.ofSeconds(seconds));
	}

	private String id(String what, JsonNode response) {
		String id = response.path("id").asText("");
		if (id.isBlank()) {
			throw new PublishException("INSTAGRAM_RESPONSE", what + ": Instagram returned no id", false);
		}
		return id;
	}

	private JsonNode post(String path, Map<String, Object> body) {
		return send(path, HttpRequest.newBuilder(URI.create(baseUrl + "/" + path)).header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))));
	}

	private JsonNode get(String path) {
		return send(path, HttpRequest.newBuilder(URI.create(baseUrl + "/" + path)).GET());
	}

	private JsonNode send(String path, HttpRequest.Builder request) {
		String token = accessToken.get();
		return send(path, request.header("Authorization", "Bearer " + token), token);
	}

	private JsonNode send(String path, HttpRequest.Builder request, String token) {
		String what = path.contains("refresh_access_token") ? "refresh_access_token"
				: path.contains("media_publish") ? "media_publish" : path.contains("/media") ? "media" : "status";
		try {
			HttpResponse<byte[]> response = http.send(request.timeout(Duration.ofSeconds(90)).build(),
					HttpResponse.BodyHandlers.ofByteArray());
			JsonNode root = parse(response.body());
			if (response.statusCode() < 200 || response.statusCode() >= 300 || root.has("error")) {
				JsonNode error = root.path("error");
				String message = error.path("message").asText("HTTP " + response.statusCode()).replace(token, "[redacted]");
				int code = error.path("code").asInt(response.statusCode());
				boolean retryable = error.path("is_transient").asBoolean(false) || response.statusCode() >= 500;
				throw new PublishException("INSTAGRAM_" + code, what + ": " + message, retryable);
			}
			return root;
		}
		catch (IOException e) {
			throw new PublishException("INSTAGRAM_NETWORK", what + ": network error", true);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new PublishException("INSTAGRAM_INTERRUPTED", what + ": interrupted", true);
		}
	}

	private JsonNode parse(byte[] bytes) {
		try {
			return json.readTree(bytes);
		}
		catch (RuntimeException e) {
			return json.createObjectNode();
		}
	}

}
