package com.aifashion.styling.domain.engine;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import com.aifashion.styling.domain.Slot;

/**
 * The style rule engine (STYLE-RULES §1): filter garments, enumerate outfits, drop banned ones, score six
 * dimensions, pick a varied few and explain each in one line. Pure: same wardrobe, context and seed, same answer.
 */
public final class StyleEngine {

	private static final List<Dimension> RULE_DIMENSIONS = List.of(Dimension.COLOR, Dimension.SILHOUETTE,
			Dimension.FORMALITY, Dimension.TEXTILE, Dimension.WEATHER);

	private final EngineTables t;
	private final Map<Dimension, Double> withWeather;
	private final Map<Dimension, Double> withoutWeather;
	private final Map<Dimension, Double> pairWeights;

	public StyleEngine(EngineTables tables) {
		this.t = tables;
		this.withWeather = weights(List.of(Dimension.values()));
		this.withoutWeather = weights(List.of(Dimension.COLOR, Dimension.SILHOUETTE, Dimension.FORMALITY,
				Dimension.TEXTILE, Dimension.PREFERENCE));
		this.pairWeights = weights(List.of(Dimension.COLOR, Dimension.SILHOUETTE, Dimension.FORMALITY,
				Dimension.TEXTILE));
	}

	private static final Map<Dimension, String> CAP_KEYS = keys("cap.");
	private static final Map<Dimension, String> WEIGHT_KEYS = keys("weight.");

	private static Map<Dimension, String> keys(String prefix) {
		Map<Dimension, String> m = new EnumMap<>(Dimension.class);
		for (Dimension d : Dimension.values()) {
			m.put(d, prefix + d.name());
		}
		return m;
	}

	/**
	 * One outfit's evaluation. The public ScoredOutfit (with its explanation) is only built for the outfits returned:
	 * best() evaluates tens of thousands.
	 */
	private record Eval(Look look, double score, Map<Dimension, Double> dims, Hits hits,
			Map<Dimension, Double> weights) {
	}

	/** A good outfit with its tie bucket (score / tie width) and seeded tie order, for picking. */
	private record Scored(Eval eval, long hash, long bucket) {

		Look look() {
			return eval.look();
		}

		double score() {
			return eval.score();
		}

	}

	/** What the history rules need to know about the whole wardrobe. */
	private record Stats(PairStats pairs, Map<UUID, LocalDate> lastWorn, Double medianWear) {
	}

	/**
	 * One outfit's score; empty when a ban (H1–H10, H11 with the full 14 days) rejects it. H6 and H12 need the
	 * wardrobe and are only checked by {@link #best}.
	 */
	public Optional<ScoredOutfit> score(List<Candidate> outfit, Context context) {
		Optional<Look> look = Look.of(outfit, t.midWords());
		if (look.isEmpty() || ban(look.get(), context) != null) {
			return Optional.empty();
		}
		Stats stats = new Stats(PairStats.EMPTY, lastWorn(outfit, context), null);
		return Optional.of(outfit(evaluate(look.get(), context, stats)));
	}

	/** The rule that rejects the outfit, or empty; for tests and diagnostics. */
	Optional<String> banOf(List<Candidate> outfit, Context context) {
		Optional<Look> look = Look.of(outfit, t.midWords());
		return look.isEmpty() ? Optional.of("H1") : Optional.ofNullable(ban(look.get(), context));
	}

	private String ban(Look look, Context ctx) {
		String b = Bans.look(look, ctx, t, false, Set.of());
		if (b != null) {
			return b;
		}
		Map<UUID, Candidate> known = new HashMap<>();
		look.items.forEach(c -> known.put(c.id(), c));
		return wornWithin(look, ctx, (int) t.w("H11.days"), known) ? "H11" : null;
	}

