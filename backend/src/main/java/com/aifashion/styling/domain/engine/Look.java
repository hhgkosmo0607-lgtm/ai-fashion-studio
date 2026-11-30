package com.aifashion.styling.domain.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.traits.Provenance;
import com.aifashion.styling.domain.traits.StyleFamily;
import com.aifashion.styling.domain.traits.Traced;

/**
 * One outfit by role: (top [+ mid] + bottom | dress [+ mid]) + shoes [+ outer] [+ scarf]. Shoes may be missing only
 * while the engine scores a top+bottom pair for pruning.
 */
final class Look {

	final Candidate outer;
	final Candidate mid;
	final Candidate top;
	final Candidate bottom;
	final Candidate dress;
	final Candidate shoes;
	final Candidate scarf;
	/** Outer to feet, then the scarf: the pieces the colour, shape and textile rules see. */
	final List<Candidate> items;
	/**
	 * Bags and accessories other than a scarf. Only the rules that name them read them (B4 logos, B7 tie, B9 formality,
	 * K3 beanie and gloves); they are returned after the items.
	 */
	final List<Candidate> extras;

	Look(Candidate outer, Candidate mid, Candidate top, Candidate bottom, Candidate dress, Candidate shoes,
			Candidate scarf) {
		this(outer, mid, top, bottom, dress, shoes, scarf, List.of());
	}

	Look(Candidate outer, Candidate mid, Candidate top, Candidate bottom, Candidate dress, Candidate shoes,
			Candidate scarf, List<Candidate> extras) {
		this.extras = List.copyOf(extras);
		this.outer = outer;
		this.mid = mid;
		this.top = top;
		this.bottom = bottom;
		this.dress = dress;
		this.shoes = shoes;
		this.scarf = scarf;
		List<Candidate> all = new ArrayList<>(7);
		for (Candidate c : new Candidate[] { outer, mid, top, bottom, dress, shoes, scarf }) {
			if (c != null) {
				all.add(c);
			}
		}
		this.items = Collections.unmodifiableList(all);
	}

	/**
	 * H1: (top + bottom | dress) + shoes, at most one outer, one middle layer and one scarf. Bags and other
	 * accessories go to {@link #extras}, which only a few rules read.
	 */
	static Optional<Look> of(List<Candidate> outfit, List<String> midWords) {
		Map<Slot, List<Candidate>> by = new EnumMap<>(Slot.class);
		for (Candidate c : outfit) {
			Slot s = Kinds.scarf(c) ? Slot.SCARF : c.traits().slot();
			by.computeIfAbsent(s, x -> new ArrayList<>()).add(c);
		}
		List<Candidate> tops = new ArrayList<>(by.getOrDefault(Slot.TOP, List.of()));
		List<Candidate> mids = new ArrayList<>(by.getOrDefault(Slot.MID_LAYER, List.of()));
		if (tops.size() == 2 && mids.isEmpty()) {
			// Two tops: exactly one must be a middle-layer kind (knit, cardigan …) to be worn over the other.
			List<Candidate> midTops = tops.stream().filter(c -> Kinds.mid(c, midWords)).toList();
			if (midTops.size() != 1) {
				return Optional.empty();
			}
			mids.add(midTops.getFirst());
			tops.remove(midTops.getFirst());
		}
		Candidate outer = one(by, Slot.OUTER);
		Candidate bottom = one(by, Slot.BOTTOM);
		Candidate dress = one(by, Slot.DRESS);
		Candidate shoes = one(by, Slot.SHOES);
		Candidate scarf = one(by, Slot.SCARF);
		if (tops.size() > 1 || mids.size() > 1 || count(by, Slot.OUTER) > 1 || count(by, Slot.BOTTOM) > 1
				|| count(by, Slot.DRESS) > 1 || count(by, Slot.SHOES) != 1 || count(by, Slot.SCARF) > 1) {
			return Optional.empty();
		}
		Candidate top = tops.isEmpty() ? null : tops.getFirst();
		Candidate mid = mids.isEmpty() ? null : mids.getFirst();
		boolean separates = top != null && bottom != null && dress == null;
		boolean onePiece = dress != null && top == null && bottom == null;
		if (!separates && !onePiece) {
			return Optional.empty();
		}
		List<Candidate> extras = new ArrayList<>(by.getOrDefault(Slot.BAG, List.of()));
		extras.addAll(by.getOrDefault(Slot.ACCESSORY, List.of()));
		return Optional.of(new Look(outer, mid, top, bottom, dress, shoes, scarf, extras));
	}

