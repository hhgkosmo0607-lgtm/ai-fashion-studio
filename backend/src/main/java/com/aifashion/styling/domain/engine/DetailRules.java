package com.aifashion.styling.domain.engine;

import java.util.EnumSet;
import java.util.Set;

import com.aifashion.analysis.api.GarmentShape.Heel;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.Metal;
import com.aifashion.analysis.api.GarmentShape.Shaft;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.traits.Traced;
import com.aifashion.styling.domain.traits.color.ColorTraits;
import com.aifashion.styling.domain.traits.color.Neutral;

import static com.aifashion.styling.domain.engine.Look.sure;

/**
 * STYLE-RULES §3 L1–L6, L9 (SR-10): the rules that wait for the SR-9 attributes (metal, heel, boot shaft, deep neck)
 * and for belts and socks. Every one skips a value it does not know. L7 (sheen) is T8 and L8 (knit texture) is T3 and
 * C10: they need no code of their own.
 */
final class DetailRules {

	private static final Set<LegShape> WIDE = EnumSet.of(LegShape.WIDE, LegShape.BAGGY, LegShape.FLARE,
			LegShape.BOOTCUT);
	private static final Set<LegShape> SLIM = EnumSet.of(LegShape.SKINNY, LegShape.SLIM);
	private static final String[] SHAFT_KEYS = new String[Shaft.values().length];

	static {
		for (Shaft s : Shaft.values()) {
			SHAFT_KEYS[s.ordinal()] = "L5.top." + s.name();
		}
	}

	private DetailRules() {
	}

	static void apply(Look look, Hits hits, EngineTables t) {
		belt(look, hits, t);
		metals(look, hits, t);
		socks(look, hits, t);
		hem(look, hits, t);
		boots(look, hits, t);
		deepNeck(look, hits);
		accessories(look, hits, t);
	}

	/** L1 belt and leather shoes in different leather colours (LTH-01); canvas and webbing belts, sneakers skip it. */
	private static void belt(Look look, Hits hits, EngineTables t) {
		if (!leatherShoes(look.shoes)) {
			return;
		}
		String shoe = leatherFamily(Palette.main(look.shoes));
		for (Candidate b : look.extras) {
			if (b.traits().slot() != Slot.ACCESSORY || !Kinds.is(b, Kinds.BELT) || Kinds.is(b, Kinds.CANVAS)
					|| Kinds.is(b, Kinds.WEBBING)) {
				continue;
			}
			String belt = leatherFamily(Palette.main(b));
			if (shoe == null || belt == null || shoe.equals(belt)) {
				return;
			}
			if (look.formality() >= t.w("L1.formality")) {
				boolean blackBrown = Set.of(shoe, belt).equals(Set.of("BLACK", "BROWN"));
				hits.add(blackBrown ? "L1.blackBrown" : "L1.formal");
			}
			else {
				hits.add("L1.casual");
			}
			return;
		}
	}

	/** Black, brown (camel and tan with it) or the neutral or colour class otherwise; null without a colour. */
	private static String leatherFamily(ColorTraits c) {
		if (c == null) {
			return null;
		}
		if (c.neutral() == Neutral.BLACK) {
			return "BLACK";
		}
		if (c.neutral() == Neutral.BROWN || c.neutral() == Neutral.CAMEL) {
			return "BROWN";
		}
		return c.neutral() != null ? c.neutral().name() : c.colorClass().name();
	}

	private static boolean leatherShoes(Candidate s) {
		return s != null && (Kinds.is(s, Kinds.DRESS_SHOES) || Kinds.is(s, Kinds.LEATHER))
				&& !Kinds.is(s, Kinds.SNEAKERS) && !Kinds.is(s, Kinds.CANVAS);
	}

	/** L2 metal families on bags, accessories, shoes and the outer (LTH-04); a MIXED piece lets two through. */
	private static void metals(Look look, Hits hits, EngineTables t) {
		Set<Metal> families = EnumSet.noneOf(Metal.class);
		boolean mixed = false;
		for (Candidate c : look.all()) {
			Metal m = c.traits().metal();
			if (m == Metal.MIXED) {
				mixed = true;
			}
			else if (m != null && m != Metal.NONE) {
				families.add(m);
			}
		}
		int n = families.size();
		if (look.formality() >= t.w("L2.formality")) {
			if (n >= 3) {
				hits.add("L2.three");
			}
			else if (n == 2 && !mixed) {
				hits.add("L2.two");
			}
		}
		else if (n >= 3) {
			hits.add("L2.casual");
		}
	}