	/**
	 * Up to k good (S ≥ θ), different outfits, best first; fewer when fewer pass, empty when none does (the caller
	 * says "오늘은 만들 수 없어요").
	 */
	public List<ScoredOutfit> best(Wardrobe wardrobe, Context context, int k) {
		Map<UUID, Candidate> known = new HashMap<>();
		List<Candidate> tops = new ArrayList<>();
		List<Candidate> mids = new ArrayList<>();
		List<Candidate> bottoms = new ArrayList<>();
		List<Candidate> dresses = new ArrayList<>();
		List<Candidate> shoes = new ArrayList<>();
		List<Candidate> outers = new ArrayList<>();
		List<Candidate> scarves = new ArrayList<>();
		// A scarf only earns points in the cold (W6), so it is only tried then; otherwise it would only multiply work.
		boolean scarfWeather = context.weather() != null && context.designTempC() <= t.w("W6.cold");
		// Beanie and gloves likewise only in the deep cold (K3), as the one extra in place of a scarf.
		boolean deepCold = context.weather() != null && context.designTempC() <= t.w("K3.cold");
		List<Candidate> coldAccessories = new ArrayList<>();
		UUID anchorId = context.mustInclude();
		Candidate anchor = null;

		// ① garment by garment
		for (Candidate c : wardrobe.items()) {
			known.put(c.id(), c);
			if (Bans.item(c, context, t) != null) {
				continue;
			}
			boolean isAnchor = c.id().equals(anchorId);
			if (isAnchor) {
				anchor = c;
			}
			Slot slot = c.traits().slot();
			// a chosen scarf, beanie or gloves is worn whatever the weather: the user asked for it
			if (Kinds.scarf(c)) {
				if (scarfWeather || isAnchor) {
					scarves.add(c);
				}
				continue;
			}
			if (Kinds.coldAccessory(c)) {
				if (deepCold || isAnchor) {
					coldAccessories.add(c);
				}
				continue;
			}
			switch (slot) {
				case TOP -> {
					tops.add(c);
					if (Kinds.mid(c, t.midWords())) {
						mids.add(c);
					}
				}
				case MID_LAYER -> mids.add(c);
				case BOTTOM -> bottoms.add(c);
				case DRESS -> dresses.add(c);
				case SHOES -> shoes.add(c);
				case OUTER -> outers.add(c);
				default -> {
				}
			}
		}
		boolean layerAlternative = !outers.isEmpty() || !mids.isEmpty();
		Stats stats = new Stats(wardrobe.pairs(), lastWorn(wardrobe.items(), context), medianWear(wardrobe.items()));

		// ② the inner outfit first (top [+ mid] + bottom, or dress [+ mid]), pruned on its own score (GEN-06)
		List<Look> bases = new ArrayList<>();
		for (Candidate top : tops) {
			for (Candidate bottom : bottoms) {
				bases.add(new Look(null, null, top, bottom, null, null, null));
				if (!Kinds.mid(top, t.midWords())) {
					for (Candidate mid : mids) {
						bases.add(new Look(null, mid, top, bottom, null, null, null));
					}
				}
			}
		}
		for (Candidate dress : dresses) {
			bases.add(new Look(null, null, null, null, dress, null, null));
			for (Candidate mid : mids) {
				bases.add(new Look(null, mid, null, null, dress, null, null));
			}
		}

		List<Candidate> outerOptions = new ArrayList<>(outers);
		outerOptions.add(null);
		List<Candidate> scarfOptions = new ArrayList<>(scarves);
		scarfOptions.addAll(coldAccessories);
		scarfOptions.add(null);

		// The chosen garment fixes its own place, so only outfits that hold it are enumerated (fewer, not more).
		if (anchorId != null) {
			if (anchor == null) {
				return List.of();
			}
			Candidate a = anchor;
			if (scarves.contains(a) || coldAccessories.contains(a)) {
				scarfOptions = List.of(a);
			}
			else if (shoes.contains(a)) {
				shoes = List.of(a);
			}
			else if (outers.contains(a)) {
				outerOptions = List.of(a);
			}
			else {
				// a top may be worn as the top or over one as the middle layer: keep every base it is in
				bases.removeIf(b -> b.top != a && b.mid != a && b.bottom != a && b.dress != a);
			}
		}
		List<Candidate> shoeOptions = shoes;
		List<Candidate> outerChoices = outerOptions;
		List<Candidate> extraChoices = scarfOptions;

		// ③ ④ add shoes, outer and scarf; ban, then score. Only the good ones are kept (⑤ picks among S ≥ θ).
		// Bases are independent and the engine is pure, so they run in parallel; toList() keeps the base order, so
		// the answer does not depend on threads.
		double theta = t.w("theta");
		double prune = t.w("prune.pair");
		double tie = t.w("mmr.tie");
		List<Scored> good = new ArrayList<>(bases.parallelStream()
			.filter(base -> pairScore(base, context) >= prune)
			.flatMap(base -> {
				List<Scored> found = new ArrayList<>();
				for (Candidate shoe : shoeOptions) {
					for (Candidate outer : outerChoices) {
						for (Candidate extra : extraChoices) {
							boolean scarf = extra != null && Kinds.scarf(extra);
							Look look = new Look(outer, base.mid, base.top, base.bottom, base.dress, shoe,
									scarf ? extra : null, extra == null || scarf ? List.of() : List.of(extra));
							if (Bans.combination(look, context, t, layerAlternative, wardrobe.vetoed()) != null) {
								continue;
							}
							Eval e = evaluate(look, context, stats);
							if (e.score() >= theta) {
								found.add(new Scored(e, hash(context.seed(), look), (long) Math.floor(e.score() / tie)));
							}
						}
					}
				}
				return found.stream();
			})
			.toList());

		// ⑤ minus recent repeats (H11: 14 days, shorter when there are few good outfits)
		int days = (int) Math.min(t.w("H11.days"), good.size() / 2);
		good.removeIf(s -> wornWithin(s.look(), context, days, known));
		// Scores within the tie width share a bucket and are ordered by the seeded hash: stable for a day, varied
		// across days.
		good.sort(Comparator.comparingLong((Scored s) -> -s.bucket()).thenComparingLong(Scored::hash));
		return pick(good, k, stats, anchor).stream().map(s -> outfit(s.eval())).toList();
	}

