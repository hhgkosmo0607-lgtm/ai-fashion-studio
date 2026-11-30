package com.aifashion.styling.domain.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.ShoeBulk;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.styling.domain.traits.MaterialTraits;
import com.aifashion.styling.domain.traits.MaterialTraits.Texture;
import com.aifashion.styling.domain.traits.PatternTraits;
import com.aifashion.styling.domain.traits.StyleFamily;
import com.aifashion.styling.domain.traits.color.ColorClass;
import com.aifashion.styling.domain.traits.color.ColorTraits;

/** STYLE-RULES §3 F1–F5, B7, B9, B10 and FORMULAS §4 N2. Formality values are SR-2's (1–5, FRM-01). */
final class FormalityRules {

	private FormalityRules() {
	}

	/**
	 * The spread of the core pieces with and without the one high-low piece (H9a, F1).
	 *
	 * @param exception the high-low piece, null when leaving none out narrows the spread
	 */
	record Spread(double all, double rest, boolean highLow, Candidate exception) {
	}

	static Spread spread(Look look) {
		List<Candidate> core = look.core();
		double all = range(core);
		double best = all;
		Candidate exception = null;
		for (Candidate e : new Candidate[] { look.shoes, look.outer }) {
			// The high-low exception is a clean piece (H9a 깨끗한): not distressed, and not a chunky shoe, which S8 and
			// B8 already call wrong under trousers (F-BAD-19, SR-3c).
			if (e == null || e.traits().distressed() || e.traits().shoeBulk().value() == ShoeBulk.CHUNKY) {
				continue;
			}
			List<Candidate> rest = new ArrayList<>(core);
			rest.removeIf(c -> c == e);
			double r = range(rest);
			if (r < best) {
				best = r;
				exception = e;
			}
		}
		return new Spread(all, best, best < all, exception);
	}

