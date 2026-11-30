package com.aifashion.styling.domain.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.Heel;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.styling.domain.Slot;
import com.aifashion.wardrobe.api.GarmentCategory;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static com.aifashion.styling.domain.engine.EngineFixtures.*;
import static com.aifashion.styling.domain.engine.FormulaEngineTest.FORMULAS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The counterexample test (STYLE-RULES §3 B, SR-3b): bad outfits ("expected":"BAD", consensus HIGH or MEDIUM) turned
 * into garments must be banned or score under θ (≥ 80%). Counted are the cases whose "breaks" names a rule the engine
 * has; a case that only says NEW counts when SR-3b added a rule for it (B1–B10, H13–H15, the ids in STYLE-RULES §3 B).
 */
class CounterexampleTest {

	/** NEW cases with a rule in the engine since SR-3b; the second line since SR-10 (L1–L9). */
	private static final Set<String> NEW_COVERED = Set.of("F-BAD-4", "F-BAD-13", "F-BAD-28", "F-BAD-31", "F-BAD-38",
			"F-BAD-42", "F-BAD-47", "F-BAD-51", "F-BAD-19", "F-BAD-53", "F-BAD-55", "F-BAD-58", "F-BAD-60",
			"F-BAD-43", "F-BAD-44", "F-BAD-45", "F-BAD-46", "F-BAD-48", "F-BAD-49", "F-BAD-50", "F-BAD-54");

	/**
	 * SR-10 guesses for attributes the cases' words imply but do not set (the work unit: guessed from type and colour).
	 * Men's dress shoes and canvas sneakers have no heel to lift a long hem, so they count as flat like flats (F-BAD-49,
	 * F-BAD-37 "바닥 기장"). The rest comes from
	 * {@link #split}: socks written into the shoes ("oxford + white athletic socks", colour "black/white") become their
	 * own accessory in the second colour, and "rings + chain + bracelets" become one accessory each.
	 */
	private static final List<String> FLAT_SHOES = List.of("flats", "derby", "oxford", "loafer",
			"canvas sneakers");

	/**
	 * Colour words of the cases the xkcd survey lacks, and pattern-only names, as the colour a reader would picture.
	 * Only so the case can be tested; the pattern itself is read from the same words.
	 */
	private static final Map<String, String> ALIASES = Map.of("neon", "neon green", "nude", "beige", "oatmeal",
			"beige", "gingham", "light blue", "paisley", "burgundy", "windowpane check", "grey", "houndstooth", "grey",
			"multicolor check", "red");

	record Result(String id, Optional<String> ban, Optional<ScoredOutfit> outfit) {
	}

