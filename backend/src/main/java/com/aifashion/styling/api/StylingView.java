package com.aifashion.styling.api;

import java.util.List;
import java.util.UUID;

public record StylingView(UUID id, UUID lookbookId, int revision, String mode, boolean includeWishlist, String userNotes,
		String status, String notice, UUID jobId, List<OutfitView> outfits) {
}
