package com.aifashion.generation.api;

import java.time.Instant;
import java.util.UUID;

import com.aifashion.quality.api.ReportView;

public record AssetView(UUID id, String kind, String status, String autoVerdict, boolean stale, UUID outfitId,
		UUID modelProfileId, int width, int height, boolean autoRegenerated, ReportView quality, Instant createdAt) {
}
