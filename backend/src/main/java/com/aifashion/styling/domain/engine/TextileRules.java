package com.aifashion.styling.domain.engine;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.aifashion.analysis.api.GarmentShape.PatternScale;
import com.aifashion.styling.domain.traits.MaterialTraits.Season;
import com.aifashion.styling.domain.traits.MaterialTraits.Texture;
import com.aifashion.styling.domain.traits.PatternTraits;

/** STYLE-RULES §3 T1–T8 and B3: fabric season and weight, texture, pattern mixing, denim on denim, shine. */
final class TextileRules {

	private static final Set<PatternTraits.Type> LOUD = EnumSet.of(PatternTraits.Type.GRAPHIC,
			PatternTraits.Type.ANIMAL, PatternTraits.Type.CAMO);

	private TextileRules() {
	}

	static void apply(Look look, Palette palette, Hits hits, EngineTables t) {
		// T1 summer-only fabric with winter-only fabric (a linen blend counts less)
		boolean summer = false;
		boolean summerBlend = false;
		boolean winter = false;
		for (Candidate c : look.items) {
			Season s = c.traits().material().season();
			summer |= s == Season.SS_ONLY;
			summerBlend |= Kinds.is(c, Kinds.LINEN) && Kinds.is(c, Kinds.BLEND);
			winter |= s == Season.AW_ONLY || s == Season.W_ONLY;
		}
		if (summer && winter) {
			hits.add("T1");
		}
		else if (summerBlend && winter) {
			hits.add("T1.blend");
		}

		// T2 fabric weight gap; the outer is left out, since a coat is meant to be the heavy layer (N5)
		double minW = Double.MAX_VALUE;
		double maxW = -Double.MAX_VALUE;
		for (Candidate c : look.clothes()) {
			Double w = c.traits().material().weight();
			if (c != look.outer && w != null) {
				minW = Math.min(minW, w);
				maxW = Math.max(maxW, w);
			}
		}
		if (maxW - minW >= t.w("T2.gap")) {
			hits.add("T2");
		}

		// T3 more than one texture (more so in a tone outfit); one texture in a plain one-colour outfit
		List<Candidate> clothes = look.clothes();
		Set<Texture> textures = EnumSet.noneOf(Texture.class);
		boolean allKnown = true;
		for (Candidate c : clothes) {
			Texture x = c.traits().material().texture();
			if (x == null) {
				allKnown = false;
			}
			else {
				textures.add(x);
			}
		}
		boolean oneColour = palette.tone || palette.allAchromatic;
		List<Candidate> patterned = ColorRules.patterned(look);
		if (textures.size() >= 2) {
			hits.add(oneColour ? "T3.tone" : "T3");
		}
		else if (textures.size() == 1 && allKnown && clothes.size() >= 2 && oneColour && patterned.isEmpty()) {
			hits.add("T3.flat");
		}

		// T4 three patterns (four is H10)
		if (patterned.size() == 3) {
			hits.add("T4");
		}

		// T5 two of the same pattern need different scales; B3 two large ones of different kinds compete as well
		boolean largePair = false;
		for (int i = 0; i < patterned.size(); i++) {
			for (int j = i + 1; j < patterned.size(); j++) {
				PatternTraits a = patterned.get(i).traits().pattern();
				PatternTraits b = patterned.get(j).traits().pattern();
				PatternScale sa = a.scale().value();
				PatternScale sb = b.scale().value();
				if (sa == null || sb == null) {
					continue;
				}
				if (a.type() != b.type()) {
					largePair |= sa == PatternScale.LARGE && sb == PatternScale.LARGE;
					continue;
				}
				int d = Math.abs(sa.ordinal() - sb.ordinal());
				hits.add(d == 0 ? "T5.same" : d == 1 ? "T5.near" : "T5.far");
			}
		}
		if (largePair) {
			hits.add("B3");
		}

		// T6 one loud pattern at most
		long loud = patterned.stream().map(c -> c.traits().pattern()).filter(TextileRules::loud).count();
		if (loud >= 2) {
			hits.add("T6");
		}

		// T7 denim on denim: the same wash or two levels apart; light over dark is best
		Integer upper = null;
		for (Candidate c : new Candidate[] { look.outer, look.mid, look.top }) {
			if (c != null && c.traits().denimWash() != null && c.traits().denimWash() > 0) {
				upper = c.traits().denimWash();
				break;
			}
		}
		Integer lower = look.bottom != null ? look.bottom.traits().denimWash() : null;
		if (upper != null && lower != null && lower > 0) {
			int d = Math.abs(upper - lower);
			if (d == 1) {
				hits.add("T7.near");
			}
			// Wash level runs raw 5 … bleach 1, so a lower number is the lighter denim.
			else if (d >= 2 && upper < lower) {
				hits.add("T7.light");
			}
		}

		// T8 one shiny piece by day
		long shiny = look.items.stream().filter(c -> c.traits().material().sheen() >= t.w("T8.sheen")).count();
		if (shiny >= 2) {
			hits.add("T8");
		}
	}

	/** A loud pattern (T6, H15): graphic, animal, camo, or loudness 3. */
	static boolean loud(PatternTraits p) {
		return LOUD.contains(p.type()) || p.loudness() >= 3;
	}

}
