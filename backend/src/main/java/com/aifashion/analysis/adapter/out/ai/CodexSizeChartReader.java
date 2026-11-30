package com.aifashion.analysis.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.aifashion.analysis.application.port.AnalyzerException;
import com.aifashion.analysis.application.port.SizeChartReader;
import com.aifashion.analysis.domain.Measurement;
import com.aifashion.analysis.domain.SizeChartReading;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.codex.CodexCli;
import com.aifashion.platform.codex.CodexFailure;
import com.aifashion.platform.codex.CodexRequest;
import com.aifashion.platform.codex.CodexResult;
import com.aifashion.platform.money.Money;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Reads a size chart with Codex on the ChatGPT plan. Model choice: docs/phase0/E10-SIZE-CHART.md. */
@Component
class CodexSizeChartReader implements SizeChartReader {

	static final String PROMPT_VERSION = "size-chart-v1";

	private final CodexCli codex;
	private final JsonMapper json;
	private final String model;
	private final String prompt;
	private final String schema;

	CodexSizeChartReader(CodexCli codex, JsonMapper json, @Value("${app.codex.size-chart-model}") String model) {
		this.codex = codex;
		this.json = json;
		this.model = model;
		this.prompt = resource("prompts/" + PROMPT_VERSION + ".txt");
		this.schema = resource("prompts/size-chart.schema.json");
	}

	@Override
	public Result read(Path image) {
		CodexResult result;
		try {
			result = codex.run(new CodexRequest(prompt, List.of(image), schema, model, "medium", null, image.getParent(), false));
		}
		catch (CodexFailure f) {
			throw new AnalyzerException(switch (f.kind()) {
				case QUOTA_EXHAUSTED -> FailureKind.QUOTA_EXHAUSTED;
				case TIMEOUT -> FailureKind.TIMEOUT;
				case UNAVAILABLE -> FailureKind.TRANSIENT;
				case FAILED -> FailureKind.PERMANENT;
			}, "CODEX_" + f.kind(), f.getMessage(), attempt(null));
		}
		AttemptRecord attempt = attempt(result);
		SizeChartReading reading;
		try {
			reading = parse(result.lastMessage());
		}
		catch (RuntimeException e) {
			throw new AnalyzerException(FailureKind.TRANSIENT, "SIZE_CHART_UNPARSEABLE", e.getMessage(), attempt);
		}
		if (!reading.sizeChart()) {
			throw new AnalyzerException(FailureKind.PERMANENT, "NOT_A_SIZE_CHART", "no size table in the image", attempt);
		}
		return new Result(reading, result.lastMessage(), model, PROMPT_VERSION, attempt);
	}

	SizeChartReading parse(String answer) {
		JsonNode root = json.readTree(answer);
		List<SizeChartReading.Column> columns = new ArrayList<>();
		for (JsonNode c : root.required("columns")) {
			String m = c.required("measurement").asString();
			columns.add(new SizeChartReading.Column(c.path("header").asString(""),
					"IGNORE".equals(m) ? null : Measurement.valueOf(m),
					SizeChartReading.Basis.valueOf(c.required("basis").asString())));
		}
		List<SizeChartReading.Row> rows = new ArrayList<>();
		for (JsonNode r : root.required("rows")) {
			List<Double> values = new ArrayList<>();
			r.required("values").forEach(v -> values.add(v.isNumber() ? v.asDouble() : null));
			rows.add(new SizeChartReading.Row(r.required("label").asString(), values));
		}
		List<String> unreadable = new ArrayList<>();
		root.path("unreadable").forEach(v -> unreadable.add(v.asString()));
		return new SizeChartReading(root.required("is_size_chart").asBoolean(),
				SizeChartReading.Unit.valueOf(root.required("unit").asString()), columns, rows, unreadable,
				root.path("confidence").asDouble(0));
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
