package com.aifashion.quality.api;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/**
 * Everything the judge needs, passed in so quality never reaches into generation (generation → quality only).
 *
 * @param anchorHex confirmed primary color of the anchor garment
 * @param anchorDetails confirmed construction details, each checked yes/no (C2)
 * @param fullBody outfit shots must show the whole figure with room to crop (K1); covers need not
 */
public record EvaluationInput(UUID assetId, Path image, Path modelReference, Path garmentReference, String anchorName,
		String anchorHex, String anchorMaterial, List<String> anchorDetails, String outfitDescription, String sceneMood,
		boolean fullBody) {

	public EvaluationInput {
		anchorDetails = List.copyOf(anchorDetails);
	}

}
