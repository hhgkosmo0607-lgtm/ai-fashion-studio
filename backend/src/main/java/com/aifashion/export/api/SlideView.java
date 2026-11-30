package com.aifashion.export.api;

import java.util.Map;
import java.util.UUID;

public record SlideView(UUID id, String format, int position, String type, UUID assetId, double cropX, double cropY,
		Map<String, Object> content, int contentRevision) {
}
