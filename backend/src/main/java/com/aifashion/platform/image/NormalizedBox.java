package com.aifashion.platform.image;

import java.util.List;

/**
 * A rectangle in fractions of an image (0..1), as vision models report positions. Valid by construction.
 */
public record NormalizedBox(double x0, double y0, double x1, double y1) {

	public NormalizedBox {
		for (double v : new double[] { x0, y0, x1, y1 }) {
			if (!Double.isFinite(v) || v < 0 || v > 1) {
				throw new IllegalArgumentException("box values must be 0..1");
			}
		}
		if (x0 >= x1 || y0 >= y1) {
			throw new IllegalArgumentException("box must have x0 < x1 and y0 < y1");
		}
	}

	/** Lenient reading of model output: four numbers, clamped to 0..1; null when they cannot form a box. */
	public static NormalizedBox fromModel(List<? extends Number> values) {
		if (values == null || values.size() != 4) {
			return null;
		}
		double[] v = values.stream().mapToDouble(n -> n == null ? Double.NaN : Math.clamp(n.doubleValue(), 0.0, 1.0)).toArray();
		try {
			return new NormalizedBox(v[0], v[1], v[2], v[3]);
		}
		catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** The middle part of the box, e.g. 0.6 keeps the central 60% in each direction. */
	public NormalizedBox center(double fraction) {
		double dx = (x1 - x0) * (1 - fraction) / 2;
		double dy = (y1 - y0) * (1 - fraction) / 2;
		return new NormalizedBox(x0 + dx, y0 + dy, x1 - dx, y1 - dy);
	}

	public List<Double> toList() {
		return List.of(x0, y0, x1, y1);
	}

}
