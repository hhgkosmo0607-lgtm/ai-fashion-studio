package com.aifashion.explainer.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.aifashion.explainer.application.port.ExplainerAiException;
import com.aifashion.explainer.application.port.FactVerifier;
import com.aifashion.explainer.domain.DiagramSpec;
import com.aifashion.explainer.domain.Finding;
import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.explainer.domain.Verdict;
import com.aifashion.explainer.domain.VerificationReport;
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

/** Reviews each manuscript item independently with the E11 verifier prompt. */
@Component
class CodexFactVerifier implements FactVerifier {
	static final String PROMPT_VERSION = "explainer-verify-v2";

	private final CodexCli codex;
	private final JsonMapper json;
	private final String model;
	private final Path workRoot;
	private final String template;
	private final String schema;

	CodexFactVerifier(CodexCli codex, JsonMapper json, @Value("${app.codex.explainer-verifier-model}") String model,
			@Value("${app.work-dir}") Path workRoot) {
		this.codex = codex;
		this.json = json;
		this.model = model;
		this.workRoot = workRoot;
		this.template = resource("prompts/explainer/verify-v2.txt");
		this.schema = resource("prompts/explainer/verification-v1.schema.json");
	}

	@Override
	public Result verify(Manuscript manuscript) {
		CodexResult result;
		try {
			result = codex.run(new CodexRequest(prompt(manuscript), List.of(), schema, model, "medium", null,
					workRoot.resolve("explainer").resolve(Ids.newId().toString()), false));
		}
		catch (CodexFailure f) {
			throw failure(f);
		}
		AttemptRecord attempt = attempt(result);
		try {
			return new Result(parse(result.lastMessage(), manuscript), result.lastMessage(), attempt);
		}
		catch (RuntimeException e) {
			throw new ExplainerAiException(FailureKind.TRANSIENT, "EXPLAINER_UNPARSEABLE", e.getMessage(), attempt);
		}
	}

	/** One line per checkable item, in the domain's order and with the domain's ids (Manuscript.itemList). */
	String prompt(Manuscript manuscript) {
		List<String> lines = manuscript.itemList().stream().map(item -> {
			if (item.tag().equals("diagram WEAVE")) {
				String title = item.checkText().substring(item.checkText().indexOf('|') + 1);
				return item.id() + " [diagram WEAVE " + item.text() + "] (slide title: " + title + ")";
			}
			String text = item.tag().startsWith("table: ") || item.sentence() || item.tag().equals("title") ? item.text() : item.shown();
			// one line per item: a caption's own line breaks would read as new items
			return item.id() + " [" + item.tag() + "] " + text.replace("\n", " / ");
		}).toList();
		return template + "\n\nITEMS TO CHECK:\n" + String.join("\n", lines);
	}

	VerificationReport parse(String answer, Manuscript manuscript) {
		JsonNode root = json.readTree(answer);
		List<Finding> findings = new ArrayList<>();
		for (JsonNode finding : root.required("findings")) {
			JsonNode correction = finding.required("suggestedCorrection");
			findings.add(new Finding(finding.required("id").asString(),
					Verdict.valueOf(finding.required("verdict").asString()), finding.required("reason").asString(),
					correction.isNull() ? null : correction.asString()));
		}
		List<Finding> diagrams = new ArrayList<>();
		for (JsonNode finding : root.required("diagramFindings")) {
			diagrams.add(new Finding(finding.required("slideId").asString(),
					Verdict.valueOf(finding.required("verdict").asString()), finding.required("reason").asString(), null));
		}
		return new VerificationReport(manuscript.hash(), findings, diagrams, model, PROMPT_VERSION);
	}

	private ExplainerAiException failure(CodexFailure f) {
		return new ExplainerAiException(switch (f.kind()) {
			case QUOTA_EXHAUSTED -> FailureKind.QUOTA_EXHAUSTED;
			case TIMEOUT -> FailureKind.TIMEOUT;
			case UNAVAILABLE -> FailureKind.TRANSIENT;
			case FAILED -> FailureKind.PERMANENT;
		}, "CODEX_" + f.kind(), f.getMessage(), attempt(null));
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
