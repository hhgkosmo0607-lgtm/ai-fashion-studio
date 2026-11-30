package com.aifashion.wardrobe.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * One stored image of a garment. Immutable: a new crop is a new image with the next version (G1).
 */
public record GarmentImage(UUID id, ImageKind kind, int version, UUID parentId, String storageKey, String sha256,
		String mime, int width, int height, long bytes, CropBox cropBox, boolean primary) {

	public GarmentImage {
		Objects.requireNonNull(id);
		Objects.requireNonNull(kind);
		Objects.requireNonNull(storageKey);
		if (sha256 == null || !sha256.matches("[0-9a-f]{64}")) {
			throw new IllegalArgumentException("sha256 must be 64 lowercase hex chars");
		}
		if (version < 1 || width < 1 || height < 1 || bytes < 1) {
			throw new IllegalArgumentException("version, size and bytes must be positive");
		}
		if ((kind == ImageKind.GARMENT_CROP) != (cropBox != null && parentId != null)) {
			throw new IllegalArgumentException("only a GARMENT_CROP has a crop box and a parent");
		}
	}

	GarmentImage asPrimary(boolean primary) {
		return new GarmentImage(id, kind, version, parentId, storageKey, sha256, mime, width, height, bytes, cropBox, primary);
	}

	/** Image content that the upload pipeline produced, before it gets a place in the garment. */
	public record Stored(UUID id, String storageKey, String sha256, String mime, int width, int height, long bytes) {
	}

}
