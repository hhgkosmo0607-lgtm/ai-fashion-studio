package com.aifashion.generation.api;

import java.util.List;
import java.util.UUID;

/**
 * Everything the generation screen (S6) shows for one lookbook.
 */
public record GenerationView(UUID lookbookId, String lookbookStatus, List<Model> models, List<Look> looks,
		List<AssetView> cover, int activeJobs) {

	public record Model(UUID id, String slot, String status, String appearance, UUID selectedAssetId,
			List<AssetView> candidates) {
	}

	public record Look(UUID outfitId, int position, String titleKo, String modelSlot, UUID selectedAssetId,
			List<AssetView> assets) {
	}

}