	@Test
	void badOutfitsAreBannedOrScoreBelowTheta() throws IOException {
		assumeTrue(Files.exists(FORMULAS), "formulas.jsonl not found");
		Map<String, String> hex = xkcd();
		JsonMapper json = JsonMapper.builder().build();
		List<Result> results = new ArrayList<>();
		List<String> skipped = new ArrayList<>();
		for (String line : Files.readAllLines(FORMULAS)) {
			if (line.isBlank()) {
				continue;
			}
			JsonNode f = json.readTree(line);
			String consensus = f.path("consensus").asString();
			if (!"BAD".equals(f.path("expected").asString())
					|| !("HIGH".equals(consensus) || "MEDIUM".equals(consensus))) {
				continue;
			}
			String id = f.path("id").asString();
			boolean known = false;
			for (JsonNode b : f.path("breaks")) {
				known |= !"NEW".equals(b.asString());
			}
			if (!known && !NEW_COVERED.contains(id)) {
				continue;
			}
			List<Candidate> outfit = new ArrayList<>();
			boolean colourMissing = false;
			List<JsonNode> items = new ArrayList<>();
			for (JsonNode item : f.path("items")) {
				if (!item.path("optional").asBoolean(false)) {
					items.addAll(split(item));
				}
			}
			for (JsonNode item : items) {
				String colour = hexOf(hex, item.path("color").asString());
				if (colour == null) {
					colourMissing = true;
					break;
				}
				outfit.add(candidate(item, colour));
			}
			if (colourMissing) {
				skipped.add(id);
				continue;
			}
			Context ctx = context(f);
			results.add(new Result(id, ENGINE.banOf(outfit, ctx), ENGINE.score(outfit, ctx)));
		}
		assertThat(results).isNotEmpty();

		double theta = TABLES.w("theta");
		List<String> missed = new ArrayList<>();
		for (Result r : results) {
			if (r.ban().isPresent()) {
				System.out.println("SR-3b caught: " + r.id() + " " + r.ban().get());
			}
			else if (r.outfit().orElseThrow().score() < theta) {
				System.out.println("SR-3b caught: " + r.id() + " " + describe(r.outfit().orElseThrow()));
			}
			else {
				missed.add(r.id() + " " + describe(r.outfit().orElseThrow()));
			}
		}
		double caught = 1.0 - (double) missed.size() / results.size();
		System.out.printf("SR-3b counterexamples: %d tested, %d skipped %s, caught %.1f%%%n", results.size(),
				skipped.size(), skipped, caught * 100);
		missed.forEach(m -> System.out.println("SR-3b missed: " + m));
		assertThat(caught).as("caught %.1f%%; missed: %s", caught * 100, missed).isGreaterThanOrEqualTo(0.80);
	}

	private static String describe(ScoredOutfit o) {
		StringBuilder b = new StringBuilder(String.format("S=%.2f", o.score()));
		o.dimensions().forEach((d, v) -> b.append(String.format(" %s=%.2f", d, v)));
		o.hits().forEach(h -> b.append(" ").append(h.ruleId()).append(String.format("(%.1f)", h.points())));
		return b.toString();
	}

	/**
	 * Like FormulaEngineTest's, with the case's words also as material and pattern text (linen jacket, suede loafers,
	 * navy pinstripe, graphic tee: what the analysis would write) and "tuck":"NONE" as a top worn out.
	 */
	private static Candidate candidate(JsonNode item, String hex) {
		String slot = item.path("slot").asString();
		GarmentCategory category = switch (slot) {
			case "OUTER" -> GarmentCategory.OUTER;
			case "TOP", "MID_LAYER" -> GarmentCategory.TOP;
			case "BOTTOM" -> GarmentCategory.BOTTOM;
			case "DRESS" -> GarmentCategory.DRESS;
			case "SHOES" -> GarmentCategory.SHOES;
			case "BAG" -> GarmentCategory.BAG;
			default -> GarmentCategory.ACCESSORY;
		};
		String type = item.path("type").asString();
		String colour = item.path("color").asString();
		EngineFixtures.G g = g(category, type).color(new String[] { hex, colour })
			.material(type)
			.pattern(colour + " " + type);
		if ("MID_LAYER".equals(slot)) {
			g.slot(Slot.MID_LAYER);
		}
		if ("NONE".equals(item.path("tuck").asString())) {
			g.untuckable();
		}
		enumOf(item, "fit", Fit.class).ifPresent(g::fit);
		if (item.path("lengthLevel").isNumber()) {
			g.len(item.path("lengthLevel").asInt());
		}
		enumOf(item, "legShape", LegShape.class).ifPresent(g::leg);
		enumOf(item, "skirtShape", SkirtShape.class).ifPresent(g::skirt);
		enumOf(item, "warmth", Warmth.class).ifPresent(g::warmth);
		if (category == GarmentCategory.SHOES && FLAT_SHOES.stream().anyMatch(type::contains)) {
			g.heel(Heel.FLAT);
		}
		return g.build();
	}

