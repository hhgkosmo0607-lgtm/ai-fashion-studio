package com.aifashion.styling.domain.engine;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Likes and dislikes per garment pair: an outfit-level rating goes to its pairs (P1).
 *
 * @param likesDislikes pair → {likes, dislikes}
 */
public record PairStats(Map<Set<UUID>, int[]> likesDislikes) {

	public static final PairStats EMPTY = new PairStats(Map.of());

	public PairStats {
		Map<Set<UUID>, int[]> copy = new HashMap<>();
		likesDislikes.forEach((k, v) -> copy.put(Set.copyOf(k), v.clone()));
		likesDislikes = Map.copyOf(copy);
	}

	Optional<int[]> of(UUID a, UUID b) {
		return Optional.ofNullable(likesDislikes.get(Set.of(a, b)));
	}

}
