package com.aifashion.messenger.domain;

import java.util.List;
import java.util.UUID;

/** The module API state needed to choose one next step. */
public record LookbookSnapshot(String analysisStatus, UUID analysisId, String stylingStatus, boolean outfitsApproved,
		String lookbookStatus, List<Model> models, List<Look> looks, boolean coverSelected, String carouselStatus,
		String reelStatus, boolean quotaBlocked, String failedJobCode) {
	public record Model(UUID selectedAssetId, List<UUID> candidates) {
	}
	public record Look(UUID outfitId, UUID selectedAssetId, UUID latestAssetId, boolean checked) {
	}
}
