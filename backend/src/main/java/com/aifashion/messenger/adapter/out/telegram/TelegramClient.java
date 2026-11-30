package com.aifashion.messenger.adapter.out.telegram;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.aifashion.messenger.application.port.MessengerException;
import com.aifashion.messenger.application.port.MessengerGateway;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public class TelegramClient implements MessengerGateway {

	private static final int MAX_DOWNLOAD_BYTES = 20 * 1024 * 1024;

	private final String baseUrl;
	private final String token;
	private final JsonMapper json;
	private final HttpClient http;

	public TelegramClient(String baseUrl, String token, JsonMapper json, HttpClient http) {
		this.baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://api.telegram.org" : baseUrl.replaceAll("/+$", "");
		this.token = token;
		this.json = json;
		this.http = http;
	}

	@Override
	public List<Incoming> poll(long offset, Duration wait) {
		long seconds = Math.max(0, wait.toSeconds());
		JsonNode result = call("getUpdates", Map.of("offset", Math.addExact(offset, 1), "timeout", seconds,
				"allowed_updates", List.of("message", "callback_query")), wait.plusSeconds(10));
		List<Incoming> updates = new ArrayList<>();
		for (JsonNode update : result) {
			long id = update.path("update_id").asLong();
			JsonNode callback = update.path("callback_query");
			if (!callback.isMissingNode()) {
				updates.add(new Incoming(id, callback.path("message").path("chat").path("id").asLong(), null, null,
						null, null, null, value(callback, "id"), value(callback, "data")));
				continue;
			}
			JsonNode message = update.path("message");
			if (message.isMissingNode()) {
				continue;
			}
			String photo = null;
			JsonNode photos = message.path("photo");
			if (photos.isArray() && !photos.isEmpty()) {
				JsonNode largest = null;
				long largestSize = -1;
				for (JsonNode candidate : photos) {
					long size = candidate.path("file_size").asLong(candidate.path("width").asLong()
							* candidate.path("height").asLong());
					if (size >= largestSize) {
						largest = candidate;
						largestSize = size;
					}
				}
				photo = value(largest, "file_id");
			}
			JsonNode document = message.path("document");
			updates.add(new Incoming(id, message.path("chat").path("id").asLong(), value(message, "text"),
					value(message, "caption"), photo, value(document, "file_id"), value(document, "mime_type"), null,
					null));
		}
		return updates;
	}

	@Override
	public void sendText(long chatId, String text, List<List<Button>> buttons) {
		Map<String, Object> body = new java.util.LinkedHashMap<>();
		body.put("chat_id", chatId);
		body.put("text", text);
		if (!buttons.isEmpty()) {
			List<List<Map<String, String>>> rows = new ArrayList<>();
			for (List<Button> row : buttons) {
				List<Map<String, String>> items = new ArrayList<>();
				for (Button button : row) {
					if (button.data().getBytes(StandardCharsets.UTF_8).length > 64) {
						throw new IllegalArgumentException("callback_data exceeds 64 bytes");
					}
					items.add(Map.of("text", button.label(), "callback_data", button.data()));
				}
				rows.add(items);
			}
			body.put("reply_markup", Map.of("inline_keyboard", rows));
		}
		call("sendMessage", body, Duration.ofSeconds(30));
	}

	@Override
	public void sendPhotos(long chatId, List<Path> photos, String caption) {
		sendFiles(chatId, photos, caption, "photo", "sendPhoto");
	}

	@Override
	public void sendDocuments(long chatId, List<Path> files, String caption) {
		sendFiles(chatId, files, caption, "document", "sendDocument");
	}

	@Override
	public void sendVideo(long chatId, Path video, String caption) {
		multipart("sendVideo", Map.of("chat_id", chatId, "supports_streaming", true), "video", List.of(video), caption);
	}

	@Override
	public byte[] download(String fileId) {
		JsonNode file = call("getFile", Map.of("file_id", fileId), Duration.ofSeconds(30));
		if (file.path("file_size").asLong() > MAX_DOWNLOAD_BYTES) {
			throw new MessengerException("getFile: file exceeds 20 MB", false, null);
		}
		String path = value(file, "file_path");
		if (path == null || path.startsWith("/") || path.contains("..")) {
			throw new MessengerException("getFile: invalid file path", false, null);
		}
		byte[] bytes = request("download", HttpRequest.newBuilder(fileUri(path))
				.timeout(Duration.ofSeconds(60)).GET().build());
		if (bytes.length > MAX_DOWNLOAD_BYTES) {
			throw new MessengerException("download: file exceeds 20 MB", false, null);
		}
		return bytes;
	}

	@Override
	public void answerButton(String callbackId, String text) {
		Map<String, Object> body = new java.util.LinkedHashMap<>();
		body.put("callback_query_id", callbackId);
		if (text != null) {
			body.put("text", text);
		}
		call("answerCallbackQuery", body, Duration.ofSeconds(30));
	}

	private void sendFiles(long chatId, List<Path> files, String caption, String type, String singleMethod) {
		if (files.isEmpty()) {
			throw new IllegalArgumentException("files must contain at least one entry");
		}
		for (int start = 0; start < files.size(); start += 10) {
			List<Path> batch = files.subList(start, Math.min(start + 10, files.size()));
			multipart(batch.size() == 1 ? singleMethod : "sendMediaGroup", Map.of("chat_id", chatId), type, batch,
					start == 0 ? caption : null);
		}
	}

	private void multipart(String method, Map<String, Object> fields, String type, List<Path> files, String caption) {
		String boundary = "telegram-" + UUID.randomUUID();
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		try {
			for (var entry : fields.entrySet()) {
				part(body, boundary, entry.getKey(), String.valueOf(entry.getValue()));
			}
			if (method.equals("sendMediaGroup")) {
				List<Map<String, Object>> media = new ArrayList<>();
				for (int i = 0; i < files.size(); i++) {
					Map<String, Object> item = new java.util.LinkedHashMap<>();
					item.put("type", type);
					item.put("media", "attach://file" + i);
					if (i == 0 && caption != null) {
						item.put("caption", caption);
					}
					media.add(item);
				}
				part(body, boundary, "media", json.writeValueAsString(media));
			}
			else {
				if (caption != null) {
					part(body, boundary, "caption", caption);
				}
			}
			for (int i = 0; i < files.size(); i++) {
				Path file = files.get(i);
				String name = method.equals("sendMediaGroup") ? "file" + i : type;
				String filename = file.getFileName().toString().replace("\"", "_").replace("\r", "_").replace("\n", "_");
				write(body, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name
						+ "\"; filename=\"" + filename + "\"\r\nContent-Type: " + mime(file) + "\r\n\r\n");
				Files.copy(file, body);
				write(body, "\r\n");
			}
			write(body, "--" + boundary + "--\r\n");
		}
		catch (IOException e) {
			throw new MessengerException(method + ": cannot read attachment", false, null);
		}
		HttpRequest request = HttpRequest.newBuilder(uri(method)).timeout(Duration.ofSeconds(60))
				.header("Content-Type", "multipart/form-data; boundary=" + boundary)
				.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
		parse(method, request(method, request));
	}

	private JsonNode call(String method, Object body, Duration timeout) {
		HttpRequest request = HttpRequest.newBuilder(uri(method)).timeout(timeout).header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
		return parse(method, request(method, request));
	}

	private byte[] request(String method, HttpRequest request) {
		try {
			HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				throw failure(method, response.statusCode(), response.body());
			}
			return response.body();
		}
		catch (IOException e) {
			throw new MessengerException(method + ": network error", true, null);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new MessengerException(method + ": interrupted", true, null);
		}
	}

	private JsonNode parse(String method, byte[] bytes) {
		try {
			JsonNode root = json.readTree(bytes);
			if (!root.path("ok").asBoolean()) {
				throw failure(method, root.path("error_code").asInt(500), bytes);
			}
			return root.path("result");
		}
		catch (MessengerException e) {
			throw e;
		}
		catch (RuntimeException e) {
			throw new MessengerException(method + ": invalid response", true, null);
		}
	}

	private MessengerException failure(String method, int status, byte[] bytes) {
		String description = "HTTP " + status;
		Duration retryAfter = null;
		try {
			JsonNode root = json.readTree(bytes);
			String detail = value(root, "description");
			if (detail != null) {
				description = detail.replace(token, "[redacted]");
			}
			if (status == 429 && root.path("parameters").path("retry_after").canConvertToLong()) {
				retryAfter = Duration.ofSeconds(root.path("parameters").path("retry_after").asLong());
			}
		}
		catch (RuntimeException ignored) {
			// The HTTP status still tells us whether another attempt is useful.
		}
		return new MessengerException(method + ": " + description, status == 429 || status >= 500, retryAfter);
	}

	private URI uri(String method) {
		try {
			return URI.create(baseUrl + "/bot" + token + "/" + method);
		}
		catch (IllegalArgumentException e) {
			throw new MessengerException(method + ": invalid URL", false, null);
		}
	}

	private URI fileUri(String path) {
		try {
			return URI.create(baseUrl + "/file/bot" + token + "/" + path);
		}
		catch (IllegalArgumentException e) {
			throw new MessengerException("download: invalid URL", false, null);
		}
	}

	private static String value(JsonNode node, String field) {
		JsonNode value = node.path(field);
		return value.isMissingNode() || value.isNull() ? null : value.asText();
	}

	private static void part(ByteArrayOutputStream body, String boundary, String name, String value) throws IOException {
		write(body, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n");
	}

	private static void write(ByteArrayOutputStream body, String text) throws IOException {
		body.write(text.getBytes(StandardCharsets.UTF_8));
	}

	private static String mime(Path file) {
		String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
		String extension = name.substring(name.lastIndexOf('.') + 1);
		return switch (extension) {
			case "jpg", "jpeg" -> "image/jpeg";
			case "png" -> "image/png";
			case "mp4" -> "video/mp4";
			case "zip" -> "application/zip";
			default -> "application/octet-stream";
		};
	}

}
