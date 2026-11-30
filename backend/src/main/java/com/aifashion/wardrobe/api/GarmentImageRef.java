package com.aifashion.wardrobe.api;

import java.util.UUID;

/** Where an image's bytes live; read them through FileStorage. */
public record GarmentImageRef(UUID imageId, UUID garmentId, String kind, String storageKey, String mime, int width,
		int height) {
}
