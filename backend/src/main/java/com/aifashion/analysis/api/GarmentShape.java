package com.aifashion.analysis.api;

import java.util.EnumSet;
import java.util.Set;

import com.aifashion.wardrobe.api.GarmentCategory;

import static com.aifashion.wardrobe.api.GarmentCategory.ACCESSORY;
import static com.aifashion.wardrobe.api.GarmentCategory.BAG;
import static com.aifashion.wardrobe.api.GarmentCategory.BOTTOM;
import static com.aifashion.wardrobe.api.GarmentCategory.DRESS;
import static com.aifashion.wardrobe.api.GarmentCategory.OUTER;
import static com.aifashion.wardrobe.api.GarmentCategory.SHOES;
import static com.aifashion.wardrobe.api.GarmentCategory.TOP;

/**
 * Fixed-value shape attributes the style rules compute with (STYLE-RULES §2.1). Every field may be null, meaning
 * unknown: the rules never reject an outfit over a value they do not know.
 *
 * @param lengthLevel hem position on the body, 1 (under the chest) to 12 (floor), STYLE-RULES §2.3
 * @param metal colour of the visible hardware (buttons, zips, buckles, chains), SR-9
 * @param deepNeck a deep V or scoop neck, SR-9
 */
public record GarmentShape(Fit fit, Integer lengthLevel, LegShape legShape, SkirtShape skirtShape, Rise rise,
		Warmth warmth, Neckline neckline, Boolean openFront, Waterproof waterproof, PatternScale patternScale,
		ShoeBulk shoeBulk, Boolean distressed, Boolean bigLogo, Metal metal, Heel heel, Shaft shaft, Boolean deepNeck,
		Sheen sheen, Texture texture) {

	public static final GarmentShape UNKNOWN = new GarmentShape(null, null, null, null, null, null, null, null, null,
			null, null, null, null);

	/** The SR-1 fields with the SR-9 ones unknown, so shapes the engine builds itself (buy templates) stay as they were. */
	public GarmentShape(Fit fit, Integer lengthLevel, LegShape legShape, SkirtShape skirtShape, Rise rise,
			Warmth warmth, Neckline neckline, Boolean openFront, Waterproof waterproof, PatternScale patternScale,
			ShoeBulk shoeBulk, Boolean distressed, Boolean bigLogo) {
		this(fit, lengthLevel, legShape, skirtShape, rise, warmth, neckline, openFront, waterproof, patternScale,
				shoeBulk, distressed, bigLogo, null, null, null, null, null, null);
	}

	private static final Set<GarmentCategory> CLOTHES = EnumSet.of(OUTER, TOP, BOTTOM, DRESS);

	public enum Fit { SLIM, REGULAR, RELAXED, OVERSIZED }

	public enum LegShape { SKINNY, SLIM, TAPERED, STRAIGHT, BOOTCUT, FLARE, WIDE, BAGGY }

	public enum SkirtShape { PENCIL, STRAIGHT, A_LINE, PLEATED, FLARE, TIERED }

	public enum Rise { LOW, MID, HIGH }

	public enum Warmth { THIN, MEDIUM, THICK }

	public enum Neckline { CREW, V, SCOOP, BOAT, SQUARE, COLLARED, MOCK, TURTLE, HENLEY, HOODED, OFF_SHOULDER, HALTER }

	public enum Waterproof { NONE, WATER_RESISTANT, WATERPROOF }

	public enum PatternScale { NONE, MICRO, SMALL, MEDIUM, LARGE }

	public enum ShoeBulk { SLEEK, MEDIUM, CHUNKY }

	public enum Metal { NONE, SILVER, GOLD, ROSE_GOLD, GUNMETAL, MIXED }

	/** LOW is up to 5 cm. */
	public enum Heel { FLAT, LOW, HIGH }

	public enum Shaft { LOW, ANKLE, MID_CALF, KNEE, OVER_KNEE }

	/** HIGH: satin, metallic, patent, glossy nylon. */
	public enum Sheen { MATTE, SOFT, HIGH }

	public enum Texture { SMOOTH, BRUSHED, ROUGH, NAPPED, RIBBED, FUZZY, QUILTED, PILE, KNIT }

	/** A copy without the fields that do not apply to this kind of garment, and with an out-of-range length dropped. */
	public GarmentShape forCategory(GarmentCategory c) {
		boolean bottom = c == BOTTOM;
		// Trousers and skirts are both BOTTOM; when both shapes come, keep trousers, which are far more common.
		boolean keepSkirt = c == DRESS || (bottom && legShape == null);
		return new GarmentShape(
				in(c, OUTER, TOP, DRESS) ? fit : null,
				CLOTHES.contains(c) && lengthLevel != null && lengthLevel >= 1 && lengthLevel <= 12 ? lengthLevel : null,
				bottom ? legShape : null,
				keepSkirt ? skirtShape : null,
				bottom ? rise : null,
				CLOTHES.contains(c) ? warmth : null,
				in(c, TOP, DRESS) ? neckline : null,
				in(c, OUTER, TOP) ? openFront : null,
				in(c, OUTER, SHOES) ? waterproof : null,
				c != BAG && c != SHOES ? patternScale : null,
				c == SHOES ? shoeBulk : null,
				CLOTHES.contains(c) ? distressed : null,
				bigLogo,
				in(c, BAG, ACCESSORY, SHOES, OUTER) ? metal : null,
				c == SHOES ? heel : null,
				c == SHOES ? shaft : null,
				in(c, TOP, DRESS) ? deepNeck : null,
				sheen,
				CLOTHES.contains(c) ? texture : null);
	}

	private static boolean in(GarmentCategory c, GarmentCategory... allowed) {
		for (GarmentCategory a : allowed) {
			if (a == c) {
				return true;
			}
		}
		return false;
	}

}
