package com.aifashion.styling.domain.engine;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every number the engine uses (STYLE-RULES §0: one place to tune). The application layer reads
 * style/engine-weights.csv, engine-rules.csv and occasions.csv and builds this; the rule code holds no score numbers.
 *
 * @param weights key → value: dimension weights and caps, θ, floor, MMR, and rule boundaries ("C6.deMin")
 * @param rules rule id → dimension, start points and the one-line Korean note for explanations
 * @param occasions formality range per occasion (F2)
 * @param midWords sub-type words of the clo table's MID slot: a second top with one of these is the middle layer
 */
public record EngineTables(Map<String, Double> weights, Map<String, Rule> rules, Map<Occasion, Range> occasions,
		List<String> midWords) {

	public record Rule(String id, Dimension dimension, double points, String noteKo) {
	}

	public record Range(double min, double max) {
	}

	public EngineTables {
		// Interned keys: the rules look numbers up by literal for every outfit, and an interned key matches a literal
		// by reference instead of character by character.
		Map<String, Double> w = new HashMap<>();
		weights.forEach((k, v) -> w.put(k.intern(), v));
		weights = Map.copyOf(w);
		Map<String, Rule> r = new HashMap<>();
		rules.forEach((k, v) -> r.put(k.intern(), v));
		rules = Map.copyOf(r);
		Map<Occasion, Range> copy = new EnumMap<>(Occasion.class);
		copy.putAll(occasions);
		for (Occasion o : Occasion.values()) {
			if (!copy.containsKey(o)) {
				throw new IllegalStateException("occasions table has no row for " + o);
			}
		}
		occasions = Map.copyOf(copy);
		midWords = midWords.stream().map(word -> word.toLowerCase(Locale.ROOT)).toList();
	}

	/** A number from engine-weights.csv; a missing key is a broken table, not a zero. */
	public double w(String key) {
		Double v = weights.get(key);
		if (v == null) {
			throw new IllegalStateException("engine-weights.csv has no key " + key);
		}
		return v;
	}

	public Rule rule(String id) {
		Rule r = rules.get(id);
		if (r == null) {
			throw new IllegalStateException("engine-rules.csv has no rule " + id);
		}
		return r;
	}

	public double points(String id) {
		return rule(id).points();
	}

	public Range range(Occasion o) {
		return occasions.get(o);
	}

}