	static void apply(Look look, Palette palette, Occasion occasion, Hits hits, EngineTables t) {
		// F1 formality spread of the core pieces, the one high-low piece left out (+2 for it)
		Spread s = look.spread();
		boolean highLow = s.highLow() && s.all() > t.w("F1.t1");
		double gap = highLow ? s.rest() : s.all();
		// B9 bags and accessories widen the spread at half weight: each counts halfway between the core mean and its own
		// formality (a nylon backpack with a suit)
		if (!look.extras.isEmpty()) {
			gap = withExtras(look, highLow ? s.exception() : null, gap);
		}
		if (gap > t.w("F1.t3")) {
			hits.add("F1.2_5");
		}
		else if (gap > t.w("F1.t2")) {
			hits.add("F1.2");
		}
		else if (gap > t.w("F1.t1")) {
			hits.add("F1.1_5");
		}
		if (highLow) {
			hits.add("F1.highlow");
		}

		// F2 occasion range; over-dressing costs less (×0.6)
		EngineTables.Range range = t.range(occasion);
		double f = look.formality();
		double step = t.w("F2.step");
		if (f < range.min()) {
			hits.add("F2", t.points("F2") * (range.min() - f) / step);
		}
		else if (f > range.max()) {
			hits.add("F2", t.points("F2") * (f - range.max()) / step * t.w("F2.overFactor"));
		}

		// F3 tailored jacket and trousers (tweed and unstructured jackets go with jeans)
		if (look.outer != null && look.bottom != null && Kinds.is(look.outer, Kinds.TAILORED)) {
			boolean softJacket = Kinds.is(look.outer, Kinds.SOFT_JACKET)
					|| look.outer.traits().material().texture() == Texture.ROUGH;
			boolean jeans = look.bottom.traits().denimWash() != null || Kinds.is(look.bottom, Kinds.JEANS);
			if (!(softJacket && jeans)) {
				double d = Math.abs(look.outer.traits().formality() - look.bottom.traits().formality());
				if (d > t.w("F3.t2")) {
					hits.add("F3.2");
				}
				else if (d > t.w("F3.t1")) {
					hits.add("F3.1");
				}
			}
		}

		// F4 hoodie or sweatshirt under a tailored jacket: plain, small logo, slim, colour-matched — −4 per miss
		if (look.outer != null && Kinds.is(look.outer, Kinds.TAILORED)) {
			for (Candidate h : new Candidate[] { look.top, look.mid }) {
				if (!Kinds.is(h, Kinds.HOODIE_SWEAT)) {
					continue;
				}
				int misses = 0;
				if (h.traits().pattern().type() != PatternTraits.Type.SOLID) {
					misses++;
				}
				if (h.traits().bigLogo()) {
					misses++;
				}
				Fit fit = h.traits().fit().value();
				if (fit != null && fit.ordinal() >= Fit.RELAXED.ordinal()) {
					misses++;
				}
				ColorTraits hc = Palette.main(h);
				ColorTraits jc = Palette.main(look.outer);
				if (hc != null && jc != null && hc.colorClass() != ColorClass.ACHROMATIC && !palette.sameFamily(hc, jc)) {
					misses++;
				}
				if (misses > 0) {
					hits.add("F4", t.points("F4") * misses);
				}
			}
		}

		// F5 three or more style families evenly mixed, or classic with sporty; half when the colours are one
		Map<StyleFamily, Double> families = look.families();
		double total = families.values().stream().mapToDouble(Double::doubleValue).sum();
		if (total > 0) {
			double share = t.w("F5.share");
			long even = families.values().stream().filter(v -> v / total >= share).count();
			boolean clash = families.getOrDefault(StyleFamily.CLASSIC, 0.0) / total >= share
					&& families.getOrDefault(StyleFamily.SPORTY, 0.0) / total >= share;
			if (even >= 3 || clash) {
				double factor = palette.tone || palette.allAchromatic ? t.w("F5.colorFactor") : 1.0;
				hits.add("F5", t.points("F5") * factor);
			}
		}

		// B7 a tie with a short-sleeved shirt
		if (Kinds.shirt(look.top) && Kinds.is(look.top, Kinds.SHORT_SLEEVE) && look.extras.stream().anyMatch(Kinds::tie)) {
			hits.add("B7");
		}

		// B10 a big logo or slogan in a business setting (OCC-03)
		if (occasion == Occasion.OFFICE_BUSINESS && look.all().stream()
			.anyMatch(c -> c.traits().bigLogo() || c.traits().pattern().type() == PatternTraits.Type.GRAPHIC)) {
			hits.add("B10");
		}

		// N2 one soft piece with one rough piece
		Candidate soft = null;
		for (Candidate c : look.items) {
			if (soft(c)) {
				soft = c;
				break;
			}
		}
		if (soft != null) {
			for (Candidate c : look.items) {
				if (c != soft && rough(c)) {
					hits.add("N2");
					break;
				}
			}
		}
	}

	private static boolean soft(Candidate c) {
		MaterialTraits m = c.traits().material();
		// Light smooth fabrics are the soft side: chiffon, silk, voile (weight ≤ 1.5 in materials.csv).
		return Kinds.is(c, Kinds.SOFT)
				|| (m.weight() != null && m.weight() <= 1.5 && m.texture() == Texture.SMOOTH)
				|| c.traits().skirtShape().value() == SkirtShape.PLEATED;
	}

	private static boolean rough(Candidate c) {
		Texture x = c.traits().material().texture();
		return Kinds.is(c, Kinds.ROUGH) || x == Texture.ROUGH || c.traits().denimWash() != null;
	}

	private static double withExtras(Look look, Candidate exception, double gap) {
		double min = Double.MAX_VALUE;
		double max = -Double.MAX_VALUE;
		double sum = 0;
		int n = 0;
		for (Candidate c : look.core()) {
			if (c == exception) {
				continue;
			}
			double f = c.traits().formality();
			min = Math.min(min, f);
			max = Math.max(max, f);
			sum += f;
			n++;
		}
		if (n == 0) {
			return gap;
		}
		double mean = sum / n;
		for (Candidate e : look.extras) {
			double f = mean + (e.traits().formality() - mean) / 2;
			min = Math.min(min, f);
			max = Math.max(max, f);
		}
		return Math.max(gap, max - min);
	}

	private static double range(List<Candidate> l) {
		double min = Double.MAX_VALUE;
		double max = -Double.MAX_VALUE;
		for (Candidate c : l) {
			min = Math.min(min, c.traits().formality());
			max = Math.max(max, c.traits().formality());
		}
		return l.isEmpty() ? 0 : max - min;
	}

}
