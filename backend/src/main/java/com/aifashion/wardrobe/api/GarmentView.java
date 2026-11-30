package com.aifashion.wardrobe.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GarmentView(UUID id, String displayName, OwnershipStatus ownership, GarmentCategory category,
		GarmentStatus status, String sourceNote, UUID primaryImageId, List<GarmentImageRef> images, Instant createdAt) {
}
