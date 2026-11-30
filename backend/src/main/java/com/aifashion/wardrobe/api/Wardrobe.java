package com.aifashion.wardrobe.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * What other modules may ask the wardrobe.
 */
public interface Wardrobe {

	/** Stores a captured garment (wishlist), or returns the existing one for a byte-identical upload (G3). */
	GarmentView uploadCapture(byte[] bytes, String sourceNote);

	/** Stores a garment the user owns (e.g. "옷장" in Telegram), or returns the existing one for the same file. */
	GarmentView registerOwned(byte[] bytes, String sourceNote);

	Optional<GarmentView> find(UUID garmentId);

	/** Stores a size chart screenshot (normalized PNG) with the garment and returns it. */
	GarmentImageRef addSizeChart(UUID garmentId, byte[] bytes);

	Optional<GarmentImageRef> image(UUID imageId);

	/** Active and not archived: the pool the wardrobe styling mode may draw from. */
	List<GarmentView> activeGarments();

	/**
	 * Keeps an item the AI described as a wishlist garment without a photo (a color swatch stands in). Asking again for
	 * the same name and color returns the garment made the first time.
	 *
	 * @param hex the item's color, "#RRGGBB"; anything else gives a neutral swatch
	 */
	GarmentView addDescribed(String nameKo, GarmentCategory category, String hex, String sourceNote);

	/** Called when the user confirms an analysis: the garment becomes usable for styling. */
	void activate(UUID garmentId, GarmentCategory category);

}
