package com.aifashion.styling.domain.engine;

import java.util.Set;
import java.util.UUID;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.traits.MaterialTraits.Season;
import com.aifashion.styling.domain.traits.MaterialTraits.Texture;
import com.aifashion.styling.domain.traits.Traced;
import com.aifashion.styling.domain.traits.color.ColorClass;
import com.aifashion.styling.domain.traits.color.Neutral;

import static com.aifashion.styling.domain.engine.Look.lv;
import static com.aifashion.styling.domain.engine.Look.sure;
import static com.aifashion.styling.domain.engine.Look.sureWarmth;

/**
 * STYLE-RULES §3 H2–H10, H12 and H13–H15 (H1 is Look.of, H11 needs the whole day's list and sits in the engine). A ban needs a
 * READ or INFERRED value: an unknown or DEFAULT value never rejects an outfit (SIL-42, WX-35).
 */
final class Bans {

	private Bans() {
	}

	/** Step ①: weather bans that one garment fails on its own; null when it may be worn. */
	static String item(Candidate c, Context ctx, EngineTables t) {
		if (ctx.weather() == null) {
			return null;
		}
		double temp = ctx.designTempC();
		double max = ctx.weather().maxApparentC();
		Slot slot = c.traits().slot();
		boolean clothes = slot == Slot.OUTER || slot == Slot.TOP || slot == Slot.MID_LAYER || slot == Slot.BOTTOM
				|| slot == Slot.DRESS;
		if (slot == Slot.OUTER && sureWarmth(c, Warmth.THICK)
				&& (temp >= t.w("H3.thickOuterDesign") || max >= t.w("H3.thickOuterMax"))) {
			return "H3";
		}
		// Heat: thick pieces and winter-only fabrics (fleece, shearling, down, 기모 are W_ONLY in materials.csv).
		if (clothes && max >= t.w("H3.heatMax")
				&& (sureWarmth(c, Warmth.THICK) || c.traits().material().season() == Season.W_ONLY)) {
			return "H3";
		}
		if (clothes && max < t.w("H4.linenMax") && c.traits().material().season() == Season.SS_ONLY) {
			return "H4";
		}
		if (shortHem(c, t) && max < t.w("H4.shortsCoveredMin")) {
			return "H4";
		}
		if (slot == Slot.SHOES && ctx.weather().rainChance() >= t.w("H5.rain")
				&& c.traits().material().texture() == Texture.NAPPED) {
			return "H5";
		}
		// H13 open shoes in the cold (B6, WX-30)
		if (slot == Slot.SHOES && temp <= t.w("H13.openShoes") && Kinds.is(c, Kinds.OPEN_SHOES)) {
			return "H13";
		}
		return null;
	}

	/**
	 * Every ban of one outfit; null when it passes.
	 *
	 * @param layerAlternative the wardrobe holds a wearable outer or middle layer (H6 bans only when there is one)
	 */
	static String look(Look look, Context ctx, EngineTables t, boolean layerAlternative, Set<Set<UUID>> vetoed) {
		for (Candidate c : look.items) {
			String item = item(c, ctx, t);
			if (item != null) {
				return item;
			}
		}
		return combination(look, ctx, t, layerAlternative, vetoed);
	}

	/** The bans of the combination only, for garments already through {@link #item}. */
	static String combination(Look look, Context ctx, EngineTables t, boolean layerAlternative,
			Set<Set<UUID>> vetoed) {
		if (ctx.weather() != null) {
			String w = weather(look, ctx, t, layerAlternative);
			if (w != null) {
				return w;
			}
		}

		// H7 outer two fit steps narrower than what is under it
		Fit outerFit = sureFit(look.outer);
		Integer inner = null;
		for (Candidate c : look.inners()) {
			Fit f = sureFit(c);
			if (f != null) {
				inner = inner == null ? f.ordinal() : Math.max(inner, f.ordinal());
			}
		}
		if (outerFit != null && inner != null && inner - outerFit.ordinal() >= t.w("H7.fitGap")) {
			return "H7";
		}

		// H8 an untucked shirt hanging under a tailored jacket (a tuckable shirt is tucked instead, ShapeRules)
		if (shirtPeeks(look, t) && !look.top.traits().tuckable()) {
			return "H8";
		}

		// H9 formality gap of 3 or more, unless one clean shoe or outer makes it (high-low) and the rest stay close
		FormalityRules.Spread s = look.spread();
		if (s.all() >= t.w("H9.gap") && !(s.highLow() && s.rest() <= t.w("H9.exceptionGap"))) {
			return "H9";
		}

		// H10 four or more patterns
		if (ColorRules.patterned(look).size() >= t.w("H10.patterns")) {
			return "H10";
		}

		// H14 a wedding guest in white (OCC-02, COL-38)
		if (ctx.occasion() == Occasion.WEDDING_GUEST && whiteShare(look, t) >= t.w("H14.white")) {
			return "H14";
		}

		// H15 a funeral: colour, a loud pattern, shorts or slippers (OCC-04)
		if (ctx.occasion() == Occasion.FUNERAL && mourningBreak(look, t)) {
			return "H15";
		}

		// H12 a combination the user vetoed
		if (vetoed.isEmpty()) {
			return null;
		}
		Set<UUID> ids = look.coreIds();
		if (look.scarf != null) {
			ids.add(look.scarf.id());
		}
		for (Set<UUID> v : vetoed) {
			if (!v.isEmpty() && ids.containsAll(v)) {
				return "H12";
			}
		}
		return null;
	}

