package com.aifashion.styling.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.codex.CodexCli;
import com.aifashion.platform.codex.CodexFailure;
import com.aifashion.platform.codex.CodexRequest;
import com.aifashion.platform.codex.CodexResult;
import com.aifashion.platform.id.Ids;
import com.aifashion.platform.money.Money;
import com.aifashion.styling.application.port.ClosetSuggester;
import com.aifashion.styling.application.port.SuggesterException;
import com.aifashion.styling.domain.ClosetLook;
import com.aifashion.styling.domain.OutfitItem;
import com.aifashion.styling.domain.PaletteColor;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.SuggestedItem;
import com.aifashion.styling.domain.WardrobeSnapshot;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Closet looks through the Codex CLI on the ChatGPT plan: the development path. The cloud server will call the
 * OpenAI API through the same port (docs/SERVER-OPTIONS.md §7); the prompt and the parsing stay the same.
 */
@Component
class CodexClosetSuggester implements ClosetSuggester {

	/** v2 adds the day's weather (CL-9). */
	static final String PROMPT_VERSION = "closet-styling-v2";

	private final CodexCli codex;
	private final JsonMapper json;
	private final String model;
	private final Path workRoot;
	private final String template;
	private final String schema;

	CodexClosetSuggester(CodexCli codex, JsonMapper json, @Value("${app.codex.styling-model}") String model,
			@Value("${app.work-dir}") Path workRoot) {
		this.codex = codex;
		this.json = json;
		this.model = model;
		this.workRoot = workRoot;
		this.template = resource("prompts/" + PROMPT_VERSION + ".txt");
		this.schema = resource("prompts/closet-styling.schema.json");
	}

	@Override
	public Result suggest(Request request) {
		String prompt = prompt(request);
		Path dir = workRoot.resolve("closet").resolve(Ids.newId().toString());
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
				Hashes.sha256((PROMPT_VERSION + schema).getBytes(StandardCharsets.UTF_8)), null, result.inputTokens(),
				result.outputTokens(), 0, Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, result.latencyMs());
		try {
			return new Result(parse(result.lastMessage(), request.anchorGarmentId()), attempt);
		}
		catch (RuntimeException e) {
			throw new SuggesterException(FailureKind.TRANSIENT, "CLOSET_UNPARSEABLE", e.getMessage(), attempt);
		}
	}

	String prompt(Request r) {
		String task = switch (r.kind()) {
			case TODAY -> "What to wear TODAY. Exactly %d looks, all group OWNED. Look 1 is the one you recommend most; 2 and 3 are different alternatives (another mood or another color)."
				.formatted(r.kind().owned());
			case PICK -> "One item worth BUYING. Choose ONE item the person does not own (a wishlist garment first, else a described one) that would make the most new outfits with what they own. Exactly %d looks, all group BUY, and every look uses that same item."
				.formatted(r.kind().buy());
			case ON_REQUEST -> "Outfit ideas. Exactly %d looks of group OWNED (positions 1-%d), then exactly %d looks of group BUY (positions %d-%d) that show what buying one or two items would add."
				.formatted(r.kind().owned(), r.kind().owned(), r.kind().buy(), r.kind().owned() + 1, r.kind().owned() + r.kind().buy());
		};
		String anchor = r.anchorGarmentId() == null ? "" : "BUILD EVERY LOOK AROUND garment " + r.anchorGarmentId()
				+ (r.wardrobe().find(r.anchorGarmentId()).map(WardrobeSnapshot.Entry::owned).orElse(true) ? ""
						: " (a wishlist garment: put it in the BUY looks only; the OWNED looks do without it)") + ".";
		String closet = r.wardrobe().entries().stream()
			.filter(e -> !e.archived())
			.map(e -> "- " + e.id() + " | " + e.slot() + " | " + e.description() + (e.owned() ? "" : " (wishlist)"))
			.collect(Collectors.joining("\n"));
		String avoid = r.avoid().isEmpty() ? "" : "DO NOT REPEAT these recent outfits (garment ids worn or recommended in the last days):\n"
				+ r.avoid().stream().map(ids -> "- " + ids.stream().map(UUID::toString).collect(Collectors.joining(", ")))
					.collect(Collectors.joining("\n"));
		String fix = r.previousViolations().isEmpty() ? "" : "Your previous answer broke these rules, fix them:\n"
				+ r.previousViolations().stream().map(v -> "- " + v).collect(Collectors.joining("\n"));
		return template.replace("{{task}}", task)
			.replace("{{season}}", r.season())
			.replace("{{weather}}", r.weather() == null ? "unknown, dress for the season" : r.weather())
			.replace("{{anchor}}", anchor)
			.replace("{{closet}}", closet)
			.replace("{{avoid}}", avoid)
			.replace("{{notes}}", r.userNotes() == null ? "" : "WHAT THE PERSON ASKED FOR: " + r.userNotes())
			.replace("{{fix}}", fix);
	}

	List<ClosetLook> parse(String answer, UUID anchorId) {
		JsonNode root = json.readTree(answer);
		List<ClosetLook> looks = new ArrayList<>();
		for (JsonNode o : root.required("looks")) {
			List<OutfitItem> items = new ArrayList<>();
			for (JsonNode i : o.path("items")) {
				Slot slot = Slot.valueOf(i.required("slot").asString());
				String garmentId = i.path("garment_id").isNull() ? null : i.path("garment_id").asString("");
				UUID id = garmentId == null || garmentId.isBlank() ? null : parseUuid(garmentId);
				if (id != null) {
					items.add(OutfitItem.wardrobe(slot, id, id.equals(anchorId)));
					continue;
				}
				JsonNode s = i.path("suggestion");
				if (s.isObject() && !s.path("description_ko").asString("").isBlank()) {
					items.add(OutfitItem.suggested(slot, new SuggestedItem(s.path("description_ko").asString(),
							s.path("description_en").asString(), s.path("color_name_ko").asString(), s.path("hex").asString(null),
							s.path("material").asString())));
				}
			}
			List<PaletteColor> palette = new ArrayList<>();
			for (JsonNode c : o.path("palette")) {
				String hex = c.path("hex").asString("");
				if (hex.matches("#[0-9A-Fa-f]{6}")) {
					palette.add(new PaletteColor(c.path("name_ko").asString(), "", hex));
				}
			}
			looks.add(new ClosetLook(ClosetLook.Group.valueOf(o.required("group").asString()), o.path("position").asInt(),
					o.path("title_ko").asString(), o.path("why").asString(), o.path("with_this").asString(), palette, items, null));
		}
		return looks;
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
