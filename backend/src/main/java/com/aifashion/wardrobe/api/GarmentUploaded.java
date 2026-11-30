package com.aifashion.wardrobe.api;

import java.util.UUID;

/** Published after a new garment is stored; analysis starts from here. */
public record GarmentUploaded(UUID garmentId, UUID normalizedImageId) {
}
