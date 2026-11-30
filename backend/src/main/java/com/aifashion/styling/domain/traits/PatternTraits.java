package com.aifashion.styling.domain.traits;

import com.aifashion.analysis.api.GarmentShape.PatternScale;

/**
 * Pattern from style/patterns.csv (formality-texture-pattern.md T4).
 *
 * @param scale null for a solid, or when neither the shape nor the text says
 * @param loudness 0 solid / texture weave … 3 loud (animal, camo, big graphic)
 * @param direction stripe direction, null when not a stripe or not said
 */
public record PatternTraits(Type type, Traced<PatternScale> scale, int loudness, Direction direction) {

	public enum Type {
		SOLID, TEXTURE_WEAVE, STRIPE, CHECK, DOT, FLORAL, PAISLEY, GEOMETRIC, ANIMAL, CAMO, GRAPHIC, NOVELTY, TIE_DYE,
		ARGYLE, COLOR_BLOCK
	}

	public enum Direction { H, V }

	/** One row of the table, before the garment's own scale is applied. */
	public record Row(Type type, PatternScale scale, int loudness, Direction direction) {
	}

	public static final Row SOLID = new Row(Type.SOLID, null, 0, null);

}
