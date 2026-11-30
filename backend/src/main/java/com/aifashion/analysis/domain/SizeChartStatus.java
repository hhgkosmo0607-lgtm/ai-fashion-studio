package com.aifashion.analysis.domain;

/** Where a size chart reading stands (docs/SIZE-CHART.md §2). */
public enum SizeChartStatus {

	/** waiting for the AI to read it */
	PENDING,
	/** read cleanly, only the bought size is missing */
	READY,
	/** the checks found something; the user must look before it counts */
	NEEDS_REVIEW,
	/** the garment's measurements */
	CONFIRMED,
	/** an older confirmed chart replaced by a newer one */
	SUPERSEDED,
	FAILED

}
