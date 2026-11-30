package com.aifashion.styling.domain.traits;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.aifashion.wardrobe.api.GarmentCategory;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The outfit formulas the engine will be judged against (docs/style-rules/formulas) name their garments in English.
 * At least 85% of the garment types in HIGH-consensus formulas must hit a formality keyword, not the slot default.
 */
class FormulaCoverageTest {

	static final Path FORMULAS = Path.of("../docs/style-rules/formulas/formulas.jsonl");

	@Test
	void highConsensusTypesHitFormalityKeywords() throws IOException {
		assumeTrue(Files.exists(FORMULAS), "formulas.jsonl not found from " + Path.of("").toAbsolutePath());
		JsonMapper json = JsonMapper.builder().build();
		Set<String> types = new LinkedHashSet<>();
		for (String line : Files.readAllLines(FORMULAS)) {
			if (line.isBlank()) {
				continue;
			}
			JsonNode formula = json.readTree(line);
			// formulas whose sources were checked and show the combination at least once (verify/verdicts.tsv, 2026-11-30)
			String verified = formula.path("verified").asString("");
			if (!("CONFIRMED".equals(verified) || "PARTIAL".equals(verified)) || "BAD".equals(formula.path("expected").asString())) {
				continue;
			}
			for (JsonNode item : formula.path("items")) {
				types.add(item.path("slot").asString() + "|" + item.path("type").asString());
			}
		}
		assertThat(types).isNotEmpty();

		List<String> missed = new ArrayList<>();
		for (String t : types) {
			String[] parts = t.split("\\|", 2);
			GarmentCategory category = category(parts[0]);
			Formality f = Formality.of(category, TestTables.garment(category, parts[1]), false, false,
					false, TestTables.TABLES.formality());
			if (f.source() == Provenance.DEFAULT) {
				missed.add(t);
			}
		}
		double hit = 1.0 - (double) missed.size() / types.size();
		assertThat(hit).as("hit %.1f%% of %d types; missed: %s", hit * 100, types.size(), missed)
			.isGreaterThanOrEqualTo(0.85);
	}

	/** Formula slots are the research slots; the wardrobe has fewer categories. */
	static GarmentCategory category(String slot) {
		return switch (slot) {
			case "OUTER" -> GarmentCategory.OUTER;
			case "TOP", "MID_LAYER" -> GarmentCategory.TOP;
			case "BOTTOM" -> GarmentCategory.BOTTOM;
			case "DRESS" -> GarmentCategory.DRESS;
			case "SHOES" -> GarmentCategory.SHOES;
			case "BAG" -> GarmentCategory.BAG;
			default -> GarmentCategory.ACCESSORY;
		};
	}

}
