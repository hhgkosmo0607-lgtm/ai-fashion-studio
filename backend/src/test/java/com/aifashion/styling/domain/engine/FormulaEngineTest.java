package com.aifashion.styling.domain.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.styling.domain.Slot;
import com.aifashion.wardrobe.api.GarmentCategory;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static com.aifashion.styling.domain.engine.EngineFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The textbook test (STYLE-RULES §7, FORMULAS §0): HIGH-consensus outfit formulas turned into garments must pass the
 * bans (≥ 90%) and score at least θ (≥ 70%) in the weather at the middle of their temperature range.
 */
class FormulaEngineTest {

	static final Path FORMULAS = Path.of("../docs/style-rules/formulas/formulas.jsonl");

	record Result(String id, Optional<String> ban, Optional<ScoredOutfit> outfit) {
	}

	@Test
	void highConsensusFormulasPass() throws IOException {
		assumeTrue(Files.exists(FORMULAS), "formulas.jsonl not found from " + Path.of("").toAbsolutePath());
		Map<String, String> hex = xkcd();
		JsonMapper json = JsonMapper.builder().build();
		List<Result> results = new ArrayList<>();
		List<String> skipped = new ArrayList<>();
		for (String line : Files.readAllLines(FORMULAS)) {
			if (line.isBlank()) {
				continue;
			}
			JsonNode f = json.readTree(line);
			// counterexamples ("expected":"BAD") are tested the other way round (STYLE-RULES §3 B, SR-3b)
			// formulas whose sources were checked and show the combination at least once (verify/verdicts.tsv, 2026-11-30)
			String verified = f.path("verified").asString("");
			if (!("CONFIRMED".equals(verified) || "PARTIAL".equals(verified)) || "BAD".equals(f.path("expected").asString())) {
				continue;
			}
			String id = f.path("id").asString();
			List<Candidate> outfit = new ArrayList<>();
			boolean colourMissing = false;
			for (JsonNode item : f.path("items")) {
				if (item.path("optional").asBoolean(false)) {
					continue;
				}
				String colour = hexOf(hex, item.path("color").asString());
				if (colour == null) {
					colourMissing = true;
					break;
				}
				outfit.add(candidate(item, colour));
			}
			if (colourMissing || !complete(outfit)) {
				skipped.add(id);
				continue;
			}
			Context ctx = context(f);
			results.add(new Result(id, ENGINE.banOf(outfit, ctx), ENGINE.score(outfit, ctx)));
		}
		assertThat(results).isNotEmpty();

		double theta = TABLES.w("theta");
		List<String> banned = new ArrayList<>();
		List<String> low = new ArrayList<>();
		for (Result r : results) {
			if (r.ban().isPresent()) {
				banned.add(r.id() + " " + r.ban().get());
			}
			else if (r.outfit().orElseThrow().score() < theta) {
				low.add(r.id() + " " + describe(r.outfit().orElseThrow()));
			}
		}
		double pass = 1.0 - (double) banned.size() / results.size();
		double good = (double) (results.size() - banned.size() - low.size()) / results.size();
		System.out.printf("SR-3 formulas: %d tested, %d skipped (colour not in xkcd or no top+bottom/dress+shoes)%n",
				results.size(), skipped.size());
		System.out.printf("SR-3 formulas: not banned %.1f%%, S >= θ %.1f%%%n", pass * 100, good * 100);
		// Where the scores sit, for tuning θ and the dimension scale
		for (double cut : new double[] { 0.45, 0.50, 0.55, 0.60, 0.65 }) {
			long n = results.stream().filter(r -> r.outfit().map(o -> o.score() >= cut).orElse(false)).count();
			System.out.printf("SR-3 formulas: S >= %.2f %.1f%%%n", cut, 100.0 * n / results.size());
		}
		long floored = results.stream().filter(r -> r.outfit().map(o -> o.score() == 0).orElse(false)).count();
		System.out.printf("SR-3 formulas: dropped by the 0.3 floor %d%n", floored);
		banned.forEach(b -> System.out.println("SR-3 banned: " + b));
		low.forEach(b -> System.out.println("SR-3 low: " + b));
		assertThat(pass).as("not banned %.1f%%; banned: %s", pass * 100, banned).isGreaterThanOrEqualTo(0.90);
		assertThat(good).as("S >= θ %.1f%%; below: %s", good * 100, low).isGreaterThanOrEqualTo(0.70);
	}

