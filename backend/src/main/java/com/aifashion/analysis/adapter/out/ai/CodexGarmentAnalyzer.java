package com.aifashion.analysis.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.api.GarmentShape;
import com.aifashion.analysis.application.port.AnalyzerException;
import com.aifashion.analysis.application.port.GarmentAnalyzer;
import com.aifashion.analysis.domain.Detection;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.codex.CodexCli;
import com.aifashion.platform.codex.CodexFailure;
import com.aifashion.platform.codex.CodexRequest;
import com.aifashion.platform.codex.CodexResult;
import com.aifashion.platform.image.NormalizedBox;
import com.aifashion.platform.money.Money;
import com.aifashion.wardrobe.api.GarmentCategory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
class CodexGarmentAnalyzer implements GarmentAnalyzer {

	static final String PROMPT_VERSION = "garment-analysis-v3";

	private final CodexCli codex;
	private final JsonMapper json;
	private final String model;
	private final String prompt;
	private final String schema;

	CodexGarmentAnalyzer(CodexCli codex, JsonMapper json, @Value("${app.codex.analysis-model}") String model) {
		this.codex = codex;
		this.json = json;
		this.model = model;
		this.prompt = resource("prompts/" + PROMPT_VERSION + ".txt");
		this.schema = resource("prompts/garment-analysis.schema.json");
	}

	@Override
	public Result analyze(Path image) {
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
			}, "CODEX_" + f.kind(), f.getMessage(), attempt(null, 0));
		}
		AttemptRecord attempt = attempt(result, 0);
		try {
			return parse(result.lastMessage(), attempt);
		}
		catch (RuntimeException e) {
			throw new AnalyzerException(FailureKind.TRANSIENT, "ANALYSIS_UNPARSEABLE", e.getMessage(), attempt);
		}
	}

	Result parse(String answer, AttemptRecord attempt) {
		JsonNode root = json.readTree(answer);
		JsonNode a = root.required("attributes");
		List<ColorSpec> colors = new ArrayList<>();
		for (JsonNode c : a.path("colors")) {
			String hex = c.path("hex").asString();
			if (hex.matches("#[0-9A-Fa-f]{6}")) {
				colors.add(new ColorSpec(c.path("name_ko").asString(), c.path("name_en").asString(), hex,
						c.path("role").asString("PRIMARY")));
			}
		}
		var attributes = new GarmentAttributes(GarmentCategory.valueOf(a.required("category").asString()),
				a.path("subtype").asString(), colors, a.path("material").path("guess").asString(),
				a.path("pattern").asString(), a.path("fit").asString(), a.path("length").asString(), strings(a.path("details")),
				strings(a.path("season")), strings(a.path("style_keywords")), shape(a.path("shape")));
		NormalizedBox garmentBox = null;
		for (JsonNode g : root.path("garments_detected")) {
			if (g.path("is_primary").asBoolean()) {
				garmentBox = box(g.path("bbox"));
			}
		}
		List<NormalizedBox> faces = new ArrayList<>();
		for (JsonNode f : root.path("faces_detected")) {
			NormalizedBox b = box(f.path("bbox"));
			if (b != null) {
				faces.add(b);
			}
		}
		var detection = new Detection(garmentBox, faces, a.path("visible_text").asString(""),
				root.path("confidence").asDouble(0), null);
		return new Result(attributes, detection, answer, "openai-codex", model, PROMPT_VERSION, attempt);
	}

	// A wrong or unknown value drops only that field: one bad shape value must not fail the whole analysis.
	private static GarmentShape shape(JsonNode s) {
		if (!s.isObject()) {
			return GarmentShape.UNKNOWN;
		}
		JsonNode length = s.path("length_level");
		return new GarmentShape(value(s, "fit", GarmentShape.Fit.class),
				length.isIntegralNumber() && length.canConvertToInt() ? length.asInt() : null,
				value(s, "leg_shape", GarmentShape.LegShape.class), value(s, "skirt_shape", GarmentShape.SkirtShape.class),
				value(s, "rise", GarmentShape.Rise.class), value(s, "warmth", GarmentShape.Warmth.class),
				value(s, "neckline", GarmentShape.Neckline.class), bool(s, "open_front"),
				value(s, "waterproof", GarmentShape.Waterproof.class),
				value(s, "pattern_scale", GarmentShape.PatternScale.class), value(s, "shoe_bulk", GarmentShape.ShoeBulk.class),
				bool(s, "distressed"), bool(s, "big_logo"), value(s, "metal", GarmentShape.Metal.class),
				value(s, "heel", GarmentShape.Heel.class), value(s, "shaft", GarmentShape.Shaft.class),
				bool(s, "deep_neck"), value(s, "sheen", GarmentShape.Sheen.class),
				value(s, "texture", GarmentShape.Texture.class));
	}

	private static <E extends Enum<E>> E value(JsonNode s, String field, Class<E> type) {
		JsonNode v = s.path(field);
		if (!v.isString()) {
			return null;
		}
		try {
			return Enum.valueOf(type, v.asString());
		}
		catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static Boolean bool(JsonNode s, String field) {
		JsonNode v = s.path(field);
		return v.isBoolean() ? v.asBoolean() : null;
	}

	private static NormalizedBox box(JsonNode node) {
		List<Double> values = new ArrayList<>();
		node.forEach(v -> values.add(v.asDouble()));
		return NormalizedBox.fromModel(values);
	}

	private static List<String> strings(JsonNode node) {
		List<String> out = new ArrayList<>();
		node.forEach(v -> out.add(v.asString()));
		return out;
	}

	private AttemptRecord attempt(CodexResult result, int images) {
		return new AttemptRecord("openai-codex", model, AttemptRecord.Operation.CHAT, Hashes.sha256(
				(PROMPT_VERSION + schema).getBytes(StandardCharsets.UTF_8)), null,
				result == null ? null : result.inputTokens(), result == null ? null : result.outputTokens(), images,
				Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, result == null ? 0 : result.latencyMs());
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
