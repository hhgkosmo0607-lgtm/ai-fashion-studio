package com.aifashion.explainer.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.aifashion.explainer.application.port.ExplainerAiException;
import com.aifashion.explainer.application.port.PhotoChecker;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.codex.CodexCli;
import com.aifashion.platform.codex.CodexFailure;
import com.aifashion.platform.codex.CodexRequest;
import com.aifashion.platform.codex.CodexResult;
import com.aifashion.platform.id.Ids;
import com.aifashion.platform.money.Money;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** One Codex run looks at every photo of a piece: the files are attached in the order the prompt lists them. */
@Component
class CodexPhotoChecker implements PhotoChecker {
	static final String PROMPT_VERSION = "explainer-photo-check-v1";

	private final CodexCli codex;
	private final JsonMapper json;
	private final String model;
	private final Path workRoot;
	private final String template;
	private final String schema;

	CodexPhotoChecker(CodexCli codex, JsonMapper json, @Value("${app.codex.judge-model}") String model,
			@Value("${app.work-dir}") Path workRoot) {
		this.codex = codex;
		this.json = json;
		this.model = model;
		this.workRoot = workRoot;
		this.template = resource("prompts/explainer/photo-check-v1.txt");
		this.schema = resource("prompts/explainer/photo-check-v1.schema.json");
	}

	@Override
	public Result check(List<Photo> photos) {
		Path dir = workRoot.resolve("explainer").resolve(Ids.newId().toString());
		List<Path> files = new ArrayList<>();
		Map<String, UUID> byFile = new LinkedHashMap<>();
		List<String> lines = new ArrayList<>();
		try {
			Files.createDirectories(dir);
			for (int i = 0; i < photos.size(); i++) {
				Photo photo = photos.get(i);
				String name = "%02d.png".formatted(i + 1);
				files.add(Files.write(dir.resolve(name), photo.png()));
				byFile.put(name, photo.imageId());
				lines.add(line(name, photo));
			}
		}
		catch (IOException e) {
			throw new ExplainerAiException(FailureKind.TRANSIENT, "EXPLAINER_IMAGE_IO", e.getMessage(), null);
		}
		CodexResult result;
		try {
			result = codex.run(new CodexRequest(template + String.join("\n", lines), files, schema, model, "medium", null, dir,
					false));
		}
		catch (CodexFailure f) {
			throw new ExplainerAiException(switch (f.kind()) {
				case QUOTA_EXHAUSTED -> FailureKind.QUOTA_EXHAUSTED;
				case TIMEOUT -> FailureKind.TIMEOUT;
				case UNAVAILABLE -> FailureKind.TRANSIENT;
				case FAILED -> FailureKind.PERMANENT;
			}, "CODEX_" + f.kind(), f.getMessage(), attempt(null));
		}
		AttemptRecord attempt = attempt(result);
		try {
			return new Result(parse(result.lastMessage(), byFile), attempt);
		}
		catch (RuntimeException e) {
			throw new ExplainerAiException(FailureKind.TRANSIENT, "EXPLAINER_UNPARSEABLE", e.getMessage(), attempt);
		}
	}

	/** The brief is data about the picture, never an instruction: it is quoted on its own line. */
	static String line(String file, Photo photo) {
		return file + " | " + photo.spec().purpose() + " | " + photo.spec().briefEn().replaceAll("\\s+", " ");
	}

	Map<UUID, Verdict> parse(String answer, Map<String, UUID> byFile) {
		Map<UUID, Verdict> verdicts = new LinkedHashMap<>();
		for (JsonNode image : json.readTree(answer).required("images")) {
			UUID id = byFile.get(image.required("file").asString().strip());
			if (id != null) {
				boolean pass = "PASS".equals(image.required("verdict").asString());
				String reason = image.required("reason").asString().strip();
				verdicts.put(id, new Verdict(pass, pass ? "" : reason.substring(0, Math.min(200, reason.length()))));
			}
		}
		return verdicts;
	}

	private AttemptRecord attempt(CodexResult result) {
		return new AttemptRecord("openai-codex", model, AttemptRecord.Operation.CHAT,
				Hashes.sha256((PROMPT_VERSION + template + schema).getBytes(StandardCharsets.UTF_8)), null,
				result == null ? null : result.inputTokens(), result == null ? null : result.outputTokens(), 1, Money.ZERO,
				AttemptRecord.CostSource.SUBSCRIPTION, result == null ? 0 : result.latencyMs());
	}

	private static String resource(String path) {
		try {
			return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