	// ---- scoring ----

	private ScoredOutfit outfit(Eval e) {
		return new ScoredOutfit(e.look().all(), e.score(), e.dims(), e.hits().list(), reason(e.hits(), e.weights()));
	}

	private Eval evaluate(Look look, Context ctx, Stats stats) {
		Hits hits = new Hits(t);
		Palette palette = new Palette(look, t);
		ColorRules.apply(look, palette, hits, t);
		ShapeRules.apply(look, hits, t);
		FormalityRules.apply(look, palette, ctx.occasion(), hits, t);
		TextileRules.apply(look, palette, hits, t);
		// Not in pairScore: these read the shoes and the accessories, which a top+bottom pair does not have yet.
		DetailRules.apply(look, hits, t);
		if (ctx.weather() != null) {
			WeatherRules.apply(look, ctx, hits, t);
		}

		Map<Dimension, Double> dims = new EnumMap<>(Dimension.class);
		for (Dimension d : RULE_DIMENSIONS) {
			if (d != Dimension.WEATHER || ctx.weather() != null) {
				dims.put(d, dimension(hits, d));
			}
		}
		dims.put(Dimension.PREFERENCE, preference(look, stats.pairs()));

		Map<Dimension, Double> weights = ctx.weather() != null ? withWeather : withoutWeather;
		double s = 0;
		boolean floored = false;
		double floor = t.w("floor");
		for (Map.Entry<Dimension, Double> e : dims.entrySet()) {
			s += weights.get(e.getKey()) * e.getValue();
			floored |= e.getValue() < floor;
		}
		// A dimension under the floor drops the outfit however good the rest is (STYLE-RULES §1 ④).
		s = floored ? 0.0 : history(look, ctx, stats, s, hits);
		return new Eval(look, s, dims, hits, weights);
	}

	/** s = clamp(0.5 + points / (2 cap), 0, 1). */
	private double dimension(Hits hits, Dimension d) {
		return Math.clamp(0.5 + hits.sum(d) / (2 * t.w(CAP_KEYS.get(d))), 0.0, 1.0);
	}

