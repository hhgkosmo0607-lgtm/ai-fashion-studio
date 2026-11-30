package com.aifashion.styling.domain.engine;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.Rise;
import com.aifashion.analysis.api.GarmentShape.ShoeBulk;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.styling.domain.traits.StyleFamily;

import static com.aifashion.styling.domain.engine.Look.lv;
import static com.aifashion.styling.domain.engine.Look.warmthRank;

/**
 * STYLE-RULES §3 S1–S11, B2, B5, B8 and FORMULAS §4 N4, N5, N10. Volumes and body levels follow silhouette-proportion.md §0;
 * the upper volume is the outermost visible layer (SIL-04). A tuckable top is scored both ways and the better kept
 * (SIL-11), which is how S4's "앞만 넣기" suggestion shows up.
 */
final class ShapeRules {

	private enum Letter { X, Y, A, O, I, H, MUDDLED }

	/** SIL-05 style affinity. */
	private static final Map<StyleFamily, Set<Letter>> AFFINITY = Map.of(
			StyleFamily.MINIMAL, EnumSet.of(Letter.I, Letter.H),
			StyleFamily.CLASSIC, EnumSet.of(Letter.I, Letter.H, Letter.X),
			StyleFamily.ROMANTIC, EnumSet.of(Letter.X, Letter.A),
			StyleFamily.STREET, EnumSet.of(Letter.O, Letter.Y, Letter.A),
			StyleFamily.CITYBOY, EnumSet.of(Letter.O, Letter.Y, Letter.A));

	// Table keys built once: these are read for every outfit best() looks at.
	private static final String[] LEVEL_KEYS = new String[13];
	private static final String[] LEG_KEYS = new String[LegShape.values().length];
	private static final String[] SKIRT_KEYS = new String[SkirtShape.values().length];

	static {
		for (int i = 1; i <= 12; i++) {
			LEVEL_KEYS[i] = "level." + i;
		}
		for (LegShape l : LegShape.values()) {
			LEG_KEYS[l.ordinal()] = "leg." + l.name();
		}
		for (SkirtShape s : SkirtShape.values()) {
			SKIRT_KEYS[s.ordinal()] = "skirt." + s.name();
		}
	}

	private ShapeRules() {
	}

	static void apply(Look look, Hits hits, EngineTables t) {
		Hits plain = hits.fresh();
		evaluate(look, false, plain, t);
		if (canTuck(look)) {
			Hits tucked = hits.fresh();
			evaluate(look, true, tucked, t);
			// A shirt hanging under a blazer is H8 untucked, so it is always worn tucked.
			if (Bans.shirtPeeks(look, t) || tucked.sum(Dimension.SILHOUETTE) > plain.sum(Dimension.SILHOUETTE)) {
				hits.addAll(tucked);
				return;
			}
		}
		hits.addAll(plain);
	}

	private static boolean canTuck(Look look) {
		if (look.top == null || look.bottom == null || !look.top.traits().tuckable()) {
			return false;
		}
		// Only a top whose hem is known to fall at the hip or lower: tucking an unknown length would score a guess.
		Integer l = lv(look.top);
		Rise rise = look.bottom.traits().rise().value();
		return l != null && l >= 4 && rise != Rise.LOW;
	}