	private static String describe(ScoredOutfit o) {
		StringBuilder b = new StringBuilder(String.format("S=%.2f", o.score()));
		o.dimensions().forEach((d, v) -> b.append(String.format(" %s=%.2f", d, v)));
		o.hits().stream().filter(h -> h.points() < 0)
			.forEach(h -> b.append(" ").append(h.ruleId()).append(String.format("(%.1f)", h.points())));
		return b.toString();
	}

	private static boolean complete(List<Candidate> outfit) {
		boolean top = false;
		boolean bottom = false;
		boolean dress = false;
		boolean shoes = false;
		for (Candidate c : outfit) {
			Slot s = c.traits().slot();
			top |= s == Slot.TOP;
			bottom |= s == Slot.BOTTOM;
			dress |= s == Slot.DRESS;
			shoes |= s == Slot.SHOES;
		}
		return shoes && ((top && bottom) || dress);
	}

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
		EngineFixtures.G g = g(category, type).color(new String[] { hex, colour });
		if ("MID_LAYER".equals(slot)) {
			g.slot(Slot.MID_LAYER);
		}
		enumOf(item, "fit", Fit.class).ifPresent(g::fit);
		if (item.path("lengthLevel").isNumber()) {
			g.len(item.path("lengthLevel").asInt());
		}
		enumOf(item, "legShape", LegShape.class).ifPresent(g::leg);
		enumOf(item, "skirtShape", SkirtShape.class).ifPresent(g::skirt);
		enumOf(item, "warmth", Warmth.class).ifPresent(g::warmth);
		return g.build();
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

	/** Weather at the middle of the formula's range; the warm end of the range as the day's maximum. */
	private static Context context(JsonNode f) {
		Occasion occasion;
		try {
			occasion = Occasion.valueOf(f.path("occasion").asString());
		}
		catch (IllegalArgumentException e) {
			occasion = Occasion.DAILY;
		}
		JsonNode t = f.path("temp_c");
		Weather w = null;
		if (t.isArray() && t.size() == 2 && t.get(0).isNumber() && t.get(1).isNumber()) {
			double lo = t.get(0).asDouble();
			double hi = t.get(1).asDouble();
			w = new Weather((lo + hi) / 2, hi, 4, 0, 0);
		}
		return new Context(DAY, 1, w, occasion, List.of(), 0);
	}

	/**
	 * The xkcd colour of the name; for "white or light blue", "black/navy" or "navy (shirt light blue)" the first
	 * colour named. Null when the table does not have it (e.g. "mid-wash denim").
	 */
	private static String hexOf(Map<String, String> hex, String name) {
		String found = hex.get(colourKey(name));
		if (found != null) {
			return found;
		}
		String first = name.split(" or |/|\\(|,")[0];
		return hex.get(colourKey(first));
	}

	private static String colourKey(String name) {
		return name.toLowerCase(Locale.ROOT).trim().replace('-', ' ');
	}

	/** The xkcd colour survey names (the table ColorNames reads), name → hex. */
	private static Map<String, String> xkcd() throws IOException {
		Map<String, String> hex = new HashMap<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(
				FormulaEngineTest.class.getClassLoader().getResourceAsStream("style/xkcd-color-names.txt"),
				StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				if (line.isBlank() || line.startsWith("#")) {
					continue;
				}
				String[] parts = line.split("\t");
				hex.put(colourKey(parts[0]), parts[1].trim().toUpperCase(Locale.ROOT));
			}
		}
		return hex;
	}

}
