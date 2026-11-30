package com.aifashion.analysis.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** F3.4: size chart screenshots → measurements of the garment (docs/SIZE-CHART.md). */
public interface SizeCharts {

	/**
	 * Stores the screenshot with the garment and starts reading it.
	 * @param ownedSize the size the user bought, or null to ask after reading
	 */
	SizeChartView read(UUID garmentId, byte[] screenshot, String ownedSize);

	Optional<SizeChartView> latest(UUID garmentId);

	/** The garment's measurements, if a chart was confirmed. */
	Optional<SizeChartView> confirmed(UUID garmentId);

	Optional<SizeChartView> find(UUID sizeChartId);

	/** The user picked the bought size from a clean reading. */
	SizeChartView chooseSize(UUID sizeChartId, String label);

	/**
	 * The user looked at the table; edited rows (or null to keep the AI's) become the truth.
	 */
	SizeChartView confirm(UUID sizeChartId, List<SizeChartView.MeasuredSize> rows, String ownedSize);

}