	private static String weather(Look look, Context ctx, EngineTables t, boolean layerAlternative) {
		double temp = ctx.designTempC();
		double max = ctx.weather().maxApparentC();

		// H2 outer needed in the cold; at 9–11 °C a thick top or middle layer will do (FORMULAS §3)
		if (temp <= t.w("H2.thickMax")) {
			if (look.outer == null || (sure(look.outer.traits().warmth()) && !sureWarmth(look.outer, Warmth.THICK))) {
				return "H2";
			}
		}
		else if (temp <= t.w("H2.outerMax")) {
			if (look.outer == null || sureWarmth(look.outer, Warmth.THIN)) {
				return "H2";
			}
		}
		else if (temp <= t.w("H2.layerMax") && look.outer == null) {
			boolean allKnownThin = true;
			for (Candidate c : look.inners()) {
				Traced<Warmth> w = c.traits().warmth();
				if (!sure(w) || w.value() == Warmth.THICK) {
					allKnownThin = false;
				}
			}
			if (allKnownThin) {
				return "H2";
			}
		}

		// H4 shorts and minis below 20 °C, unless tights or knee boots cover the legs (down to 9 °C)
		Candidate lower = look.bottom != null ? look.bottom : look.dress;
		if (shortHem(lower, t) && max < t.w("H4.shortsMax")) {
			boolean covered = Kinds.is(lower, Kinds.TIGHTS) || Kinds.is(look.shoes, Kinds.KNEE_BOOTS);
			if (!covered || max < t.w("H4.shortsCoveredMin")) {
				return "H4";
			}
		}
		// H4 short sleeves as the outermost layer when it is cool
		Candidate outermost = look.outer != null ? look.outer
				: look.mid != null ? look.mid : look.top != null ? look.top : look.dress;
		if (temp <= t.w("H4.shortSleeveDesign") && Kinds.is(outermost, Kinds.SHORT_SLEEVE)) {
			return "H4";
		}

		// H6 a big swing with nothing to take off, when the wardrobe has something
		if (ctx.weather().swingC() >= t.w("H6.swing") && layerAlternative && !look.removableLayer()) {
			return "H6";
		}
		return null;
	}

	/** H8 situation: a shirt under a tailored jacket whose hem sits at least one level below the jacket's. */
	static boolean shirtPeeks(Look look, EngineTables t) {
		if (look.outer == null || look.top == null || !Kinds.is(look.outer, Kinds.TAILORED) || !Kinds.shirt(look.top)) {
			return false;
		}
		if (!sure(look.outer.traits().lengthLevel()) || !sure(look.top.traits().lengthLevel())) {
			return false;
		}
		return lv(look.top) - lv(look.outer) >= t.w("H8.peek");
	}

	/** Share of the visible area in white, ivory or cream (the colour table files all three as WHITE). */
	private static double whiteShare(Look look, EngineTables t) {
		double white = 0;
		for (Palette.Spot s : new Palette(look, t).spots) {
			if (s.color().neutral() == Neutral.WHITE) {
				white += s.area();
			}
		}
		return white;
	}

	/**
	 * Black, charcoal and dark navy only: any chromatic colour over the minimum area breaks it (achromatic and the
	 * fashion neutrals are not chromatic), as do a loud pattern, READ-short shorts and slippers.
	 */
	private static boolean mourningBreak(Look look, EngineTables t) {
		for (Palette.Spot s : new Palette(look, t).spots) {
			if (s.color().colorClass() == ColorClass.CHROMATIC && s.area() >= t.w("color.minArea")) {
				return true;
			}
		}
		for (Candidate c : look.items) {
			if (TextileRules.loud(c.traits().pattern())) {
				return true;
			}
		}
		Candidate shorts = look.bottom;
		return (shorts != null && !shorts.traits().skirtShape().known() && shortHem(shorts, t))
				|| Kinds.is(look.shoes, Kinds.SLIPPERS);
	}

	private static boolean shortHem(Candidate c, EngineTables t) {
		if (c == null || (c.traits().slot() != Slot.BOTTOM && c.traits().slot() != Slot.DRESS)) {
			return false;
		}
		return sure(c.traits().lengthLevel()) && lv(c) <= t.w("H4.shortLength");
	}

	private static Fit sureFit(Candidate c) {
		return c != null && sure(c.traits().fit()) ? c.traits().fit().value() : null;
	}

}
