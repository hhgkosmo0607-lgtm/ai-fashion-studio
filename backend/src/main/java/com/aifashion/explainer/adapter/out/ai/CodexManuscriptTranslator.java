package com.aifashion.explainer.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import com.aifashion.explainer.application.port.ExplainerAiException;
import com.aifashion.explainer.application.port.ManuscriptTranslator;
import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.codex.CodexCli;
import com.aifashion.platform.codex.CodexFailure;
import com.aifashion.platform.codex.CodexRequest;
import com.aifashion.platform.codex.CodexResult;
import com.aifashion.platform.id.Ids;
import com.aifashion.platform.money.Money;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * The Chinese edition through Codex on the ChatGPT plan: the manuscript goes in as the writer's own JSON and comes
 * back in the same schema, so the writer's parser reads it. Text only, no images.
 */
@Component
class CodexManuscriptTranslator implements ManuscriptTranslator {

	static final String PROMPT_VERSION = "explainer-translate-v1";

	private final CodexCli codex;
	private final CodexManuscriptWriter writer;
	private final String model;
	private final Path workRoot;
	private final String template;
	private final String schema;

	CodexManuscriptTranslator(CodexCli codex, CodexManuscriptWriter writer,
			@Value("${app.codex.explainer-writer-model}") String model, @Value("${app.work-dir}") Path workRoot) {
		this.codex = codex;
		this.writer = writer;
		this.model = model;
		this.workRoot = workRoot;
		this.template = resource("prompts/explainer/translate-v1.txt");
		this.schema = resource("prompts/explainer/manuscript-v4.schema.json");
	}

	@Override
	public Result translate(Manuscript manuscript) {
		CodexResult result;
		try {
			result = codex.run(new CodexRequest(template + "\n" + writer.toJson(manuscript), List.of(), schema, model, "medium",
					null, workRoot.resolve("explainer").resolve(Ids.newId().toString()), false));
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
			return new Result(writer.parse(result.lastMessage()), attempt);
		}
		catch (RuntimeException e) {
			throw new ExplainerAiException(FailureKind.TRANSIENT, "EXPLAINER_UNPARSEABLE", e.getMessage(), attempt);
		}
	}

	private AttemptRecord attempt(CodexResult result) {
		return new AttemptRecord("openai-codex", model, AttemptRecord.Operation.CHAT,
				Hashes.sha256((PROMPT_VERSION + schema).getBytes(StandardCharsets.UTF_8)), null,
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
