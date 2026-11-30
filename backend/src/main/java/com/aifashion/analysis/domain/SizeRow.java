package com.aifashion.analysis.domain;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** One size of a chart, e.g. "M", with its measurements in cm (widths flat). */
public record SizeRow(String label, Map<Measurement, Double> cm) {

	public SizeRow {
		if (label == null || label.isBlank()) {
			throw new IllegalArgumentException("a size needs a label");
		}
		label = label.strip();
		Objects.requireNonNull(cm);
		EnumMap<Measurement, Double> copy = new EnumMap<>(Measurement.class);
		for (var e : cm.entrySet()) {
			Double v = e.getValue();
			if (v == null || v <= 0 || v.isNaN()) {
				throw new IllegalArgumentException("measurement " + e.getKey() + " of size " + label + " must be positive");
			}
			copy.put(e.getKey(), v);
		}
		cm = Collections.unmodifiableMap(copy);
	}

}
