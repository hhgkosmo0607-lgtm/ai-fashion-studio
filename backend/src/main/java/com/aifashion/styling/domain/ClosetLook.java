package com.aifashion.styling.domain;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One closet look (docs/PLAN-CLOSET.md): an outfit shown as garment cards.
 *
 * @param group OWNED = only clothes the user has; BUY = the user's clothes plus one or two items not owned yet
 *        (a wishlist garment or an item the AI describes)
 * @param why one line: why the pieces work together
 * @param withThis BUY only: what the new item adds that the user's clothes alone could not ("" for OWNED)
 * @param rating the user's verdict, null until given (the PLAN §4 measure)
 */
public record ClosetLook(Group group, int position, String titleKo, String why, String withThis,
		List<PaletteColor> palette, List<OutfitItem> items, Rating rating) {

	public enum Group { OWNED, BUY }

	public enum Rating { LIKE, DISLIKE }

	public ClosetLook {
		Objects.requireNonNull(group);
		if (position < 1) {
			throw new IllegalArgumentException("position starts at 1");
		}
		titleKo = titleKo == null ? "" : titleKo.strip();
		why = why == null ? "" : why.strip();
		withThis = withThis == null ? "" : withThis.strip();
		palette = List.copyOf(palette == null ? List.of() : palette);
		items = List.copyOf(items);
	}

	public ClosetLook rated(Rating newRating) {
		return new ClosetLook(group, position, titleKo, why, withThis, palette, items, newRating);
	}

	/** Same items in the same slots, whatever the order or the wording of titles. */
	public Set<String> signature() {
		return items.stream().map(ClosetLook::key).collect(Collectors.toSet());
	}

	/** The wardrobe garments of the look, what "wearing the same thing again" compares. */
	public Set<java.util.UUID> garmentIds() {
		return items.stream().filter(OutfitItem::fromWardrobe).map(OutfitItem::garmentId).collect(Collectors.toSet());
	}

	/** A wardrobe item by its id; a described item by its slot and name. */
	public static String key(OutfitItem item) {
		return item.slot() + ":" + (item.fromWardrobe() ? item.garmentId().toString()
				: item.suggestion().descriptionKo().strip().toLowerCase());
	}

	/** Items the user does not own: described suggestions and wishlist garments. */
	public List<OutfitItem> newItems(WardrobeSnapshot wardrobe) {
		return items.stream()
			.filter(i -> !i.fromWardrobe() || wardrobe.find(i.garmentId()).map(e -> !e.owned()).orElse(false))
			.toList();
	}

}
