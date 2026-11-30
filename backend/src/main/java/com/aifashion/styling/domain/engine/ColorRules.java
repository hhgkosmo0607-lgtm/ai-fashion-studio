package com.aifashion.styling.domain.engine;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.aifashion.styling.domain.traits.MaterialTraits.Texture;
import com.aifashion.styling.domain.traits.PatternTraits;
import com.aifashion.styling.domain.traits.color.ColorClass;
import com.aifashion.styling.domain.traits.color.ColorTraits;
import com.aifashion.styling.domain.traits.color.ColorTraits.Saturation;
import com.aifashion.styling.domain.traits.color.Neutral;

import static com.aifashion.styling.domain.engine.Palette.deltaE;
import static com.aifashion.styling.domain.engine.Palette.deltaL;
import static com.aifashion.styling.domain.engine.Palette.main;
import static com.aifashion.styling.domain.engine.Palette.rybDistance;

/** STYLE-RULES §3 C1–C12, B1, B4 and the colour rules of FORMULAS §4 (N1, N6, N7, N8). */
final class ColorRules {

	private static final Set<Neutral> COOL_NEUTRALS = EnumSet.of(Neutral.NAVY, Neutral.GREY);
	private static final Set<Neutral> WARM_NEUTRALS = EnumSet.of(Neutral.CAMEL, Neutral.BEIGE, Neutral.BROWN,
			Neutral.KHAKI);

	private ColorRules() {
	}

