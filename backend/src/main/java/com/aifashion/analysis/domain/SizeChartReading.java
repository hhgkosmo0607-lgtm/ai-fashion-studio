package com.aifashion.analysis.domain;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The table exactly as the AI copied it: printed unit, what each column measures and how, raw numbers.
 * {@link #normalize()} turns it into cm with flat widths; the AI never converts anything itself.
 */
public record SizeChartReading(boolean sizeChart, Unit unit, List<Column> columns, List<Row> rows,
		List<String> unreadable, double confidence) {

	private static final double CM_PER_INCH = 2.54;

	public enum Unit {
		CM, INCH
	}

	public enum Basis {
		/** measured flat across one side (단면) */
		HALF,
		/** measured all the way around (둘레) */
		FULL,
		NOT_WIDTH
	}

	/** measurement is null for columns that are not garment measurements (recommended height, etc.) */
	public record Column(String header, Measurement measurement, Basis basis) {
	}

	public record Row(String label, List<Double> values) {
	}

	public SizeChartReading {
		columns = List.copyOf(columns);
		rows = List.copyOf(rows);
		unreadable = List.copyOf(unreadable);
	}

	public List<SizeRow> normalize() {
		List<SizeRow> out = new ArrayList<>();
		for (Row row : rows) {
			Map<Measurement, Double> cm = new EnumMap<>(Measurement.class);
			for (int i = 0; i < columns.size() && i < row.values().size(); i++) {
				Column column = columns.get(i);
				Double value = row.values().get(i);
				if (column.measurement() == null || value == null || value <= 0) {
					continue;
				}
				double x = unit == Unit.INCH ? value * CM_PER_INCH : value;
				if (column.measurement().width() && column.basis() == Basis.FULL) {
					x = x / 2;
				}
				cm.put(column.measurement(), Math.round(x * 10) / 10.0);
			}
			out.add(new SizeRow(row.label(), cm));
		}
		return out;
	}

}