	private static void evaluate(Look look, boolean tucked, Hits hits, EngineTables t) {
		Double u = upperVolume(look);
		Double l = lowerVolume(look, t);
		Integer topLv = tucked ? Integer.valueOf(2) : lv(look.top);
		Integer innerLv = max(topLv, lv(look.mid));
		boolean closedOuter = look.outer != null && !look.openOuter() && lv(look.outer) != null;
		Integer visibleLv = closedOuter ? lv(look.outer) : innerLv;
		StyleFamily style = look.style();

		// S1 volume contrast
		if (u != null && l != null && Math.abs(u - l) >= t.w("S1.gap")) {
			hits.add("S1");
		}

		// S2 oversized top and bottom
		if (u != null && l != null && u >= 2 && l >= 2) {
			boolean shoesCarry = lv(look.bottom) != null && lv(look.bottom) <= 11
					&& look.shoes != null && look.shoes.traits().shoeBulk().value() != null
					&& look.shoes.traits().shoeBulk().value() != ShoeBulk.SLEEK;
			boolean shortTop = visibleLv != null && visibleLv <= 3;
			hits.add(look.street() || tucked || shortTop || shoesCarry ? "S2.ok" : "S2.bad");
		}

		// S3 wide bottoms want a short or tucked top
		if (look.bottom != null && l != null && l >= t.w("S3.wide")) {
			if (tucked || (innerLv != null && innerLv <= 3) || (u != null && u <= 1)) {
				hits.add("S3.good");
			}
			else if (innerLv != null && innerLv >= t.w("S3.longTop") && u != null && u >= 2) {
				hits.add("S3.bad");
			}
		}

		// S4 thirds: where the eye splits the body
		Integer split = thirdsSplit(look, tucked, topLv, innerLv);
		if (look.dress == null && split != null) {
			double b = t.w(LEVEL_KEYS[split]);
			double points = thirds(b, t);
			if (points > 0) {
				hits.add(tucked && !closedLayer(look.outer) ? "S4.tuck" : "S4.good", points);
			}
			else if (points < 0) {
				hits.add("S4.bad", points);
			}
		}

		// S5 short top over long bottom
		if (look.bottom != null && visibleLv != null && visibleLv <= t.w("S5.top") && lv(look.bottom) != null
				&& lv(look.bottom) >= t.w("S5.bottom")) {
			hits.add("S5");
		}

		// S6 inner layer hanging under the outer (casual and street allow one level)
		if (look.outer != null && lv(look.outer) != null && innerLv != null) {
			int d = innerLv - lv(look.outer);
			if (d >= t.w("S6.peek") || (d >= 1 && style == StyleFamily.CLASSIC)) {
				hits.add("S6");
			}
		}

		// S7 thin over thick
		Integer outerW = warmthRank(look.outer);
		Integer innerW = maxRank(warmthRank(look.top), warmthRank(look.mid));
		boolean thinOverThick = (outerW != null && innerW != null && outerW < innerW)
				|| (warmthRank(look.mid) != null && warmthRank(look.top) != null
						&& warmthRank(look.mid) < warmthRank(look.top));
		if (thinOverThick) {
			hits.add("S7");
		}

		// S8 trouser width and shoes
		if (look.bottom != null && look.shoes != null && look.bottom.traits().legShape().known()
				&& look.shoes.traits().shoeBulk().known()) {
			LegShape leg = look.bottom.traits().legShape().value();
			ShoeBulk bulk = look.shoes.traits().shoeBulk().value();
			Integer bl = lv(look.bottom);
			if (l != null && l >= t.w("S3.wide") && bl != null) {
				if ((bl >= t.w("S8.long") && bulk == ShoeBulk.CHUNKY) || (bl < t.w("S8.long") && bulk == ShoeBulk.SLEEK)) {
					hits.add("S8.good");
				}
			}
			else if (bulk == ShoeBulk.CHUNKY && !Kinds.is(look.shoes, Kinds.BOOTS) && !look.street()) {
				if (leg == LegShape.SKINNY) {
					hits.add("S8.bad");
				}
				// B8: a flare or bootcut hem wants a sleek shoe; slim suit trousers a dress shoe
				else if (leg == LegShape.FLARE || leg == LegShape.BOOTCUT) {
					hits.add("B8.flare");
				}
				else if (leg == LegShape.SLIM && look.bottom.traits().formality() >= t.w("B8.dressTrousers")) {
					hits.add("B8.suit");
				}
			}
		}

		// B2 an untucked top hanging over shorts or a mini (tucking, cropped tops and SR-3's front tuck escape it)
		if (!tucked && look.bottom != null && innerLv != null && Look.sure(look.bottom.traits().lengthLevel())
				&& lv(look.bottom) <= t.w("H4.shortLength") && innerLv >= lv(look.bottom)) {
			hits.add("B2");
		}

		// S9 cropped top and rise
		if (!tucked && look.bottom != null && lv(look.top) != null && lv(look.top) <= t.w("S9.crop")
				&& look.bottom.traits().rise().known()) {
			Rise rise = look.bottom.traits().rise().value();
			if (rise == Rise.HIGH) {
				hits.add("S9.good");
			}
			else if (rise == Rise.LOW && !look.y2k()) {
				hits.add("S9.bad");
			}
		}

		// S10 coat over a skirt
		Candidate skirt = look.dress != null ? look.dress
				: look.bottom != null && look.bottom.traits().skirtShape().known() ? look.bottom : null;
		if (skirt != null && look.outer != null && lv(look.outer) != null && lv(skirt) != null) {
			int o = lv(look.outer);
			int s = lv(skirt);
			if (o >= s || o <= t.w("S10.short")) {
				hits.add("S10.good");
			}
			else if (o == s - 1) {
				hits.add("S10.bad");
			}
		}

		// S11 silhouette letter
		if (u != null && l != null) {
			Letter letter = letter(u, l, tucked);
			if (letter == Letter.MUDDLED) {
				hits.add("S11.bad");
			}
			else if (style != null && AFFINITY.getOrDefault(style, Set.of()).contains(letter)) {
				hits.add("S11.good");
			}
		}

		// N4 volume outer length against trouser width; B5 a short volume outer over a full skirt is the exception
		if (look.outer != null && lv(look.outer) != null && l != null && volumeOuter(look)) {
			int o = lv(look.outer);
			if (o <= t.w("N4.short") && fullSkirt(look)) {
				hits.add("B5");
			}
			else if ((o <= t.w("N4.short") && l >= t.w("S3.wide")) || (o >= t.w("N4.long") && l <= 2)) {
				hits.add("N4");
			}
		}

		// N5 thick under a thick outer
		if (Look.sureWarmth(look.outer, Warmth.THICK)
				&& (Look.sureWarmth(look.top, Warmth.THICK) || Look.sureWarmth(look.mid, Warmth.THICK))) {
			hits.add("N5");
		}

		// N10 a shirt showing a little under a knit (not for classic)
		if (look.mid != null && Kinds.shirt(look.top) && style != StyleFamily.CLASSIC && !tucked) {
			Integer d = lv(look.top) != null && lv(look.mid) != null ? lv(look.top) - lv(look.mid) : null;
			if (d == null || d == 1) {
				hits.add("N10");
			}
		}
	}