	/** The items, then the extras: the outfit as returned. */
	List<Candidate> all() {
		if (extras.isEmpty()) {
			return items;
		}
		List<Candidate> l = new ArrayList<>(items);
		l.addAll(extras);
		return l;
	}

	private static Candidate one(Map<Slot, List<Candidate>> by, Slot s) {
		List<Candidate> l = by.get(s);
		return l == null || l.isEmpty() ? null : l.getFirst();
	}

	private static int count(Map<Slot, List<Candidate>> by, Slot s) {
		return by.getOrDefault(s, List.of()).size();
	}

	/** Worn clothes, no shoes or scarf. */
	List<Candidate> clothes() {
		List<Candidate> l = new ArrayList<>(5);
		for (Candidate c : new Candidate[] { outer, mid, top, bottom, dress }) {
			if (c != null) {
				l.add(c);
			}
		}
		return l;
	}

	/** The pieces formality is judged on (FRM-02): clothes and shoes. */
	List<Candidate> core() {
		List<Candidate> l = clothes();
		if (shoes != null) {
			l.add(shoes);
		}
		return l;
	}

	/** Ids of the pieces that make an outfit "the same" (H11): everything but the scarf. */
	Set<UUID> coreIds() {
		Set<UUID> ids = new HashSet<>();
		core().forEach(c -> ids.add(c.id()));
		return ids;
	}

	/** The inner upper pieces (top and middle layer, or the dress). */
	List<Candidate> inners() {
		List<Candidate> l = new ArrayList<>(2);
		for (Candidate c : new Candidate[] { mid, top, dress }) {
			if (c != null) {
				l.add(c);
			}
		}
		return l;
	}

	// Derived values several rules read; an outfit is scored many times over in best(), so they are kept.
	private Double formality;
	private Map<StyleFamily, Double> families;
	private StyleFamily style;
	private FormalityRules.Spread spread;

	double formality() {
		if (formality == null) {
			formality = core().stream().mapToDouble(c -> c.traits().formality()).average().orElse(0);
		}
		return formality;
	}

	/** The family with the largest summed score over the pieces, or null when no piece names one. */
	StyleFamily style() {
		if (families == null) {
			families();
		}
		return style;
	}

	Map<StyleFamily, Double> families() {
		if (families == null) {
			Map<StyleFamily, Double> sum = new EnumMap<>(StyleFamily.class);
			for (Candidate c : core()) {
				c.traits().styleFamilies().forEach((f, v) -> sum.merge(f, v, Double::sum));
			}
			families = sum;
			style = sum.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
		}
		return families;
	}

	FormalityRules.Spread spread() {
		if (spread == null) {
			spread = FormalityRules.spread(this);
		}
		return spread;
	}

	boolean street() {
		StyleFamily s = style();
		return s == StyleFamily.STREET || s == StyleFamily.CITYBOY;
	}

	boolean y2k() {
		return items.stream().anyMatch(c -> Kinds.is(c, Kinds.Y2K));
	}

	/** An outer the wearer can open: a READ openFront false says it cannot (WX-14). */
	boolean openOuter() {
		return outer != null && Boolean.TRUE.equals(outer.traits().openFront().value());
	}

	/** Something to take off when the afternoon warms up (H6, W4). */
	boolean removableLayer() {
		for (Candidate c : new Candidate[] { outer, mid }) {
			if (c != null && !(sure(c.traits().openFront()) && Boolean.FALSE.equals(c.traits().openFront().value()))) {
				return true;
			}
		}
		return false;
	}

	// ---- shared garment readings ----

	static Integer lv(Candidate c) {
		return c == null ? null : c.traits().lengthLevel().value();
	}

	/** READ or INFERRED: a value a rule may reject over (the work unit: never over DEFAULT or unknown). */
	static boolean sure(Traced<?> t) {
		return t.known() && t.provenance() != Provenance.DEFAULT;
	}

	static boolean sureWarmth(Candidate c, Warmth w) {
		return c != null && sure(c.traits().warmth()) && c.traits().warmth().value() == w;
	}

	/** Thickness for comparisons, null when it is only the MEDIUM default. */
	static Integer warmthRank(Candidate c) {
		if (c == null) {
			return null;
		}
		Traced<Warmth> w = c.traits().warmth();
		return sure(w) ? w.value().ordinal() : null;
	}

}
