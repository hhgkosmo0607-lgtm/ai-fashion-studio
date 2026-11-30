package com.aifashion.publishing.api;

import java.time.Instant;
import java.util.UUID;

/**
 * @param kind CAROUSEL or REEL
 * @param status PENDING, PUBLISHED or FAILED
 * @param permalink the post's address on Instagram; may be missing even when published
 */
public record PostView(UUID id, UUID explainerId, String kind, String status, String permalink, String failure,
		Instant createdAt) {
}
