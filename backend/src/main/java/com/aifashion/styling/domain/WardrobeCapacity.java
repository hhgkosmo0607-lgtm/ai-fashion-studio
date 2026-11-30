package com.aifashion.styling.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Can the wardrobe mode produce six different outfits at all? Answering before the AI call saves a wasted run.
 */
public final class WardrobeCapacity {

	public static final int OUTFITS = 6;

	public sealed interface Result {

		record Enough(long combinations) implements Result {
		}

		/** @param missing what to add, e.g. "BOTTOM" */
		record Insufficient(long combinations, List<String> missing) implements Result {
		}

	}

	public Result check(WardrobeSnapshot wardrobe, UUID anchorGarmentId, boolean includeWishlist) {
		Slot anchorSlot = wardrobe.find(anchorGarmentId).map(WardrobeSnapshot.Entry::slot).orElse(null);
		long tops = count(wardrobe, Slot.TOP, anchorGarmentId, includeWishlist, anchorSlot);
		long bottoms = count(wardrobe, Slot.BOTTOM, anchorGarmentId, includeWishlist, anchorSlot);
		long dresses = count(wardrobe, Slot.DRESS, anchorGarmentId, includeWishlist, anchorSlot);
		long extras = 1 + count(wardrobe, Slot.SHOES, anchorGarmentId, includeWishlist, anchorSlot);
		if (anchorSlot != Slot.OUTER) {
			// a non-outer anchor fixes its own slot; outerwear then adds variety
			extras *= 1 + count(wardrobe, Slot.OUTER, anchorGarmentId, includeWishlist, anchorSlot);
		}
		long combinations = (tops * bottoms + dresses) * extras;
		if (combinations >= OUTFITS) {
			return new Result.Enough(combinations);
		}
		List<String> missing = new ArrayList<>();
		if (tops < 2 && anchorSlot != Slot.TOP) {
			missing.add("TOP");
		}
		if (bottoms < 2 && anchorSlot != Slot.BOTTOM) {
			missing.add("BOTTOM");
		}
		if (extras < 2) {
			missing.add("SHOES");
		}
		return new Result.Insufficient(combinations, missing);
	}

	private static long count(WardrobeSnapshot w, Slot slot, UUID anchor, boolean includeWishlist, Slot anchorSlot) {
		if (slot == anchorSlot) {
			return 1;
		}
		return w.entries().stream()
			.filter(e -> e.slot() == slot && !e.archived() && (e.owned() || includeWishlist) && !e.id().equals(anchor))
			.count();
	}

}
