package com.aifashion.styling.domain.engine.buy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.engine.Candidate;
import com.aifashion.styling.domain.engine.Context;
import com.aifashion.styling.domain.engine.EngineTables;
import com.aifashion.styling.domain.engine.ScoredOutfit;
import com.aifashion.styling.domain.engine.StyleEngine;
import com.aifashion.styling.domain.engine.Wardrobe;
import com.aifashion.styling.domain.traits.color.Ciede2000;
import com.aifashion.styling.domain.traits.color.ColorTraits;
import com.aifashion.styling.domain.traits.color.Lab;

/**
 * "이걸 사면" by the rules (SR-6, STYLE-RULES §6, BUY-01/06): a candidate is worth the good outfits it adds to the
 * wardrobe, ΔN, counted only over the outfits that hold it and scored by the same engine as the morning look. Pure:
 * same wardrobe, candidates and context, same answer.
 */
public final class BuyAdvisor {

	/** Capsule rule (FORMULAS §4 BUY): a pick must be in at least three good outfits. */
	static final double MIN_GAIN = 3.0;

	/** BUY-06: an outfit the user can already wear with a near twin of the candidate counts this much. */
	static final double TWIN_WEIGHT = 0.2;

	/** A template is left out when the user owns the same kind within this colour difference (ΔE00). */
	static final double OWNED_DE = 10.0;

	/** The looser colour difference of a near twin for BUY-06: the outfit would look nearly the same. */
	static final double TWIN_DE = 20.0;

	static final int LOOKS = 2;

	/**
	 * @param gain ΔN, twin outfits counted at {@link #TWIN_WEIGHT}
	 * @param good the good outfits that hold the candidate, best first
	 */
	public record Value(BuyCandidate candidate, double gain, List<ScoredOutfit> good) {
	}

	/** @param looks two good, different outfits that hold the candidate */
	public record Pick(BuyCandidate candidate, double gain, List<ScoredOutfit> looks) {
	}

	private final StyleEngine engine;
	private final EngineTables t;

	public BuyAdvisor(StyleEngine engine, EngineTables tables) {
		this.engine = engine;
		this.t = tables;
	}

	/** Templates the user has no similar garment for: same slot, same kind word and ΔE00 < 10. */
	public List<BuyCandidate> notOwned(List<BuyCandidate> templates, Wardrobe owned) {
		return templates.stream().filter(c -> twins(c, owned, OWNED_DE).isEmpty()).toList();
	}

	/**
	 * The candidate to show: a wishlist garment with ΔN ≥ 3 first (the largest), else the template with the largest
	 * ΔN ≥ 3; ties by formula count, then the seeded hash. Empty when none reaches 3.
	 *
	 * @param owned the user's own garments only
	 */
	public Optional<Pick> pick(List<BuyCandidate> candidates, Wardrobe owned, Context context) {
		List<Value> passed = ranked(values(candidates, owned, context), context).stream()
			.filter(v -> v.good().size() >= LOOKS)
			.toList();
		if (passed.isEmpty()) {
			return Optional.empty();
		}
		Value best = passed.getFirst();
		return Optional.of(new Pick(best.candidate(), best.gain(), varied(best, context)));
	}

	/**
	 * The values with ΔN ≥ 3, in the order {@link #pick} prefers them: wishlist first, then the largest ΔN, the
	 * formula count and the seeded hash. "코디 짜기" (SR-7) takes the first few of this order.
	 */
	public List<Value> ranked(List<Value> values, Context context) {
		return values.stream()
			.filter(v -> v.gain() >= MIN_GAIN)
			.sorted(Comparator.comparing((Value v) -> !v.candidate().wishlist())
				.thenComparing(Comparator.comparingDouble(Value::gain).reversed())
				.thenComparing(Comparator.comparingInt((Value v) -> v.candidate().formulaCount()).reversed())
				.thenComparingLong(v -> mix(context.seed() ^ v.candidate().garment().id().getMostSignificantBits())))
			.toList();
	}

	/** Each candidate's ΔN, in the order given. Candidates are independent, so they are valued in parallel. */
	public List<Value> values(List<BuyCandidate> candidates, Wardrobe owned, Context context) {
		return candidates.parallelStream().map(c -> value(c, owned, context)).toList();
	}

	Value value(BuyCandidate candidate, Wardrobe owned, Context context) {
		Candidate x = candidate.garment();
		List<Candidate> twins = twins(candidate, owned, TWIN_DE);
		double theta = t.w("theta");
		double gain = 0;
		List<ScoredOutfit> good = new ArrayList<>();
		for (List<Candidate> outfit : outfits(x, owned.items())) {
			Optional<ScoredOutfit> s = engine.score(outfit, context);
			if (s.isEmpty() || s.get().score() < theta) {
				continue;
			}
			good.add(s.get());
			gain += wearableWithTwin(outfit, x, twins, context, theta) ? TWIN_WEIGHT : 1.0;
		}
		good.sort(Comparator.comparingDouble(ScoredOutfit::score).reversed()
			.thenComparingLong(o -> hash(context.seed(), o.items())));
		return new Value(candidate, gain, List.copyOf(good));
	}

