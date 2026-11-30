package com.aifashion.styling.domain.engine;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * An outfit the engine scored.
 *
 * @param score S, 0–1, after the wear-history adjustments (P3–P5); 0 when a dimension fell under the floor
 * @param dimensions each dimension's 0–1 score; WEATHER is missing when there was no weather
 * @param reasonKo the notes of the two rules that raised the score most, joined with " · "
 */
public record ScoredOutfit(List<Candidate> items, double score, Map<Dimension, Double> dimensions, List<RuleHit> hits,
		String reasonKo) {

	public ScoredOutfit {
		items = List.copyOf(items);
		Map<Dimension, Double> copy = new EnumMap<>(Dimension.class);
		copy.putAll(dimensions);
		dimensions = Collections.unmodifiableMap(copy);
		hits = List.copyOf(hits);
	}

}
