package com.aifashion.wardrobe.domain;

/**
 * Crop rectangle in fractions of the parent image (0..1), so it survives resizing.
 */
public record CropBox(double x0, double y0, double x1, double y1) {

	private static final double MIN_SIDE = 0.05;

	public CropBox {
		if (!(0 <= x0 && x0 < x1 && x1 <= 1 && 0 <= y0 && y0 < y1 && y1 <= 1)) {
			throw new IllegalArgumentException("crop box must satisfy 0 <= x0 < x1 <= 1 and 0 <= y0 < y1 <= 1");
		}
		if (x1 - x0 < MIN_SIDE || y1 - y0 < MIN_SIDE) {
			throw new IllegalArgumentException("crop box is smaller than 5% of the image");
		}
	}

}