	/** BUY-06: the same outfit with an owned near twin in place of the candidate is already good. */
	private boolean wearableWithTwin(List<Candidate> outfit, Candidate x, List<Candidate> twins, Context context,
			double theta) {
		for (Candidate twin : twins) {
			List<Candidate> swapped = outfit.stream().map(c -> c == x ? twin : c).toList();
			if (engine.score(swapped, context).filter(s -> s.score() >= theta).isPresent()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Every outfit that holds x and otherwise owned garments: (top + bottom | dress) + shoes, with or without one
	 * outer. Middle layers, scarves and bags are left out: the value is about the core pieces.
	 */
	private static List<List<Candidate>> outfits(Candidate x, List<Candidate> owned) {
		Slot slot = x.traits().slot();
		if (slot != Slot.TOP && slot != Slot.BOTTOM && slot != Slot.DRESS && slot != Slot.SHOES
				&& slot != Slot.OUTER) {
			return List.of();
		}
		List<Candidate> tops = slot == Slot.TOP ? List.of(x) : of(owned, Slot.TOP);
		List<Candidate> bottoms = slot == Slot.BOTTOM ? List.of(x) : of(owned, Slot.BOTTOM);
		List<Candidate> shoes = slot == Slot.SHOES ? List.of(x) : of(owned, Slot.SHOES);
		List<Candidate> outers = new ArrayList<>();
		if (slot == Slot.OUTER) {
			outers.add(x);
		}
		else {
			outers.addAll(of(owned, Slot.OUTER));
			outers.add(null);
		}
		List<List<Candidate>> bases = new ArrayList<>();
		if (slot != Slot.DRESS) {
			for (Candidate top : tops) {
				for (Candidate bottom : bottoms) {
					bases.add(List.of(top, bottom));
				}
			}
		}
		if (slot != Slot.TOP && slot != Slot.BOTTOM) {
			for (Candidate dress : slot == Slot.DRESS ? List.of(x) : of(owned, Slot.DRESS)) {
				bases.add(List.of(dress));
			}
		}
		List<List<Candidate>> out = new ArrayList<>();
		for (List<Candidate> base : bases) {
			for (Candidate shoe : shoes) {
				for (Candidate outer : outers) {
					List<Candidate> outfit = new ArrayList<>(base);
					outfit.add(shoe);
					if (outer != null) {
						outfit.add(outer);
					}
					out.add(outfit);
				}
			}
		}
		return out;
	}

	private static List<Candidate> of(List<Candidate> items, Slot slot) {
		return items.stream().filter(c -> c.traits().slot() == slot).toList();
	}

	/** Owned garments of the same slot and kind word whose main colour is within {@code maxDe}. */
	private static List<Candidate> twins(BuyCandidate candidate, Wardrobe owned, double maxDe) {
		Candidate x = candidate.garment();
		Lab lab = primary(x);
		if (candidate.kind().isEmpty() || lab == null) {
			return List.of();
		}
		List<Candidate> out = new ArrayList<>();
		for (Candidate c : owned.items()) {
			if (c.id().equals(x.id()) || c.traits().slot() != x.traits().slot()) {
				continue;
			}
			Lab other = primary(c);
			if (other != null && BuyCandidate.words(c.nameKo()).contains(candidate.kind())
					&& Ciede2000.deltaE(lab, other) < maxDe) {
				out.add(c);
			}
		}
		return out;
	}

	private static Lab primary(Candidate c) {
		List<ColorTraits> colors = c.traits().colors();
		return colors.stream()
			.filter(k -> k.role() == ColorTraits.Role.PRIMARY)
			.findFirst()
			.or(() -> colors.stream().findFirst())
			.map(ColorTraits::lab)
			.orElse(null);
	}

	/**
	 * MMR (λ from the engine table) over the candidate's good outfits: the best one, then the one that is good and
	 * shares least with it. The candidate itself is in both, so it is left out of the likeness.
	 */
	private List<ScoredOutfit> varied(Value v, Context context) {
		List<ScoredOutfit> good = v.good();
		List<ScoredOutfit> out = new ArrayList<>();
		out.add(good.getFirst());
		double lambda = t.w("mmr.lambda");
		ScoredOutfit second = null;
		double bestValue = Double.NEGATIVE_INFINITY;
		UUID x = v.candidate().garment().id();
		for (ScoredOutfit o : good.subList(1, good.size())) {
			double value = lambda * o.score() - (1 - lambda) * similarity(good.getFirst(), o, x);
			if (value > bestValue) {
				bestValue = value;
				second = o;
			}
		}
		out.add(second);
		return out;
	}

	/** Shared garments, weighted as the engine weighs them (sim.* in engine-weights.csv). */
	private double similarity(ScoredOutfit a, ScoredOutfit b, UUID except) {
		double sim = 0;
		for (Candidate c : a.items()) {
			if (c.id().equals(except) || b.items().stream().noneMatch(o -> o.id().equals(c.id()))) {
				continue;
			}
			sim += switch (c.traits().slot()) {
				case TOP, MID_LAYER -> t.w("sim.top");
				case BOTTOM -> t.w("sim.bottom");
				case DRESS -> t.w("sim.top") + t.w("sim.bottom");
				case SHOES -> t.w("sim.shoes");
				case OUTER -> t.w("sim.outer");
				default -> 0.0;
			};
		}
		return sim;
	}

	private static long hash(long seed, List<Candidate> items) {
		long h = mix(seed);
		for (UUID id : items.stream().map(Candidate::id).sorted().toList()) {
			h = mix(h ^ id.getMostSignificantBits());
			h = mix(h ^ id.getLeastSignificantBits());
		}
		return h;
	}

	/** SplitMix64, as the engine's seeded tie order. */
	private static long mix(long z) {
		z += 0x9E3779B97F4A7C15L;
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		return z ^ (z >>> 31);
	}

}
