package com.aifashion.styling.domain.traits;

import java.util.Objects;

import com.aifashion.styling.domain.traits.color.ColorClassTable;
import com.aifashion.styling.domain.traits.color.ColorNames;

/**
 * Every table GarmentTraits reads. The numbers live in backend/src/main/resources/style/*.csv (STYLE-RULES §0: one
 * place to tune); the application layer reads the files and builds this, so the domain never touches resources.
 */
public record TraitTables(ColorClassTable colorClasses, ColorNames colorNames, WarmthTable warmth,
		FormalityTable formality, Keywords<MaterialTraits> materials, Keywords<PatternTraits.Row> patterns,
		Keywords<StyleFamily> styleFamilies, ShapeWords shapeWords) {

	public TraitTables {
		Objects.requireNonNull(colorClasses, "colorClasses");
		Objects.requireNonNull(colorNames, "colorNames");
		Objects.requireNonNull(warmth, "warmth");
		Objects.requireNonNull(formality, "formality");
		Objects.requireNonNull(materials, "materials");
		Objects.requireNonNull(patterns, "patterns");
		Objects.requireNonNull(styleFamilies, "styleFamilies");
		Objects.requireNonNull(shapeWords, "shapeWords");
	}

}
