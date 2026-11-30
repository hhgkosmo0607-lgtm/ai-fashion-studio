package com.aifashion.styling.domain.engine.buy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.api.GarmentShape;
import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.styling.domain.engine.Candidate;
import com.aifashion.styling.domain.traits.GarmentTraits;
import com.aifashion.styling.domain.traits.TraitTables;
import com.aifashion.wardrobe.api.GarmentCategory;

/**
 * One row of style/buy-templates.csv (SR-6): a garment the formulas use often, described as the analysis would
 * describe it, so the engine can score it like a garment the user owns.
 *
 * @param subtype English sub-type, the same words the analysis writes
 * @param formulaCount how often the formulas name it; breaks ties between candidates of equal value
 */
public record BuyTemplate(GarmentCategory category, String subtype, String nameKo, String colorKo, String hex, Fit fit,
		Integer lengthLevel, LegShape legShape, Warmth warmth, int formulaCount) {

	public BuyTemplate {
		Objects.requireNonNull(category, "category");
		Objects.requireNonNull(subtype, "subtype");
		Objects.requireNonNull(nameKo, "nameKo");
	}

	public GarmentAttributes attributes() {
		GarmentShape shape = new GarmentShape(fit, lengthLevel, legShape, null, null, warmth, null, null, null, null,
				null, null, null);
		return new GarmentAttributes(category, subtype, List.of(new ColorSpec(colorKo, null, hex, "PRIMARY")), null,
				null, null, null, List.of(), List.of(), List.of(), shape);
	}

	/**
	 * The template as an engine garment. Its id is derived from the row, so the same template is the same garment on
	 * every run (the seeded tie order depends on ids).
	 */
	public BuyCandidate candidate(TraitTables tables) {
		UUID id = UUID.nameUUIDFromBytes(("buy-template:" + category + ":" + subtype + ":" + hex)
			.getBytes(StandardCharsets.UTF_8));
		GarmentTraits traits = GarmentTraits.of(category, attributes(), tables);
		// the kind rules (blazer, boots …) read words from the name, as for the user's garments
		Candidate garment = new Candidate(id, traits, nameKo + " " + subtype, null);
		return new BuyCandidate(garment, BuyCandidate.kindWord(subtype), false, formulaCount);
	}

}