	static void apply(Look look, Palette p, Hits hits, EngineTables t) {
		if (p.spots.isEmpty()) {
			return;
		}
		List<Palette.Spot> chroma = new ArrayList<>();
		for (Palette.Spot s : p.spots) {
			if (s.color().colorClass() == ColorClass.CHROMATIC && s.area() >= t.w("color.minArea")) {
				chroma.add(s);
			}
		}
		int families = p.families.size();

		// C1 chromatic family count
		if (families == 3) {
			hits.add("C1.3");
		}
		else if (families == 4) {
			hits.add("C1.4");
		}
		else if (families >= 5) {
			hits.add("C1.5");
		}

		// C2 tone-on-tone with a lightness step between big pieces
		if (p.tone && bigPairLightness(p, t) >= t.w("C2.dl")) {
			hits.add("C2");
		}

		// C3 analogous: chromatic colours of different garments within 60° (60–95° small)
		if (chroma.stream().anyMatch(s -> s.item() != chroma.getFirst().item())) {
			double max = 0;
			for (int i = 0; i < chroma.size(); i++) {
				for (int j = i + 1; j < chroma.size(); j++) {
					max = Math.max(max, rybDistance(chroma.get(i).color(), chroma.get(j).color()));
				}
			}
			// B1 two vivid big pieces of like lightness run together (red + orange) instead of relating
			if (max <= t.w("C3.far") && vividBlur(p, t)) {
				hits.add("B1");
			}
			else if (max <= t.w("C3.near")) {
				hits.add("C3.near");
			}
			else if (max <= t.w("C3.far")) {
				hits.add("C3.far");
			}
		}

		// C4 tone-in-tone: two or more families of like lightness and chroma
		if (families >= 2) {
			double meanL = chroma.stream().mapToDouble(s -> s.color().lch().l()).average().orElse(0);
			double meanC = chroma.stream().mapToDouble(s -> s.color().lch().c()).average().orElse(0);
			double band = t.w("C4.band");
			if (chroma.stream().allMatch(s -> Math.abs(s.color().lch().l() - meanL) <= band
					&& Math.abs(s.color().lch().c() - meanC) <= band)) {
				hits.add("C4");
			}
		}

		// C5 top-bottom lightness step (the outer stands for the top when worn); not for a dress
		Candidate upper = look.outer != null ? look.outer : look.mid != null ? look.mid : look.top;
		ColorTraits up = main(upper);
		ColorTraits low = main(look.bottom);
		if (up != null && low != null) {
			double dl = deltaL(up, low);
			if (dl >= t.w("C5.high")) {
				hits.add("C5.high");
			}
			else if (dl >= t.w("C5.mid")) {
				hits.add("C5.mid");
			}
			else if (dl < t.w("C5.low") && !p.sameFamily(up, low) && !p.tone) {
				hits.add("C5.low");
			}
		}

		// C6 nearly-but-not-the-same colour on two big pieces, unless their textures differ (FORMULAS §3)
		pairs: for (int i = 0; i < p.big.size(); i++) {
			for (int j = i + 1; j < p.big.size(); j++) {
				Candidate a = p.big.get(i);
				Candidate b = p.big.get(j);
				ColorTraits ca = main(a);
				ColorTraits cb = main(b);
				// ΔL* first: ΔE00 is the costly part of scoring an outfit
				if (deltaL(ca, cb) >= t.w("C6.dlMax") || texturesDiffer(a, b)) {
					continue;
				}
				double de = deltaE(ca, cb);
				if (de > t.w("C6.deMin") && de < t.w("C6.deMax")) {
					hits.add("C6");
					break pairs;
				}
			}
		}

		// C7 two strong big colours far apart in hue
		List<ColorTraits> strong = new ArrayList<>();
		for (Candidate c : p.big) {
			ColorTraits m = main(c);
			if (m.colorClass() == ColorClass.CHROMATIC && m.lch().c() > t.w("C7.chroma")) {
				strong.add(m);
			}
		}
		if (anyPair(strong, (a, b) -> Palette.labHueDistance(a, b) > t.w("C7.hue"))) {
			hits.add("C7");
		}

		// C8 complementary pair, both vivid and both large
		boolean clash = false;
		for (int i = 0; i < chroma.size() && !clash; i++) {
			for (int j = i + 1; j < chroma.size(); j++) {
				Palette.Spot a = chroma.get(i);
				Palette.Spot b = chroma.get(j);
				double d = rybDistance(a.color(), b.color());
				if (a.item() != b.item() && d >= t.w("C8.min") && d <= t.w("C8.max")
						&& a.color().saturation() == Saturation.VIVID && b.color().saturation() == Saturation.VIVID
						&& a.area() >= t.w("C8.area") && b.area() >= t.w("C8.area")) {
					clash = true;
					break;
				}
			}
		}
		if (clash) {
			hits.add("C8");
		}

		// C9 two vivid families need achromatic support
		long vividFamilies = p.families.stream()
			.filter(f -> f.stream().anyMatch(s -> s.color().saturation() == Saturation.VIVID)).count();
		if (vividFamilies >= 2) {
			double neutral = p.spots.stream().filter(s -> s.color().colorClass() != ColorClass.CHROMATIC)
				.mapToDouble(Palette.Spot::area).sum();
			if (neutral < t.w("C9.low")) {
				hits.add("C9.low");
			}
			else if (neutral >= t.w("C9.high")) {
				hits.add("C9.high");
			}
		}

		// C10 tone or all-black outfits need texture or lightness variation
		if ((p.tone || p.allAchromatic) && p.big.size() >= 2) {
			Set<Texture> textures = EnumSet.noneOf(Texture.class);
			boolean allKnown = true;
			for (Candidate c : p.big) {
				Texture x = c.traits().material().texture();
				if (x == null) {
					allKnown = false;
				}
				else {
					textures.add(x);
				}
			}
			if (textures.size() >= 2) {
				hits.add("C10.vary");
			}
			else if (allKnown && bigPairLightness(p, t) < t.w("C10.dl")) {
				hits.add("C10.flat");
			}
		}

		// C11 the same colour in two places apart (scarf and shoes, top and shoes …), once
		echo: for (int i = 0; i < chroma.size(); i++) {
			for (int j = i + 1; j < chroma.size(); j++) {
				Palette.Spot a = chroma.get(i);
				Palette.Spot b = chroma.get(j);
				if (Math.abs(position(look, a.item()) - position(look, b.item())) >= 2
						&& deltaE(a.color(), b.color()) < t.w("C11.de")) {
					hits.add("C11");
					break echo;
				}
			}
		}

		// C12 patterned pieces and their colours
		List<Candidate> patterned = patterned(look);
		if (patterned.size() == 1) {
			Candidate pat = patterned.getFirst();
			boolean echoed = false;
			for (Candidate c : look.items) {
				ColorTraits m = main(c);
				if (c != pat && m != null
						&& pat.traits().colors().stream().anyMatch(pc -> deltaE(pc, m) < t.w("C12.de"))) {
					echoed = true;
					break;
				}
			}
			if (echoed) {
				hits.add("C12.echo");
			}
		}
		else if (patterned.size() >= 2) {
			boolean apart = false;
			for (int i = 0; i < patterned.size() && !apart; i++) {
				for (int j = i + 1; j < patterned.size(); j++) {
					if (!shareColour(patterned.get(i), patterned.get(j), t.w("C12.de"))) {
						apart = true;
						break;
					}
				}
			}
			if (apart) {
				hits.add("C12.clash");
			}
		}

		// N1 exactly one accent piece: a vivid colour, a loud pattern or graphic, or a big logo
		int accents = 0;
		for (Candidate c : look.items) {
			PatternTraits pat = c.traits().pattern();
			boolean accent = pat.loudness() >= 3 || pat.type() == PatternTraits.Type.GRAPHIC || c.traits().bigLogo();
			for (int i = 0; i < chroma.size() && !accent; i++) {
				accent = chroma.get(i).item() == c && chroma.get(i).color().saturation() == Saturation.VIVID;
			}
			if (accent) {
				accents++;
			}
		}
		if (accents == 1) {
			hits.add("N1");
		}

		// B4 two or more big logos or graphics, bags and accessories included (N1's other side)
		int logos = 0;
		for (Candidate c : look.all()) {
			if (c.traits().bigLogo() || c.traits().pattern().type() == PatternTraits.Type.GRAPHIC) {
				logos++;
			}
		}
		if (logos >= t.w("B4.logos")) {
			hits.add("B4");
		}

		// N6 a cool neutral and a warm neutral as big pieces (navy + camel)
		boolean cool = false;
		boolean warm = false;
		for (Candidate c : p.big) {
			Neutral n = main(c).neutral();
			cool |= COOL_NEUTRALS.contains(n);
			warm |= WARM_NEUTRALS.contains(n);
		}
		if (cool && warm) {
			hits.add("N6");
		}

		// N7 a base colour of 60–75% with any chromatic colour only on small pieces
		// Groups: each neutral by name, each chromatic family, and small chromatic spots on their own.
		double[] neutralArea = new double[Neutral.values().length];
		double[] familyArea = new double[p.families.size()];
		double base = 0;
		for (Palette.Spot s : p.spots) {
			if (s.color().colorClass() != ColorClass.CHROMATIC) {
				Neutral n = s.color().neutral() == null ? Neutral.GREY : s.color().neutral();
				neutralArea[n.ordinal()] += s.area();
				base = Math.max(base, neutralArea[n.ordinal()]);
				continue;
			}
			int f = family(s, p);
			if (f < 0) {
				base = Math.max(base, s.area());
			}
			else {
				familyArea[f] += s.area();
				base = Math.max(base, familyArea[f]);
			}
		}
		boolean pointsSmall = true;
		for (Palette.Spot s : chroma) {
			pointsSmall &= !p.isBig(s.item());
		}
		if (base >= t.w("N7.min") && base <= t.w("N7.max") && pointsSmall) {
			hits.add("N7");
		}

		// N8 shoes in the outer's or the trousers' family (not the very trousers' colour); darker shoes when dressy
		ColorTraits shoe = main(look.shoes);
		if (shoe != null) {
			ColorTraits outer = main(look.outer);
			ColorTraits bottom = main(look.bottom != null ? look.bottom : look.dress);
			boolean withOuter = outer != null && p.sameFamily(shoe, outer);
			boolean withBottom = bottom != null && p.sameFamily(shoe, bottom) && deltaE(shoe, bottom) >= t.w("N8.same");
			if (withOuter || withBottom) {
				hits.add("N8.match");
			}
			if (bottom != null && look.formality() >= t.w("N8.formality") && shoe.lab().l() < bottom.lab().l()) {
				hits.add("N8.dark");
			}
		}
	}

