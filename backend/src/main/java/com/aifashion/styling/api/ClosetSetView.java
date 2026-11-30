package com.aifashion.styling.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A closet set for the app (docs/PLAN-CLOSET.md). The nested records carry the "Closet" prefix because the API description
 * names a type by its simple name: plain Look/Item/Color collided with the lookbook views and the app got their shape.
 * Garment items carry their id; the app shows them with the garment's
 * own photo from the wardrobe.
 *
 * @param kind ON_REQUEST, TODAY or PICK
 * @param status SUGGESTING, READY or FAILED
 * @param picks "살 만한 것": the new items of the BUY looks, the one in the most looks first
 * @param wornPosition the look the user wore that day, or null (TODAY)
 */
public record ClosetSetView(UUID id, String kind, LocalDate forDate, UUID anchorGarmentId, String userNotes, String status,
		UUID jobId, String notice, String failure, Instant createdAt, List<ClosetLookView> looks, List<ClosetPickView> picks, Integer wornPosition) {

	/**
	 * @param group OWNED or BUY
	 * @param rating LIKE, DISLIKE or null
	 */
	public record ClosetLookView(int position, String group, String titleKo, String why, String withThis, List<ClosetColorView> palette,
			List<ClosetItemView> items, String rating) {
	}

	/**
	 * @param garmentId a wardrobe garment, or null for an item the AI describes
	 * @param owned false for a wishlist garment and for a described item
	 */
	public record ClosetItemView(String slot, UUID garmentId, String nameKo, boolean owned, boolean anchor, String descriptionKo,
			String colorNameKo, String hex, String material) {
	}

	public record ClosetColorView(String nameKo, String hex) {
	}

	/** @param looks the positions of the looks the item makes possible */
	public record ClosetPickView(ClosetItemView item, List<Integer> looks) {
	}

}
