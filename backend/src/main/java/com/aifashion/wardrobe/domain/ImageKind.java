package com.aifashion.wardrobe.domain;

public enum ImageKind {

	/** bytes exactly as uploaded; kept for the record, never changed (G1) */
	ORIGINAL,
	/** decoded, rotated upright, sRGB, metadata stripped, long side <= 2048 px PNG */
	NORMALIZED,
	/** user-adjusted crop of the garment, used as the generation reference */
	GARMENT_CROP,
	/** a shop size chart screenshot for this garment (docs/SIZE-CHART.md); never a generation reference */
	SIZE_CHART

}
