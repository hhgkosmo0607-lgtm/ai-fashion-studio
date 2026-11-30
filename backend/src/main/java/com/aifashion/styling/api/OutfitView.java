package com.aifashion.styling.api;

import java.util.List;
import java.util.UUID;

public record OutfitView(UUID id, int position, String titleKo, String titleEn, String concept, String modelSlot,
		String status, int revision, boolean assetsStale, List<Item> items, List<Color> palette, String rationale,
		List<Layering> layering) {

	public record Layering(UUID innerGarmentId, UUID outerGarmentId, String verdict, List<String> reasons,
			List<String> notes) {
	}

	/** Either {@code garmentId} (wardrobe) or the suggestion fields are set. */
	public record Item(String slot, UUID garmentId, boolean anchor, String descriptionKo, String descriptionEn,
			String colorNameKo, String hex, String material) {
	}

	public record Color(String nameKo, String nameEn, String hex) {
	}

}