	/** S of the inner outfit alone, on the dimensions it can already be judged on, for pruning. */
	private double pairScore(Look base, Context ctx) {
		Hits hits = new Hits(t);
		Palette palette = new Palette(base, t);
		ColorRules.apply(base, palette, hits, t);
		ShapeRules.apply(base, hits, t);
		FormalityRules.apply(base, palette, ctx.occasion(), hits, t);
		TextileRules.apply(base, palette, hits, t);
		double s = 0;
		for (Map.Entry<Dimension, Double> e : pairWeights.entrySet()) {
			s += e.getValue() * dimension(hits, e.getKey());
		}
		return s;
	}

	/** The dimension weights in use, scaled to sum to 1 (no weather → the others share its weight). */
	private Map<Dimension, Double> weights(Iterable<Dimension> used) {
		Map<Dimension, Double> w = new EnumMap<>(Dimension.class);
		double sum = 0;
		for (Dimension d : used) {
			double v = t.w(WEIGHT_KEYS.get(d));
			w.put(d, v);
			sum += v;
		}
		for (Map.Entry<Dimension, Double> e : w.entrySet()) {
			e.setValue(e.getValue() / sum);
		}
		return Map.copyOf(w);
	}

	/** P1, P2: (likes + 1) / (likes + dislikes + 2) with a wear as half a like, averaged over garments and pairs. */
	private double preference(Look look, PairStats pairs) {
		double sum = 0;
		int n = 0;
		double wear = t.w("P2.wear");
		for (Candidate c : look.items) {
			History h = c.history();
			double likes = h.likes() + wear * h.wearCount();
			sum += (likes + 1) / (likes + h.dislikes() + 2);
			n++;
		}
		for (int i = 0; i < look.items.size() && !pairs.likesDislikes().isEmpty(); i++) {
			for (int j = i + 1; j < look.items.size(); j++) {
				Optional<int[]> ld = pairs.of(look.items.get(i).id(), look.items.get(j).id());
				if (ld.isPresent()) {
					sum += (ld.get()[0] + 1.0) / (ld.get()[0] + ld.get()[1] + 2.0);
					n++;
				}
			}
		}
		return n == 0 ? 0.5 : sum / n;
	}

	/** P3 recently worn (×0.5 inside the gap, then a fading penalty), P4 long unworn, P5 same top+bottom lately. */
	private double history(Look look, Context ctx, Stats stats, double s, Hits hits) {
		double factor = 1.0;
		double decay = 0.0;
		for (Candidate c : new Candidate[] { look.top, look.mid, look.bottom, look.dress }) {
			Long d = daysSince(c, ctx, stats);
			if (d == null) {
				continue;
			}
			double gap = c == look.bottom ? t.w("P3.bottomDays") : t.w("P3.topDays");
			if (d <= gap) {
				factor = t.w("P3.factor");
			}
			else {
				decay = Math.min(decay, t.points("P3.decay") * Math.exp(-d / t.w("P3.tau")));
			}
		}
		if (factor < 1.0) {
			hits.add("P3.recent", s * (factor - 1.0));
		}
		hits.add("P3.decay", decay);

		double fresh = 0.0;
		for (Candidate c : look.core()) {
			double bonus = 0.0;
			Long d = daysSince(c, ctx, stats);
			if (d != null) {
				bonus += t.points("P4") * Math.min(1.0, d / t.w("P4.days"));
			}
			if (stats.medianWear() != null && c.history().wearCount() < stats.medianWear() * t.w("P4.lessRatio")) {
				bonus += t.points("P4.less");
			}
			fresh = Math.max(fresh, Math.min(bonus, t.w("P4.cap")));
		}
		hits.add("P4", fresh);

		double repeat = 0.0;
		for (PastOutfit p : ctx.recent()) {
			long ago = ChronoUnit.DAYS.between(p.day(), ctx.day());
			if (ago < 0 || ago > t.w("P5.days")) {
				continue;
			}
			boolean same = look.dress != null ? p.items().contains(look.dress.id())
					: p.items().contains(look.top.id()) && p.items().contains(look.bottom.id());
			if (same) {
				repeat = t.points("P5");
				break;
			}
		}
		hits.add("P5", repeat);
		return Math.clamp(s * factor + decay + fresh + repeat, 0.0, 1.0);
	}

	private Long daysSince(Candidate c, Context ctx, Stats stats) {
		if (c == null) {
			return null;
		}
		LocalDate last = stats.lastWorn().get(c.id());
		if (last == null) {
			return null;
		}
		long d = ChronoUnit.DAYS.between(last, ctx.day());
		return d < 0 ? null : d;
	}

