package com.aifashion.analysis.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.aifashion.wardrobe.api.GarmentCategory;

/**
 * Decides whether a reading may be saved without the user looking (docs/SIZE-CHART.md §3).
 * Every rule here exists to catch a misread that would otherwise be saved silently.
 */
public final class SizeChartCheck {

	private static final Set<Measurement> UPPER_ONLY = Set.of(Measurement.SHOULDER, Measurement.SLEEVE);
	private static final Set<Measurement> LOWER_ONLY = Set.of(Measurement.RISE, Measurement.THIGH, Measurement.INSEAM);
	private static final int MIN_MEASUREMENTS = 2;

	private SizeChartCheck() {
	}

	/**
	 * S7: a row with more or fewer numbers than the table has columns. {@link SizeChartReading#normalize()} pairs them
	 * from the left, so one missing number moves every later one into the wrong column, and the shifted values can
	 * still pass the range and order rules (review of 2026-11-27).
	 */
	public static List<String> shape(SizeChartReading reading) {
		List<String> out = new ArrayList<>();
		for (SizeChartReading.Row row : reading.rows()) {
			if (row.values().size() != reading.columns().size()) {
				out.add("S7:CELL_COUNT:" + row.label() + "=" + row.values().size() + "/" + reading.columns().size());
			}
		}
		return out;
	}

	/**
	 * @param ownedSize the size the user bought, or null when not told yet
	 * @param category the garment's category from its analysis, or null when unknown
	 * @param unreadable cells the AI said it could not read with certainty
	 * @return warning codes; empty means the reading can be trusted
	 */
	public static List<String> warnings(List<SizeRow> rows, String ownedSize, GarmentCategory category,
			List<String> unreadable) {
		List<String> out = new ArrayList<>();
		if (rows.isEmpty()) {
			out.add("S3:NO_SIZES");
			return out;
		}
		Set<String> labels = new HashSet<>();
		for (SizeRow row : rows) {
			if (!labels.add(row.label())) {
				out.add("S3:DUPLICATE_SIZE:" + row.label());
			}
			if (row.cm().size() < MIN_MEASUREMENTS) {
				out.add("S3:FEW_MEASUREMENTS:" + row.label());
			}
			row.cm().forEach((m, v) -> {
				if (!m.plausible(v)) {
					out.add("S1:RANGE:" + row.label() + "/" + m + "=" + v);
				}
			});
		}
		for (int i = 1; i < rows.size(); i++) {
			SizeRow smaller = rows.get(i - 1);
			SizeRow larger = rows.get(i);
			smaller.cm().forEach((m, v) -> {
				Double next = larger.cm().get(m);
				if (next != null && next < v) {
					out.add("S2:ORDER:" + m + ":" + smaller.label() + ">" + larger.label());
				}
			});
		}
		if (ownedSize != null && !labels.contains(ownedSize.strip())) {
			out.add("S4:OWNED_SIZE_MISSING:" + ownedSize.strip());
		}
		for (String cell : unreadable) {
			out.add("S5:UNREADABLE:" + cell);
		}
		if (category != null) {
			Set<Measurement> present = new HashSet<>();
			rows.forEach(r -> present.addAll(r.cm().keySet()));
			boolean lower = category == GarmentCategory.BOTTOM;
			boolean upper = category == GarmentCategory.TOP || category == GarmentCategory.OUTER;
			if ((lower && present.stream().anyMatch(UPPER_ONLY::contains))
					|| (upper && present.stream().anyMatch(LOWER_ONLY::contains))) {
				out.add("S6:CATEGORY:" + category);
			}
		}
		return out;
	}

}
