package com.aifashion.styling.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.codex.CodexCli;
import com.aifashion.platform.codex.CodexFailure;
import com.aifashion.platform.codex.CodexRequest;
import com.aifashion.platform.codex.CodexResult;
import com.aifashion.platform.id.Ids;
import com.aifashion.platform.money.Money;
import com.aifashion.styling.application.port.OutfitSuggester;
import com.aifashion.styling.application.port.SuggesterException;
import com.aifashion.styling.domain.ModelSlot;
import com.aifashion.styling.domain.OutfitDraft;
import com.aifashion.styling.domain.OutfitItem;
import com.aifashion.styling.domain.PaletteColor;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.StylingMode;
import com.aifashion.styling.domain.SuggestedItem;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
class CodexOutfitSuggester implements OutfitSuggester {

	static final String PROMPT_VERSION = "outfit-suggestions-v2";

	private final CodexCli codex;
	private final JsonMapper json;
	private final String model;
	private final Path workRoot;
	private final String template;
	private final String schema;

	CodexOutfitSuggester(CodexCli codex, JsonMapper json, @Value("${app.codex.styling-model}") String model,
			@Value("${app.work-dir}") Path workRoot) {
		this.codex = codex;
		this.json = json;
		this.model = model;
		this.workRoot = workRoot;
		this.template = resource("prompts/" + PROMPT_VERSION + ".txt");
		this.schema = resource("prompts/outfit-suggestions.schema.json");
	}

	@Override
	public Result suggest(Request request) {
		String prompt = prompt(request);
		Path dir = workRoot.resolve("styling").resolve(Ids.newId().toString());
		CodexResult result;
		try {
			result = codex.run(new CodexRequest(prompt, List.of(), schema, model, "medium", null, dir, false));
		}
		catch (CodexFailure f) {
			throw new SuggesterException(switch (f.kind()) {
				case QUOTA_EXHAUSTED -> FailureKind.QUOTA_EXHAUSTED;
				case TIMEOUT -> FailureKind.TIMEOUT;
				case UNAVAILABLE -> FailureKind.TRANSIENT;
				case FAILED -> FailureKind.PERMANENT;
			}, "CODEX_" + f.kind(), f.getMessage(), null);
		}
		AttemptRecord attempt = new AttemptRecord("openai-codex", model, AttemptRecord.Operation.CHAT,
				Hashes.sha256(prompt.getBytes(StandardCharsets.UTF_8)), null, result.inputTokens(), result.outputTokens(), 0,
				Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, result.latencyMs());
		try {
			return new Result(parse(result.lastMessage(), request.anchorGarmentId()), attempt);
		}
		catch (RuntimeException e) {
			throw new SuggesterException(FailureKind.TRANSIENT, "STYLING_UNPARSEABLE", e.getMessage(), attempt);
		}
	}

	String prompt(Request r) {
		GarmentAttributes a = r.anchor();
		String anchorSlot = Slot.of(a.category()).name();
		String anchor = "%s; colors %s; material %s; pattern %s; fit %s; length %s; details: %s".formatted(a.subtype(),
				a.colors().stream().map(c -> c.nameEn() + " " + c.hex()).collect(Collectors.joining(", ")), a.material(),
				a.pattern(), a.fit(), a.length(), String.join("; ", a.details()));
		String wardrobe = r.mode() == StylingMode.WARDROBE ? "WARDROBE (use ONLY these garment ids):\n" + r.wardrobe()
			.entries()
			.stream()
			.filter(e -> !e.archived())
			.map(e -> "- " + e.id() + " | " + e.slot() + " | " + e.description() + (e.owned() ? "" : " (wishlist)"))
			.collect(Collectors.joining("\n")) : "";
		String itemRule = r.mode() == StylingMode.WARDROBE
				? "Use ONLY garment ids from the WARDROBE list; suggestion must be null for every item. Do not invent garments."
				: "Except the anchor, items are suggestions: garment_id null and a filled suggestion.";
		String fix = r.previousViolations().isEmpty() ? "" : "Your previous answer broke these rules, fix them:\n"
				+ r.previousViolations().stream().map(v -> "- " + v).collect(Collectors.joining("\n"));
		return template.replace("{{anchorId}}", r.anchorGarmentId().toString())
			.replace("{{anchorSlot}}", anchorSlot)
			.replace("{{anchor}}", anchor)
			.replace("{{mood}}", r.preset().mood())
			.replace("{{paletteHints}}", r.preset().paletteHints())
			.replace("{{gender}}", switch (r.genderMode()) {
				case MALE -> "male model";
				case FEMALE -> "female model";
				case UNISEX -> "unisex lookbook: one male (PRIMARY) and one female (SECONDARY) model";
			})
			.replace("{{mode}}", r.mode().name())
			.replace("{{wardrobe}}", wardrobe)
			.replace("{{notes}}", r.userNotes() == null ? "" : "USER NOTES: " + r.userNotes())
			.replace("{{itemRule}}", itemRule)
			.replace("{{fix}}", fix);
	}

	List<OutfitDraft> parse(String answer, UUID anchorId) {
		JsonNode root = json.readTree(answer);
		List<OutfitDraft> drafts = new ArrayList<>();
		for (JsonNode o : root.required("outfits")) {
			List<OutfitItem> items = new ArrayList<>();
			for (JsonNode i : o.path("items")) {
				Slot slot = Slot.valueOf(i.required("slot").asString());
				String garmentId = i.path("garment_id").isNull() ? null : i.path("garment_id").asString("");
				if (garmentId != null && !garmentId.isBlank()) {
					UUID id = parseUuid(garmentId);
					if (id != null) {
						items.add(OutfitItem.wardrobe(slot, id, id.equals(anchorId)));
						continue;
					}
				}
				JsonNode s = i.path("suggestion");
				if (s.isObject()) {
					items.add(OutfitItem.suggested(slot, new SuggestedItem(s.path("description_ko").asString(),
							s.path("description_en").asString(), s.path("color_name_ko").asString(),
							s.path("hex").asString(null), s.path("material").asString())));
				}
			}
			List<PaletteColor> palette = new ArrayList<>();
			for (JsonNode c : o.path("palette")) {
				String hex = c.path("hex").asString("");
				if (hex.matches("#[0-9A-Fa-f]{6}")) {
					palette.add(new PaletteColor(c.path("name_ko").asString(), c.path("name_en").asString(), hex));
				}
			}
			drafts.add(new OutfitDraft(o.path("position").asInt(), o.path("title_ko").asString(),
					o.path("title_en").asString(), o.path("concept").asString(),
					ModelSlot.valueOf(o.path("model_slot").asString("PRIMARY")), items, palette,
					o.path("rationale").asString()));
		}
		return drafts;
	}

	private static UUID parseUuid(String s) {
		try {
			return UUID.fromString(s.strip());
		}
		catch (IllegalArgumentException e) {
			return null;
		}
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
