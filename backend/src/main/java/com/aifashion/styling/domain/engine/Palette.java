package com.aifashion.styling.domain.engine;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.aifashion.styling.domain.traits.color.Ciede2000;
import com.aifashion.styling.domain.traits.color.ColorClass;
import com.aifashion.styling.domain.traits.color.ColorTraits;

/**
 * An outfit's colours with their share of the visible area (color.md P3: area = kind × role) and the chromatic
 * families (P4: chromatic colours over 2% joined when within 30° on the RYB wheel).
 */
final class Palette {

	/** One colour of one garment. */
	record Spot(Candidate item, ColorTraits color, double area) {
	}

	final List<Spot> spots = new ArrayList<>();
	/** Chromatic spots of at least the minimum area, grouped into families. */
	final List<List<Spot>> families = new ArrayList<>();
	/**
	 * Each garment's share of the visible area. By identity: a Candidate is a record, and hashing it would hash all
	 * its traits for every outfit.
	 */
	final Map<Candidate, Double> itemArea = new IdentityHashMap<>();
	/** Garments whose area share makes them a "big" piece. */
	final List<Candidate> big = new ArrayList<>();
	/** All big non-achromatic main colours sit in one family (톤 코디). */
	final boolean tone;
	/** Every big piece is black, white or grey. */
	final boolean allAchromatic;

	private static final Map<ColorTraits.Role, String> ROLE_KEYS = new EnumMap<>(ColorTraits.Role.class);

	static {
		for (ColorTraits.Role r : ColorTraits.Role.values()) {
			ROLE_KEYS.put(r, "role." + r.name());
		}
	}

	private final EngineTables t;

	Palette(Look look, EngineTables t) {
		this.t = t;
		double total = 0;
		for (Candidate c : look.items) {
			if (!c.traits().colors().isEmpty()) {
				total += kindArea(look, c);
			}
		}
		// In outfit order, so the same outfit always groups the same way.
		for (Candidate c : look.items) {
			if (c.traits().colors().isEmpty()) {
				continue;
			}
			double share = kindArea(look, c) / total;
			itemArea.put(c, share);
			if (share >= t.w("big.area")) {
				big.add(c);
			}
			double roles = 0;
			for (ColorTraits ct : c.traits().colors()) {
				roles += t.w(ROLE_KEYS.get(ct.role()));
			}
			for (ColorTraits ct : c.traits().colors()) {
				spots.add(new Spot(c, ct, share * t.w(ROLE_KEYS.get(ct.role())) / roles));
			}
		}

		double hue = t.w("color.familyHue");
		for (Spot s : spots) {
			if (s.color().colorClass() != ColorClass.CHROMATIC || s.area() < t.w("color.minArea")) {
				continue;
			}
			List<List<Spot>> joined = new ArrayList<>();
			for (List<Spot> f : families) {
				if (f.stream().anyMatch(o -> rybDistance(o.color(), s.color()) <= hue)) {
					joined.add(f);
				}
			}
			List<Spot> merged = new ArrayList<>();
			merged.add(s);
			for (List<Spot> f : joined) {
				merged.addAll(f);
				families.removeIf(x -> x == f);
			}
			families.add(merged);
		}

		List<ColorTraits> toneColors = new ArrayList<>();
		boolean achro = !big.isEmpty();
		for (Candidate c : big) {
			ColorTraits m = main(c);
			if (m.colorClass() != ColorClass.ACHROMATIC) {
				toneColors.add(m);
				achro = false;
			}
		}
		this.allAchromatic = achro;
		this.tone = toneColors.size() >= 2 && oneFamily(toneColors, hue)
				&& families.size() <= 1
				&& (families.isEmpty() || toneColors.stream().anyMatch(
						c -> families.getFirst().stream().anyMatch(s -> rybDistance(s.color(), c) <= hue)));
	}

	private double kindArea(Look look, Candidate c) {
		if (c == look.outer) {
			return t.w("area.OUTER");
		}
		if (c == look.mid) {
			return t.w("area.MID");
		}
		if (c == look.top) {
			return look.outer != null ? t.w("area.TOP.covered") : t.w("area.TOP");
		}
		if (c == look.bottom) {
			return t.w("area.BOTTOM");
		}
		if (c == look.dress) {
			return t.w("area.DRESS");
		}
		if (c == look.shoes) {
			return t.w("area.SHOES");
		}
		return t.w("area.SCARF");
	}

	/** The garment's PRIMARY colour, else its first; null when it has none. */
	static ColorTraits main(Candidate c) {
		if (c == null || c.traits().colors().isEmpty()) {
			return null;
		}
		return c.traits().colors().stream().filter(x -> x.role() == ColorTraits.Role.PRIMARY).findFirst()
			.orElse(c.traits().colors().getFirst());
	}

	boolean isBig(Candidate c) {
		for (Candidate b : big) {
			if (b == c) {
				return true;
			}
		}
		return false;
	}

	double area(Candidate c) {
		return itemArea.getOrDefault(c, 0.0);
	}

	/** Same colour family: the same neutral, or chromatic within the family hue on the RYB wheel. */
	boolean sameFamily(ColorTraits a, ColorTraits b) {
		if (a == null || b == null || a.colorClass() != b.colorClass()) {
			return false;
		}
		if (a.colorClass() == ColorClass.CHROMATIC) {
			return rybDistance(a, b) <= t.w("color.familyHue");
		}
		return a.neutral() == b.neutral();
	}

	static double rybDistance(ColorTraits a, ColorTraits b) {
		return hueDistance(a.rybHue(), b.rybHue());
	}

	static double labHueDistance(ColorTraits a, ColorTraits b) {
		return hueDistance(a.lch().hDegrees(), b.lch().hDegrees());
	}

	static double hueDistance(double a, double b) {
		double d = Math.abs(a - b) % 360.0;
		return d > 180 ? 360 - d : d;
	}

	static double deltaE(ColorTraits a, ColorTraits b) {
		return Ciede2000.deltaE(a.lab(), b.lab());
	}

	static double deltaL(ColorTraits a, ColorTraits b) {
		return Math.abs(a.lab().l() - b.lab().l());
	}

	private static boolean oneFamily(List<ColorTraits> colors, double hue) {
		// Single link: every colour must reach the first through colours within the family hue.
		List<ColorTraits> reached = new ArrayList<>();
		reached.add(colors.getFirst());
		boolean grew = true;
		while (grew) {
			grew = false;
			for (ColorTraits c : colors) {
				if (reached.stream().noneMatch(r -> r == c) && reached.stream().anyMatch(r -> rybDistance(r, c) <= hue)) {
					reached.add(c);
					grew = true;
				}
			}
		}
		return reached.size() == colors.size();
	}

}
