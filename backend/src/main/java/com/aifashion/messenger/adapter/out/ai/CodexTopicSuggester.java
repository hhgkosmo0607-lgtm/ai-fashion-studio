package com.aifashion.messenger.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.messenger.application.port.TopicPool;
import com.aifashion.messenger.application.port.TopicSuggester;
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

/** One short Codex run on the writer's model; the known topics travel as data below the instructions. */
@Component
class CodexTopicSuggester implements TopicSuggester {

	static final String PROMPT_VERSION = "topics-suggest-v1";

	private final CodexCli codex;
	private final JsonMapper json;
	private final String model;
	private final Path workRoot;
	private final String template;
	private final String schema;

	CodexTopicSuggester(CodexCli codex, JsonMapper json, @Value("${app.codex.explainer-writer-model}") String model,
			@Value("${app.work-dir}") Path workRoot) {
		this.codex = codex;
		this.json = json;
		this.model = model;
		this.workRoot = workRoot;
		this.template = resource("prompts/topics/suggest-v1.txt");
		this.schema = resource("prompts/topics/suggest-v1.schema.json");
	}

	@Override
	public Result suggest(List<String> known, int perLane) {
		CodexResult result;
		try {
			result = codex.run(new CodexRequest(prompt(known, perLane), List.of(), schema, model, "medium", null,
					workRoot.resolve("topics").resolve(Ids.newId().toString()), false));
		}
		catch (CodexFailure f) {
			throw new Failure(switch (f.kind()) {
				case QUOTA_EXHAUSTED -> FailureKind.QUOTA_EXHAUSTED;
				case TIMEOUT -> FailureKind.TIMEOUT;
				case UNAVAILABLE -> FailureKind.TRANSIENT;
				case FAILED -> FailureKind.PERMANENT;
			}, "CODEX_" + f.kind(), f.getMessage(), attempt(null));
		}
		AttemptRecord attempt = attempt(result);
		try {
			return new Result(parse(result.lastMessage()), attempt);
		}
		catch (RuntimeException e) {
			throw new Failure(FailureKind.TRANSIENT, "TOPICS_UNPARSEABLE", e.getMessage(), attempt);
		}
	}

	String prompt(List<String> known, int perLane) {
		StringBuilder prompt = new StringBuilder(template.replace("{perLane}", String.valueOf(perLane)));
		// newest last; the list is capped so the prompt stays small as the pool grows
		for (String topic : known.subList(Math.max(0, known.size() - 150), known.size())) {
			prompt.append("- ").append(topic.replaceAll("\\s+", " ")).append('\n');
		}
		return prompt.toString();
	}

	List<Suggestion> parse(String answer) {
		List<Suggestion> suggestions = new ArrayList<>();
		for (JsonNode topic : json.readTree(answer).required("topics")) {
			suggestions.add(new Suggestion(TopicPool.Lane.valueOf(topic.required("lane").asString()),
					topic.required("topic").asString()));
		}
		return suggestions;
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