	/** L3 socks: with sandals, white sports socks with dress shoes or trousers, white socks over dark ankle boots. */
	private static void socks(Look look, Hits hits, EngineTables t) {
		if (look.shoes == null) {
			return;
		}
		for (Candidate s : look.extras) {
			if (s.traits().slot() != Slot.ACCESSORY || !Kinds.is(s, Kinds.SOCKS)) {
				continue;
			}
			ColorTraits c = Palette.main(s);
			boolean white = c != null && c.neutral() == Neutral.WHITE;
			boolean athletic = Kinds.is(s, Kinds.ATHLETIC);
			// Dress shoes show any white sock as a sports one; with trousers alone only socks named sports socks count,
			// since plain trousers are formal enough to make every white sock a fault.
			boolean dressShoes = Kinds.is(look.shoes, Kinds.DRESS_SHOES) && !Kinds.is(look.shoes, Kinds.SNEAKERS);
			boolean dressTrousers = look.bottom != null && look.bottom.traits().formality() >= t.w("L3.formality");
			if (Kinds.is(look.shoes, Kinds.SANDALS)) {
				hits.add("L3.sandal");
			}
			else if (((white || athletic) && dressShoes) || (athletic && dressTrousers)) {
				hits.add("L3.athletic");
			}
			else if (white && shaft(look.shoes) == Shaft.ANKLE) {
				ColorTraits shoe = Palette.main(look.shoes);
				if (shoe != null && shoe.lab().l() < t.w("L3.darkL")) {
					hits.add("L3.ankle");
				}
			}
			return;
		}
	}

	/** L4 floor-length trousers, or flares and bootcuts, with flat shoes (SIL-33): the hem drags. */
	private static void hem(Look look, Hits hits, EngineTables t) {
		Candidate b = look.bottom;
		if (b == null || look.shoes == null || b.traits().skirtShape().known()) {
			return;
		}
		Traced<Heel> heel = look.shoes.traits().heel();
		if (!sure(heel) || heel.value() != Heel.FLAT) {
			return;
		}
		Integer l = sureLv(b);
		LegShape leg = sure(b.traits().legShape()) ? b.traits().legShape().value() : null;
		// One hit: a floor-length flare is the same dragging hem, not two faults.
		if (l != null && l >= t.w("L4.long")) {
			hits.add("L4.floor");
		}
		else if (leg == LegShape.FLARE || leg == LegShape.BOOTCUT) {
			hits.add("L4.flare");
		}
	}

	/** L5 boot shaft against the hem (SIL-34, winter principle 7). Levels grow downwards: 8 knee, 11 ankle. */
	private static void boots(Look look, Hits hits, EngineTables t) {
		Shaft shaft = shaft(look.shoes);
		if (shaft == null || shaft == Shaft.LOW) {
			return;
		}
		double top = t.w(SHAFT_KEYS[shaft.ordinal()]);
		Candidate lower = look.dress != null ? look.dress : look.bottom;
		Integer hem = sureLv(lower);
		if (hem == null) {
			return;
		}
		boolean skirt = look.dress != null || look.bottom.traits().skirtShape().known();
		if (skirt) {
			boolean tights = look.all().stream().anyMatch(c -> Kinds.is(c, Kinds.TIGHTS));
			if (!tights && top - hem >= t.w("L5.gap")) {
				hits.add("L5.gap");
			}
			return;
		}
		LegShape leg = sure(look.bottom.traits().legShape()) ? look.bottom.traits().legShape().value() : null;
		boolean tall = shaft == Shaft.KNEE || shaft == Shaft.OVER_KNEE;
		if (WIDE.contains(leg) && !tall && hem >= top) {
			hits.add("L5.cover");
		}
		else if (SLIM.contains(leg) && tall) {
			hits.add("L5.tuck");
		}
		else if (top - hem == 1) {
			hits.add("L5.sliver");
		}
	}

	/** The read shaft, else the boot words N9 already uses; plain "boots" stay unknown. */
	static Shaft shaft(Candidate shoes) {
		if (shoes == null) {
			return null;
		}
		Traced<Shaft> s = shoes.traits().shaft();
		if (sure(s)) {
			return s.value();
		}
		if (Kinds.is(shoes, Kinds.KNEE_BOOTS)) {
			return Shaft.KNEE;
		}
		return Kinds.is(shoes, Kinds.ANKLE_BOOTS) ? Shaft.ANKLE : null;
	}

	/** L6 a deep V or scoop under a jacket or cardigan (F-BAD-48). */
	private static void deepNeck(Look look, Hits hits) {
		Candidate inner = look.top != null ? look.top : look.dress;
		if (inner == null || !inner.traits().deepNeck()) {
			return;
		}
		for (Candidate layer : new Candidate[] { look.outer, look.mid }) {
			if (Kinds.is(layer, Kinds.TAILORED) || Kinds.is(layer, Kinds.CARDIGAN)) {
				hits.add("L6");
				return;
			}
		}
	}

	/** L9 three or more accessories that draw the eye: a big logo or a vivid colour (F-BAD-54). */
	private static void accessories(Look look, Hits hits, EngineTables t) {
		int loud = 0;
		for (Candidate c : look.all()) {
			boolean accessory = c.traits().slot() == Slot.BAG || c == look.scarf
					|| (c.traits().slot() == Slot.ACCESSORY && Kinds.is(c, Kinds.STATEMENT));
			if (!accessory) {
				continue;
			}
			ColorTraits m = Palette.main(c);
			if (c.traits().bigLogo() || (m != null && m.saturation() == ColorTraits.Saturation.VIVID)) {
				loud++;
			}
		}
		if (loud >= t.w("L9.count")) {
			hits.add("L9");
		}
	}

	private static Integer sureLv(Candidate c) {
		return c != null && sure(c.traits().lengthLevel()) ? c.traits().lengthLevel().value() : null;
	}

}