	/** The pieces one case item stands for (see {@link #FLAT_SHOES}). */
	private static List<JsonNode> split(JsonNode item) {
		String slot = item.path("slot").asString();
		String type = item.path("type").asString();
		String[] colours = item.path("color").asString().split("/");
		if ("SHOES".equals(slot) && type.contains("sock")) {
			String[] parts = type.split(" \\+ | with ", 2);
			ObjectNode shoe = ((ObjectNode) item.deepCopy()).put("type", parts[0].trim()).put("color", colours[0].trim());
			ObjectNode socks = ((ObjectNode) item.deepCopy()).put("slot", "ACCESSORY")
				.put("type", parts[1].trim())
				.put("color", colours.length > 1 ? colours[1].trim() : "white");
			return List.of(shoe, socks);
		}
		if ("ACCESSORY".equals(slot) && type.contains(" + ")) {
			List<JsonNode> pieces = new ArrayList<>();
			for (String part : type.split(" \\+ ")) {
				pieces.add(((ObjectNode) item.deepCopy()).put("type", part.trim()));
			}
			return pieces;
		}
		return List.of(item);
	}

	private static <E extends Enum<E>> Optional<E> enumOf(JsonNode item, String field, Class<E> type) {
		JsonNode v = item.path(field);
		if (!v.isString()) {
			return Optional.empty();
		}
		try {
			return Optional.of(Enum.valueOf(type, v.asString()));
		}
		catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	/** FormulaEngineTest's weather, plus "rain" as a 70% chance and "event" as the occasion. */
	private static Context context(JsonNode f) {
		Occasion occasion;
		String event = f.path("event").asString("");
		if ("INTERVIEW".equals(event)) {
			occasion = Occasion.OFFICE_BUSINESS;
		}
		else if ("FUNERAL".equals(event)) {
			occasion = Occasion.FUNERAL;
		}
		else {
			try {
				occasion = Occasion.valueOf(f.path("occasion").asString());
			}
			catch (IllegalArgumentException e) {
				occasion = Occasion.DAILY;
			}
		}
		int rain = f.path("rain").asBoolean(false) ? 70 : 0;
		JsonNode t = f.path("temp_c");
		Weather w = null;
		if (t.isArray() && t.size() == 2 && t.get(0).isNumber() && t.get(1).isNumber()) {
			double lo = t.get(0).asDouble();
			double hi = t.get(1).asDouble();
			w = new Weather((lo + hi) / 2, hi, 4, rain, 0);
		}
		return new Context(DAY, 1, w, occasion, List.of(), 0);
	}

	/**
	 * The xkcd colour of the name: the whole name, the first of "a or b" / "a/b" / "a (b)", then the longest run of
	 * its words the survey knows ("large red tartan" → red, "very dark navy" → dark navy).
	 */
	private static String hexOf(Map<String, String> hex, String name) {
		String key = key(name);
		String alias = ALIASES.get(key);
		if (alias != null) {
			return hex.get(alias);
		}
		String found = hex.get(key);
		if (found != null) {
			return found;
		}
		String[] words = key(name.split(" or |/|\\(|,")[0]).split("\\s+");
		for (int n = words.length; n >= 1; n--) {
			for (int i = 0; i + n <= words.length; i++) {
				String run = String.join(" ", java.util.Arrays.copyOfRange(words, i, i + n));
				found = hex.get(run);
				if (found == null && ALIASES.containsKey(run)) {
					found = hex.get(ALIASES.get(run));
				}
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	private static String key(String name) {
		return name.toLowerCase(Locale.ROOT).trim().replace('-', ' ');
	}

	private static Map<String, String> xkcd() throws IOException {
		Map<String, String> hex = new HashMap<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(
				CounterexampleTest.class.getClassLoader().getResourceAsStream("style/xkcd-color-names.txt"),
				StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				if (line.isBlank() || line.startsWith("#")) {
					continue;
				}
				String[] parts = line.split("\t");
				hex.put(key(parts[0]), parts[1].trim().toUpperCase(Locale.ROOT));
			}
		}
		return hex;
	}

}