	/** The latest wear of each garment, from its history and the recent outfits. */
	private static Map<UUID, LocalDate> lastWorn(List<Candidate> items, Context ctx) {
		Map<UUID, LocalDate> last = new HashMap<>();
		for (Candidate c : items) {
			if (c.history().lastWorn() != null) {
				last.put(c.id(), c.history().lastWorn());
			}
		}
		Set<UUID> ids = new HashSet<>();
		items.forEach(c -> ids.add(c.id()));
		for (PastOutfit p : ctx.recent()) {
			if (p.day().isAfter(ctx.day())) {
				continue;
			}
			for (UUID id : p.items()) {
				if (ids.contains(id)) {
					last.merge(id, p.day(), (a, b) -> a.isAfter(b) ? a : b);
				}
			}
		}
		return last;
	}

	private static Double medianWear(List<Candidate> items) {
		if (items.isEmpty()) {
			return null;
		}
		List<Integer> counts = items.stream().map(c -> c.history().wearCount()).sorted().toList();
		int n = counts.size();
		return n % 2 == 1 ? counts.get(n / 2) : (counts.get(n / 2 - 1) + counts.get(n / 2)) / 2.0;
	}

	/** ⑥ the notes of the two rules that raised S most, " · " between. */
	private String reason(Hits hits, Map<Dimension, Double> weights) {
		Map<String, Double> byNote = new HashMap<>();
		for (RuleHit h : hits.list()) {
			double contribution = h.dimension() == Dimension.PREFERENCE ? h.points()
					: weights.getOrDefault(h.dimension(), 0.0) * h.points() / (2 * t.w(CAP_KEYS.get(h.dimension())));
			if (contribution > 0) {
				byNote.merge(h.noteKo(), contribution, Double::sum);
			}
		}
		List<String> notes = byNote.entrySet().stream()
			.sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
			.limit(2)
			.map(Map.Entry::getKey)
			.toList();
		return notes.isEmpty() ? t.rule("FALLBACK").noteKo() : String.join(" · ", notes);
	}

	// ---- H11 ----

	/**
	 * The same outfit was worn within the last {@code days} days: every core piece of the look was in it, and every
	 * core piece of it that the engine knows is in the look (bags and garments it does not know are ignored).
	 */
	private static boolean wornWithin(Look look, Context ctx, int days, Map<UUID, Candidate> known) {
		if (days <= 0) {
			return false;
		}
		// Built only when a past outfit is in the window: this runs for every good outfit.
		Set<UUID> ids = null;
		for (PastOutfit p : ctx.recent()) {
			long ago = ChronoUnit.DAYS.between(p.day(), ctx.day());
			if (ago < 0 || ago > days) {
				continue;
			}
			if (ids == null) {
				ids = look.coreIds();
			}
			if (!p.items().containsAll(ids)) {
				continue;
			}
			boolean extra = false;
			for (UUID id : p.items()) {
				Candidate c = known.get(id);
				if (c != null && !ids.contains(id) && core(c)) {
					extra = true;
					break;
				}
			}
			if (!extra) {
				return true;
			}
		}
		return false;
	}

	private static boolean core(Candidate c) {
		Slot s = c.traits().slot();
		return !Kinds.scarf(c) && (s == Slot.OUTER || s == Slot.TOP || s == Slot.MID_LAYER || s == Slot.BOTTOM
				|| s == Slot.DRESS || s == Slot.SHOES);
	}

	// ---- ⑤ picking ----

	/**
	 * MMR (λ 0.7) over the good outfits (GEN-07), with GEN-08 caps: a top or bottom once per list, shoes and outer
	 * twice. When no pick holds a new or little-worn garment and one could, the last pick makes room for it (VAR-08).
	 *
	 * @param anchor null, or the chosen garment: it is in every outfit, so the caps leave it out
	 */
	private List<Scored> pick(List<Scored> pool, int k, Stats stats, Candidate anchor) {
		List<Scored> selected = new ArrayList<>();
		while (selected.size() < k) {
			Scored next = bestNext(pool, selected, null, anchor);
			if (next == null) {
				break;
			}
			selected.add(next);
		}
		if (selected.size() == k && k >= 2 && selected.stream().noneMatch(s -> hasFresh(s.look(), stats))) {
			List<Scored> head = new ArrayList<>(selected.subList(0, k - 1));
			Scored fresh = bestNext(pool, head, s -> hasFresh(s.look(), stats), anchor);
			if (fresh != null) {
				head.add(fresh);
				return head;
			}
		}
		return selected;
	}

