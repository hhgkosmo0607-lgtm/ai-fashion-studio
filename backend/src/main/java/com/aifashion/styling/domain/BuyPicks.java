package com.aifashion.styling.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "살 만한 것" (docs/PLAN-CLOSET.md §1 ③): the new items of a set's BUY looks, the one that makes the most looks first.
 */
public final class BuyPicks {

	/** @param positions the looks this item is in */
	public record Pick(OutfitItem item, List<Integer> positions) {
	}

	private BuyPicks() {
	}

	public static List<Pick> of(List<ClosetLook> looks, WardrobeSnapshot wardrobe) {
		Map<String, OutfitItem> items = new LinkedHashMap<>();
		Map<String, List<Integer>> positions = new LinkedHashMap<>();
		for (ClosetLook look : looks) {
			if (look.group() != ClosetLook.Group.BUY) {
				continue;
			}
			for (OutfitItem item : look.newItems(wardrobe)) {
				String key = ClosetLook.key(item);
				items.putIfAbsent(key, item);
				positions.computeIfAbsent(key, k -> new ArrayList<>()).add(look.position());
			}
		}
		return items.entrySet().stream()
			.map(e -> new Pick(e.getValue(), List.copyOf(positions.get(e.getKey()))))
			// more looks first; among equals a wishlist garment (the user already wants it) before a described one
			.sorted(Comparator.comparingInt((Pick p) -> -p.positions().size()).thenComparing(p -> p.item().fromWardrobe() ? 0 : 1))
			.toList();
	}

}
