package com.aifashion.lookbook.api;

import java.time.Instant;
import java.util.UUID;

public record LookbookView(UUID id, String title, UUID anchorGarmentId, LookbookStatus status, StylePreset stylePreset,
		GenderMode genderMode, boolean aiDisclosure, Instant createdAt, Instant updatedAt) {
}
