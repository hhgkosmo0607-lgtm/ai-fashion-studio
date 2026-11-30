package com.aifashion.wardrobe.application.port;

import com.aifashion.platform.DomainException;

/**
 * Turns an uploaded file into a clean working image (IMAGE-PIPELINE §2.1).
 */
public interface ImagePreprocessor {

	/** @throws DomainException with code UNSUPPORTED_IMAGE or IMAGE_TOO_LARGE */
	Prepared prepare(byte[] upload);

	/** Crops a normalized image. Box values are fractions of width and height. */
	byte[] crop(byte[] normalizedPng, double x0, double y0, double x1, double y1);

	/** @param originalMime detected from the bytes, not from the file name */
	record Prepared(String originalMime, int originalWidth, int originalHeight, byte[] normalizedPng, int width,
			int height) {
	}

}
