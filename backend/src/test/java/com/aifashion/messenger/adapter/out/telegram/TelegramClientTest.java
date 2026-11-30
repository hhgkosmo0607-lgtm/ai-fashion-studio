package com.aifashion.messenger.adapter.out.telegram;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.aifashion.messenger.application.port.MessengerException;
import com.aifashion.messenger.application.port.MessengerGateway.Button;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class TelegramClientTest {

	private static final String TOKEN = "123:SECRET";

	@TempDir
	Path temp;

	private final JsonMapper json = new JsonMapper();
	private HttpServer server;
	private final List<String> paths = new ArrayList<>();
	private final List<String> bodies = new ArrayList<>();
	private final AtomicReference<String> body = new AtomicReference<>();
	private final AtomicReference<String> contentType = new AtomicReference<>();
	private int status = 200;
	private String response = "{\"ok\":true,\"result\":true}";

	@AfterEach
	void stop() {
		if (server != null) {
			server.stop(0);
		}
	}

	private TelegramClient client() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", this::respond);
		server.start();
		return new TelegramClient("http://127.0.0.1:" + server.getAddress().getPort(), TOKEN, json, HttpClient.newHttpClient());
	}

	private void respond(HttpExchange exchange) throws IOException {
		paths.add(exchange.getRequestURI().getPath());
		contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
		body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
		bodies.add(body.get());
		byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

	@Test
	void pollMapsEveryIncomingKind() throws Exception {
		response = """
				{"ok":true,"result":[
				{"update_id":11,"message":{"chat":{"id":5},"text":"/start"}},
				{"update_id":12,"message":{"chat":{"id":5},"photo":[{"file_id":"small","file_size":10},{"file_id":"large","file_size":20}],"caption":"office"}},
				{"update_id":13,"message":{"chat":{"id":5},"document":{"file_id":"doc","mime_type":"image/png"}}},
				{"update_id":14,"callback_query":{"id":"cb","data":"approve","message":{"chat":{"id":5}}}}
				]}
				""";
		var client = client();
		var incoming = client.poll(10, Duration.ofSeconds(2));
		assertThat(paths).containsExactly("/bot" + TOKEN + "/getUpdates");
		JsonNode request = json.readTree(body.get());
		assertThat(request.path("offset").asLong()).isEqualTo(11);
		assertThat(request.path("timeout").asLong()).isEqualTo(2);
		assertThat(request.path("allowed_updates").get(0).asText()).isEqualTo("message");
		assertThat(request.path("allowed_updates").get(1).asText()).isEqualTo("callback_query");
		assertThat(incoming).hasSize(4);
		assertThat(incoming.get(0).text()).isEqualTo("/start");
		assertThat(incoming.get(1).photoFileId()).isEqualTo("large");
		assertThat(incoming.get(1).caption()).isEqualTo("office");
		assertThat(incoming.get(1).text()).isNull();
		assertThat(incoming.get(2).documentFileId()).isEqualTo("doc");
		assertThat(incoming.get(2).documentMime()).isEqualTo("image/png");
		assertThat(incoming.get(3).callbackId()).isEqualTo("cb");
		assertThat(incoming.get(3).callbackData()).isEqualTo("approve");
	}

	@Test
	void textButtonsAndAcknowledgementUseBotApiFields() throws Exception {
		var client = client();
		client.sendText(5, "Choose", List.of(List.of(new Button("Yes", "approve"))));
		assertThat(paths.getLast()).isEqualTo("/bot" + TOKEN + "/sendMessage");
		JsonNode request = json.readTree(body.get());
		assertThat(request.path("chat_id").asLong()).isEqualTo(5);
		assertThat(request.path("reply_markup").path("inline_keyboard").get(0).get(0).path("callback_data").asText())
				.isEqualTo("approve");
		client.answerButton("cb", null);
		assertThat(paths.getLast()).isEqualTo("/bot" + TOKEN + "/answerCallbackQuery");
		assertThat(json.readTree(body.get()).path("callback_query_id").asText()).isEqualTo("cb");
		assertThatThrownBy(() -> client.sendText(5, "x", List.of(List.of(new Button("x", "é".repeat(33))))))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void mediaGroupContainsAttachmentsAndOnlyFirstCaption() throws Exception {
		Path one = Files.writeString(temp.resolve("one.jpg"), "first");
		Path two = Files.writeString(temp.resolve("two.png"), "second");
		var client = client();
		client.sendPhotos(5, List.of(one, two), "hello");
		assertThat(paths.getLast()).isEqualTo("/bot" + TOKEN + "/sendMediaGroup");
		assertThat(contentType.get()).startsWith("multipart/form-data; boundary=");
		String sent = body.get();
		assertThat(sent).contains("name=\"file0\"; filename=\"one.jpg\"", "Content-Type: image/jpeg", "first",
				"name=\"file1\"; filename=\"two.png\"", "Content-Type: image/png", "second",
				"\"media\":\"attach://file0\"", "\"media\":\"attach://file1\"");
		assertThat(sent.split("\\\"caption\\\"", -1)).hasSize(2);
		client.sendDocuments(5, List.of(one, two), "originals");
		assertThat(body.get()).contains("\"type\":\"document\"");
		client.sendPhotos(5, List.of(one), "single");
		assertThat(paths.getLast()).isEqualTo("/bot" + TOKEN + "/sendPhoto");
		assertThat(body.get()).contains("name=\"photo\"", "name=\"caption\"");
		client.sendDocuments(5, List.of(one), null);
		assertThat(paths.getLast()).isEqualTo("/bot" + TOKEN + "/sendDocument");
		client.sendPhotos(5, java.util.Collections.nCopies(16, one), "sixteen");
		assertThat(paths).endsWith("/bot" + TOKEN + "/sendMediaGroup", "/bot" + TOKEN + "/sendMediaGroup");
		assertThat(bodies.get(bodies.size() - 2)).contains("sixteen", "attach://file9");
		assertThat(bodies.getLast()).doesNotContain("sixteen", "attach://file6").contains("attach://file5");
	}

	@Test
	void videoAndDownloadUseExpectedPaths() throws Exception {
		Path video = Files.writeString(temp.resolve("reel.mp4"), "video");
		var client = client();
		client.sendVideo(5, video, "reel");
		assertThat(paths.getLast()).isEqualTo("/bot" + TOKEN + "/sendVideo");
		assertThat(body.get()).contains("name=\"supports_streaming\"", "true", "Content-Type: video/mp4");
		response = "{\"ok\":true,\"result\":{\"file_path\":\"photos/a.jpg\",\"file_size\":3}}";
		// The fake server uses one response for both steps; the second response's bytes are the downloaded file.
		byte[] downloaded = client.download("id");
		assertThat(downloaded).isEqualTo(response.getBytes(StandardCharsets.UTF_8));
		assertThat(paths).endsWith("/bot" + TOKEN + "/getFile", "/file/bot" + TOKEN + "/photos/a.jpg");
		response = "{\"ok\":true,\"result\":{\"file_path\":\"large.jpg\",\"file_size\":20971521}}";
		assertThat(catchThrowableOfType(MessengerException.class, () -> client.download("big")).retryable()).isFalse();
	}

	@Test
	void failuresAreClassifiedAndNeverExposeToken() throws Exception {
		var client = client();
		status = 429;
		response = "{\"ok\":false,\"error_code\":429,\"description\":\"slow " + TOKEN
				+ "\",\"parameters\":{\"retry_after\":7}}";
		MessengerException limited = catchThrowableOfType(MessengerException.class,
				() -> client.sendText(5, "x", List.of()));
		assertThat(limited.retryable()).isTrue();
		assertThat(limited.retryAfter()).isEqualTo(Duration.ofSeconds(7));
		assertThat(limited.getMessage()).doesNotContain(TOKEN);
		status = 400;
		response = "{\"ok\":false,\"error_code\":400,\"description\":\"bad\"}";
		MessengerException bad = catchThrowableOfType(MessengerException.class,
				() -> client.sendText(5, "x", List.of()));
		assertThat(bad.retryable()).isFalse();
		assertThat(bad.getMessage()).doesNotContain(TOKEN);
		status = 500;
		MessengerException serverError = catchThrowableOfType(MessengerException.class,
				() -> client.sendText(5, "x", List.of()));
		assertThat(serverError.retryable()).isTrue();
		server.stop(0);
		MessengerException offline = catchThrowableOfType(MessengerException.class,
				() -> client.sendText(5, "x", List.of()));
		assertThat(offline.retryable()).isTrue();
		assertThat(offline.getMessage()).doesNotContain(TOKEN);
	}

}