	/** Largest lightness step between two big non-achromatic pieces, or between any big pieces for all-black. */
	private static double bigPairLightness(Palette p, EngineTables t) {
		double max = 0;
		for (int i = 0; i < p.big.size(); i++) {
			for (int j = i + 1; j < p.big.size(); j++) {
				ColorTraits a = main(p.big.get(i));
				ColorTraits b = main(p.big.get(j));
				if (p.allAchromatic || (a.colorClass() != ColorClass.ACHROMATIC
						&& b.colorClass() != ColorClass.ACHROMATIC)) {
					max = Math.max(max, deltaL(a, b));
				}
			}
		}
		return max;
	}

	/** B1: two big chromatic pieces both over the chroma line with a lightness step under the line. */
	private static boolean vividBlur(Palette p, EngineTables t) {
		for (int i = 0; i < p.big.size(); i++) {
			for (int j = i + 1; j < p.big.size(); j++) {
				ColorTraits a = main(p.big.get(i));
				ColorTraits b = main(p.big.get(j));
				if (a.colorClass() == ColorClass.CHROMATIC && b.colorClass() == ColorClass.CHROMATIC
						&& a.lch().c() > t.w("B1.chroma") && b.lch().c() > t.w("B1.chroma")
						&& deltaL(a, b) < t.w("B1.dl")) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean texturesDiffer(Candidate a, Candidate b) {
		Texture x = a.traits().material().texture();
		Texture y = b.traits().material().texture();
		return x != null && y != null && x != y;
	}

	/** Height on the body: scarf 0, upper pieces 1, bottom 2, shoes 3 ("apart" = 2 or more). */
	private static int position(Look look, Candidate c) {
		if (c == look.scarf) {
			return 0;
		}
		if (c == look.bottom) {
			return 2;
		}
		if (c == look.shoes) {
			return 3;
		}
		return 1;
	}

	static List<Candidate> patterned(Look look) {
		List<Candidate> l = new ArrayList<>();
		for (Candidate c : look.items) {
			PatternTraits.Type type = c.traits().pattern().type();
			if (type != PatternTraits.Type.SOLID && type != PatternTraits.Type.TEXTURE_WEAVE) {
				l.add(c);
			}
		}
		return l;
	}

	private static boolean shareColour(Candidate a, Candidate b, double de) {
		for (ColorTraits x : a.traits().colors()) {
			for (ColorTraits y : b.traits().colors()) {
				if (deltaE(x, y) < de) {
					return true;
				}
			}
		}
		return false;
	}

	/** The family index of a chromatic spot, -1 for one too small to be in a family. */
	private static int family(Palette.Spot s, Palette p) {
		for (int i = 0; i < p.families.size(); i++) {
			for (Palette.Spot x : p.families.get(i)) {
				if (x == s) {
					return i;
				}
			}
		}
		return -1;
	}

	private interface PairTest {
		boolean test(ColorTraits a, ColorTraits b);
	}

	private static boolean anyPair(List<ColorTraits> l, PairTest test) {
		for (int i = 0; i < l.size(); i++) {
			for (int j = i + 1; j < l.size(); j++) {
				if (test.test(l.get(i), l.get(j))) {
					return true;
				}
			}
		}
		return false;
	}

}