	private Scored bestNext(List<Scored> pool, List<Scored> selected, Predicate<Scored> only, Candidate anchor) {
		double lambda = t.w("mmr.lambda");
		double tie = t.w("mmr.tie");
		Scored best = null;
		double bestValue = Double.NEGATIVE_INFINITY;
		for (Scored c : pool) {
			// The pool is sorted by bucket, so no later outfit scores above this bucket's top; with similarity >= 0
			// none of them can beat the best value any more (ties keep the first, so <= is safe).
			if (lambda * (c.bucket() + 1) * tie <= bestValue) {
				break;
			}
			if (selected.contains(c) || (only != null && !only.test(c)) || !fits(c, selected, anchor)) {
				continue;
			}
			double sim = 0;
			for (Scored s : selected) {
				sim = Math.max(sim, similarity(c.look(), s.look()));
			}
			double value = lambda * c.score() - (1 - lambda) * sim;
			if (value > bestValue) {
				bestValue = value;
				best = c;
			}
		}
		return best;
	}

	private boolean fits(Scored c, List<Scored> selected, Candidate anchor) {
		int topBottom = (int) t.w("list.maxTopBottom");
		int shoesOuter = (int) t.w("list.maxShoesOuter");
		for (Candidate piece : new Candidate[] { c.look().top, c.look().mid, c.look().bottom, c.look().dress }) {
			if (piece != null && piece != anchor && uses(selected, piece) >= topBottom) {
				return false;
			}
		}
		for (Candidate piece : new Candidate[] { c.look().shoes, c.look().outer }) {
			if (piece != null && piece != anchor && uses(selected, piece) >= shoesOuter) {
				return false;
			}
		}
		return true;
	}

	private static int uses(List<Scored> selected, Candidate piece) {
		int n = 0;
		for (Scored s : selected) {
			for (Candidate c : s.look().items) {
				if (c == piece) {
					n++;
				}
			}
		}
		return n;
	}

	/** Shared garments weighted top 0.4, bottom 0.3, shoes 0.15, outer 0.15 (a dress is top and bottom). */
	private double similarity(Look a, Look b) {
		double sim = 0;
		if (a.dress != null && a.dress == b.dress) {
			sim += t.w("sim.top") + t.w("sim.bottom");
		}
		if (a.top != null && a.top == b.top) {
			sim += t.w("sim.top");
		}
		if (a.bottom != null && a.bottom == b.bottom) {
			sim += t.w("sim.bottom");
		}
		if (a.shoes != null && a.shoes == b.shoes) {
			sim += t.w("sim.shoes");
		}
		if (a.outer != null && a.outer == b.outer) {
			sim += t.w("sim.outer");
		}
		return sim;
	}

	private boolean hasFresh(Look look, Stats stats) {
		for (Candidate c : look.core()) {
			int worn = c.history().wearCount();
			if (worn == 0 || (stats.medianWear() != null && worn < stats.medianWear() * t.w("P4.lessRatio"))) {
				return true;
			}
		}
		return false;
	}

	/** Seeded order for outfits within the tie width: the seed and the sorted garment ids, mixed (SplitMix64). */
	private static long hash(long seed, Look look) {
		Set<UUID> ids = new LinkedHashSet<>();
		look.all().stream().map(Candidate::id).sorted().forEach(ids::add);
		long h = mix(seed);
		for (UUID id : ids) {
			h = mix(h ^ id.getMostSignificantBits());
			h = mix(h ^ id.getLeastSignificantBits());
		}
		return h;
	}

	private static long mix(long z) {
		z += 0x9E3779B97F4A7C15L;
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		return z ^ (z >>> 31);
	}

}
