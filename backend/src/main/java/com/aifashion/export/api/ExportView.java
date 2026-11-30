package com.aifashion.export.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * @param files name, url, bytes, width, height per output file
 * @param checks what the export gate verified, and any render warnings
 */
public record ExportView(UUID id, String kind, String status, UUID jobId, List<Map<String, Object>> files,
		Map<String, Object> checks, String error, Instant createdAt) {
}
