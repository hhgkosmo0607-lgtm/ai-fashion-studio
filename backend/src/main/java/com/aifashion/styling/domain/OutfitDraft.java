package com.aifashion.styling.domain;

import java.util.List;
import java.util.Objects;

/**
 * An outfit as proposed (by the AI or edited by the user), before it is accepted into a styling request.
 */
public record OutfitDraft(int position, String titleKo, String titleEn, String concept, ModelSlot modelSlot,
		List<OutfitItem> items, List<PaletteColor> palette, String rationale) {

	public OutfitDraft {
		if (position < 1 || position > 6) {
			throw new IllegalArgumentException("position must be 1..6");
		}
		Objects.requireNonNull(titleKo);
		titleEn = titleEn == null ? "" : titleEn;
		concept = concept == null ? "" : concept;
		modelSlot = modelSlot == null ? ModelSlot.PRIMARY : modelSlot;
		items = List.copyOf(items);
		palette = List.copyOf(palette == null ? List.of() : palette);
		rationale = rationale == null ? "" : rationale;
	}

	public OutfitDraft withItems(List<OutfitItem> newItems) {
		return new OutfitDraft(position, titleKo, titleEn, concept, modelSlot, newItems, palette, rationale);
	}

}
