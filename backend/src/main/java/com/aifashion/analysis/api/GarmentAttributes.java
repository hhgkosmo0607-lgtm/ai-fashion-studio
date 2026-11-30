package com.aifashion.analysis.api;

import java.util.List;
import java.util.Objects;

import com.aifashion.wardrobe.api.GarmentCategory;

/**
 * What the styling and generation steps know about a garment. Edited and confirmed by the user (S3).
 */
public record GarmentAttributes(GarmentCategory category, String subtype, List<ColorSpec> colors, String material,
		String pattern, String fit, String length, List<String> details, List<String> season, List<String> styleKeywords,
		GarmentShape shape) {

	public GarmentAttributes {
		Objects.requireNonNull(category, "category");
		colors = List.copyOf(colors == null ? List.of() : colors);
		details = List.copyOf(details == null ? List.of() : details);
		season = List.copyOf(season == null ? List.of() : season);
		styleKeywords = List.copyOf(styleKeywords == null ? List.of() : styleKeywords);
		// Analyses saved before the shape existed read back with no shape: unknown, not an error.
		shape = shape == null ? GarmentShape.UNKNOWN : shape.forCategory(category);
	}

	/** Without shape: callers that do not know it yet (older tests, AI-suggested garments). */
	public GarmentAttributes(GarmentCategory category, String subtype, List<ColorSpec> colors, String material,
			String pattern, String fit, String length, List<String> details, List<String> season,
			List<String> styleKeywords) {
		this(category, subtype, colors, material, pattern, fit, length, details, season, styleKeywords, null);
	}

	public ColorSpec primaryColor() {
		return colors.stream().filter(c -> "PRIMARY".equals(c.role())).findFirst()
			.orElse(colors.isEmpty() ? null : colors.getFirst());
	}

}
