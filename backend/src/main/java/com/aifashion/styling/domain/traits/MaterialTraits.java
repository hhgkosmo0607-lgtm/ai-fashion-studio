package com.aifashion.styling.domain.traits;

/**
 * Fabric properties from style/materials.csv (formality-texture-pattern.md T3).
 *
 * @param weight 1 (chiffon) – 5 (down), null when unknown
 * @param texture null when unknown; KNIT comes only from the photo (SR-9 texture), materials.csv has none
 * @param sheen 0 matte – 3 satin/metallic
 * @param season null when unknown
 * @param cloFactor multiplier on the kind's clo (weather.md Table 1 notes)
 * @param technical synthetic performance fabric (TEX-08, TEX-11)
 */
public record MaterialTraits(Double weight, Texture texture, int sheen, Season season, double cloFactor,
		boolean technical) {

	public enum Texture { SMOOTH, BRUSHED, ROUGH, NAPPED, RIBBED, FUZZY, QUILTED, PILE, TWILL, TEXTURED, KNIT }

	/** When the fabric belongs: SS_ONLY and AW_ONLY / W_ONLY clash (T1 rule), the rest only lean. */
	public enum Season { ALL, SS, SS_ONLY, AW, AW_ONLY, W_ONLY, EVENING }

	public static final MaterialTraits UNKNOWN = new MaterialTraits(null, null, 0, null, 1.0, false);

}
