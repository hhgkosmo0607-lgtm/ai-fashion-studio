package com.aifashion.styling.domain.engine;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Everything the engine may combine.
 *
 * @param vetoed combinations the user asked never to see again (H12): an outfit holding all of one set is out
 */
public record Wardrobe(List<Candidate> items, PairStats pairs, Set<Set<UUID>> vetoed) {

	public Wardrobe {
		items = List.copyOf(items);
		pairs = pairs == null ? PairStats.EMPTY : pairs;
		Set<Set<UUID>> copy = new HashSet<>();
		if (vetoed != null) {
			vetoed.forEach(v -> copy.add(Set.copyOf(v)));
		}
		vetoed = Set.copyOf(copy);
	}

}
