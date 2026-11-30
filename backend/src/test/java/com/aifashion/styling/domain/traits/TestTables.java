package com.aifashion.styling.domain.traits;

import java.util.List;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.api.GarmentShape;
import com.aifashion.styling.application.StyleTables;
import com.aifashion.wardrobe.api.GarmentCategory;

/** The real style tables, read once (plain classpath reading, no Spring context), and garment builders. */
public final class TestTables {

	public static final TraitTables TABLES = new StyleTables().traitTables();

	private TestTables() {
	}

	public static GarmentAttributes garment(GarmentCategory category, String subtype) {
		return new GarmentAttributes(category, subtype, List.of(), null, null, null, null, List.of(), List.of(),
				List.of());
	}

	public static GarmentAttributes garment(GarmentCategory category, String subtype, String material, String pattern,
			String fit, String length, List<String> details, List<ColorSpec> colors, GarmentShape shape) {
		return new GarmentAttributes(category, subtype, colors, material, pattern, fit, length, details, List.of(),
				List.of(), shape);
	}

}
