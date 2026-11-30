package com.aifashion.analysis.domain;

/**
 * Garment measurements a size chart can give. Width measurements are stored as the flat (half) value,
 * the way Korean shops print them (docs/SIZE-CHART.md §3).
 */
public enum Measurement {

	LENGTH(30, 140, false), SHOULDER(30, 70, false), CHEST(35, 90, true), SLEEVE(15, 95, false),
	WAIST(25, 70, true), HIP(35, 80, true), RISE(15, 45, false), THIGH(20, 50, true), HEM(10, 75, true),
	INSEAM(50, 100, false);

	private final double minCm;
	private final double maxCm;
	private final boolean width;

	Measurement(double minCm, double maxCm, boolean width) {
		this.minCm = minCm;
		this.maxCm = maxCm;
		this.width = width;
	}

	/** Widths are printed either flat across one side or all the way around. */
	public boolean width() {
		return width;
	}

	/** S1: a value outside this range is almost certainly misread (wrong unit, wrong basis, shifted cell). */
	public boolean plausible(double cm) {
		return cm >= minCm && cm <= maxCm;
	}

}
