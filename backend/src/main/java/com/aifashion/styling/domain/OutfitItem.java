package com.aifashion.styling.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * One piece of an outfit: either a wardrobe garment (by ID only, aggregates reference each other by ID)
 * or a described suggestion.
 */
public record OutfitItem(Slot slot, UUID garmentId, SuggestedItem suggestion, boolean anchor) {

	public OutfitItem {
		Objects.requireNonNull(slot);
		if ((garmentId == null) == (suggestion == null)) {
			throw new IllegalArgumentException("an item is either a wardrobe garment or a suggestion");
		}
		if (anchor && garmentId == null) {
			throw new IllegalArgumentException("the anchor is always a wardrobe garment");
		}
	}

	public static OutfitItem wardrobe(Slot slot, UUID garmentId, boolean anchor) {
		return new OutfitItem(slot, garmentId, null, anchor);
	}

	public static OutfitItem suggested(Slot slot, SuggestedItem suggestion) {
		return new OutfitItem(slot, null, suggestion, false);
	}

	public boolean fromWardrobe() {
		return garmentId != null;
	}

}