	/**
	 * S4's split level (SR-3 lead correction 4). A closed coat or padding splits the body at its own hem. An open-front
	 * layer (a jacket-type outer, a cardigan) does not: the top inside does, at the waist when tucked or else at its
	 * hem. Under an open layer an inner hem known only as a default gives no split, so S4 stays at 0.
	 */
	private static Integer thirdsSplit(Look look, boolean tucked, Integer topLv, Integer innerLv) {
		if (closedLayer(look.outer)) {
			return lv(look.outer);
		}
		boolean openMid = look.mid != null && !closedLayer(look.mid);
		if (look.outer == null && !openMid) {
			return innerLv;
		}
		Integer split = tucked ? topLv : sureLv(look.top);
		if (look.mid != null && !openMid) {
			Integer m = sureLv(look.mid);
			split = split == null || m == null ? null : Integer.valueOf(Math.max(split, m));
		}
		return split;
	}

	/** A closed layer: not open-front by openFront true, by a jacket-type (tailored) kind or as a cardigan. */
	private static boolean closedLayer(Candidate c) {
		return c != null && !Boolean.TRUE.equals(c.traits().openFront().value()) && !Kinds.is(c, Kinds.TAILORED)
				&& !Kinds.is(c, Kinds.CARDIGAN);
	}

	private static Integer sureLv(Candidate c) {
		return c != null && Look.sure(c.traits().lengthLevel()) ? lv(c) : null;
	}

