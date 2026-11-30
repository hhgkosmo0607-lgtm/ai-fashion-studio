package com.aifashion.quality.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.codex.CodexCli;
import com.aifashion.platform.codex.CodexFailure;
import com.aifashion.platform.codex.CodexRequest;
import com.aifashion.platform.codex.CodexResult;
import com.aifashion.platform.image.NormalizedBox;
import com.aifashion.platform.money.Money;
import com.aifashion.quality.api.EvaluationInput;
import com.aifashion.quality.api.QualityException;
import com.aifashion.quality.application.port.ImageJudge;
import com.aifashion.quality.domain.JudgeReading;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
class CodexImageJudge implements ImageJudge {

	static final String PROMPT_VERSION = "image-judge-v1";

	private final CodexCli codex;
	private final JsonMapper json;
	private final String model;
	private final String template;
	private final String schema;

	CodexImageJudge(CodexCli codex, JsonMapper json, @Value("${app.codex.judge-model}") String model) {
		this.codex = codex;
		this.json = json;
		this.model = model;
		this.template = resource("prompts/" + PROMPT_VERSION + ".txt");
		this.schema = resource("prompts/image-judge.schema.json");
	}

	private static String known(String value) {
		return value == null || value.isBlank() ? "unknown" : value;
	}

	@Override
	public Reading judge(EvaluationInput in) {
		String details = IntStream.range(0, in.anchorDetails().size())
			.mapToObj(i -> "  " + (i + 1) + ". " + in.anchorDetails().get(i))
			.collect(Collectors.joining("\n"));
		// a confirmed analysis may leave the material or subtype empty; that must not fail every check of the lookbook
		String prompt = template.replace("{{anchorName}}", known(in.anchorName()))
			.replace("{{anchorHex}}", known(in.anchorHex()))
			.replace("{{anchorMaterial}}", known(in.anchorMaterial()))
			.replace("{{outfit}}", known(in.outfitDescription()))
			.replace("{{mood}}", known(in.sceneMood()))
			.replace("{{details}}", details.isEmpty() ? "  (none)" : details);
		CodexResult result;
		try {
			result = codex.run(new CodexRequest(prompt, List.of(in.image(), in.modelReference(), in.garmentReference()),
					schema, model, "medium", null, in.image().getParent().resolve("judge"), false));
		}
		catch (CodexFailure f) {
			throw new QualityException(switch (f.kind()) {
				case QUOTA_EXHAUSTED -> FailureKind.QUOTA_EXHAUSTED;
				case TIMEOUT -> FailureKind.TIMEOUT;
				case UNAVAILABLE -> FailureKind.TRANSIENT;
				case FAILED -> FailureKind.PERMANENT;
			}, "CODEX_" + f.kind(), f.getMessage(), null);
		}
		var attempt = new AttemptRecord("openai-codex", model, AttemptRecord.Operation.JUDGE,
				Hashes.sha256(prompt.getBytes(StandardCharsets.UTF_8)), null, result.inputTokens(), result.outputTokens(), 0,
				Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, result.latencyMs());
		try {
			return new Reading(parse(result.lastMessage(), in.anchorDetails().size()), result.lastMessage(), attempt);
		}
		catch (RuntimeException e) {
			throw new QualityException(FailureKind.TRANSIENT, "JUDGE_UNPARSEABLE", e.getMessage(), attempt);
		}
	}

	JudgeReading parse(String answer, int detailCount) {
		JsonNode r = json.readTree(answer);
		List<Boolean> checks = new ArrayList<>();
		r.path("detail_checks").forEach(v -> checks.add(v.asBoolean()));
		// a short answer counts missing details as not shown
		while (checks.size() < detailCount) {
			checks.add(false);
		}
		List<String> hints = new ArrayList<>();
		r.path("fix_hints").forEach(v -> hints.add(v.asString()));
		return new JudgeReading(box(r.path("anchor_box")), box(r.path("person_box")), checks.subList(0, detailCount),
				r.path("texture").asDouble(1), r.path("identity").asDouble(1), r.path("body_errors").asString("ambiguous"),
				r.path("naturalness").asDouble(1), r.path("background").asDouble(1), r.path("aesthetic").asDouble(1),
				r.path("text_in_image").asBoolean(true), r.path("summary_ko").asString(""), hints);
	}

	private static NormalizedBox box(JsonNode node) {
		List<Double> values = new ArrayList<>();
		node.forEach(v -> values.add(v.asDouble()));
		return NormalizedBox.fromModel(values);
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