	/** S4 points at break fraction b: full in the thirds zones, full penalty when halving, linear between. */
	private static double thirds(double b, EngineTables t) {
		double good = t.points("S4.good");
		double bad = t.points("S4.bad");
		double lowMin = t.w("S4.lowMin");
		double lowMax = t.w("S4.lowMax");
		double badMin = t.w("S4.badMin");
		double badMax = t.w("S4.badMax");
		double highMin = t.w("S4.highMin");
		double highMax = t.w("S4.highMax");
		if ((b >= lowMin && b <= lowMax) || (b >= highMin && b <= highMax)) {
			return good;
		}
		if (b >= badMin && b <= badMax) {
			return bad;
		}
		if (b > lowMax && b < badMin) {
			return good + (bad - good) * (b - lowMax) / (badMin - lowMax);
		}
		if (b > badMax && b < highMin) {
			return bad + (good - bad) * (b - badMax) / (highMin - badMax);
		}
		return 0;
	}

	/** SIL-04: the outer when worn (open: max(outer, inner) − 0.5), else the larger of top and middle layer. */
	static Double upperVolume(Look look) {
		if (look.dress != null && look.outer == null && look.mid == null) {
			return fit(look.dress);
		}
		Double inner = maxD(fit(look.top), maxD(fit(look.mid), look.dress != null ? fit(look.dress) : null));
		Double outer = fit(look.outer);
		if (outer != null) {
			return look.openOuter() ? Math.max(outer, inner == null ? outer : inner) - 0.5 : outer;
		}
		return inner;
	}

	static Double lowerVolume(Look look, EngineTables t) {
		Candidate c = look.bottom != null ? look.bottom : look.dress;
		if (c == null) {
			return null;
		}
		LegShape leg = c.traits().legShape().value();
		if (leg != null) {
			return t.w(LEG_KEYS[leg.ordinal()]);
		}
		SkirtShape skirt = c.traits().skirtShape().value();
		return skirt == null ? null : t.w(SKIRT_KEYS[skirt.ordinal()]);
	}

	/** Fit as upper volume 0–3 (SIL B): the enum is declared SLIM, REGULAR, RELAXED, OVERSIZED in that order. */
	private static Double fit(Candidate c) {
		if (c == null) {
			return null;
		}
		Fit f = c.traits().fit().value();
		return f == null ? null : (double) f.ordinal();
	}

	private static boolean fullSkirt(Look look) {
		Candidate c = look.bottom != null ? look.bottom : look.dress;
		SkirtShape s = c == null ? null : c.traits().skirtShape().value();
		return s == SkirtShape.FLARE || s == SkirtShape.TIERED || s == SkirtShape.PLEATED;
	}

	private static boolean volumeOuter(Look look) {
		Fit f = look.outer.traits().fit().value();
		return (f != null && f.ordinal() >= Fit.RELAXED.ordinal()) || Look.sureWarmth(look.outer, Warmth.THICK);
	}

	private static Letter letter(double u, double l, boolean waist) {
		if (waist && l >= 2) {
			return Letter.X;
		}
		if (u >= 2 && l <= 1) {
			return Letter.Y;
		}
		if (u <= 1 && l >= 2) {
			return Letter.A;
		}
		if (u >= 2 && l >= 2) {
			return Letter.O;
		}
		if (u <= 1 && l <= 1) {
			return Letter.I;
		}
		if (u >= 1 && u <= 2 && l >= 1 && l <= 2) {
			return Letter.H;
		}
		return Letter.MUDDLED;
	}

	private static Integer max(Integer a, Integer b) {
		if (a == null) {
			return b;
		}
		return b == null ? a : Integer.valueOf(Math.max(a, b));
	}

	private static Integer maxRank(Integer a, Integer b) {
		return max(a, b);
	}

	private static Double maxD(Double a, Double b) {
		if (a == null) {
			return b;
		}
		return b == null ? a : Double.valueOf(Math.max(a, b));
	}

}
