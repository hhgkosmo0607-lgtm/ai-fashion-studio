package com.aifashion.explainer.domain;

import java.util.List;
import java.util.Set;

/** Restricts diagrams to structured inputs that a renderer can safely reproduce. */
public record DiagramSpec(Kind kind, String weavePreset, List<String> columns, List<Row> rows, List<Step> steps) {
	private static final Set<String> PRESETS = Set.of("plain-1-1-v1", "twill-2-2-v1", "satin-5-v1", "herringbone-2-2-v1");

	public DiagramSpec {
		columns = List.copyOf(columns);
		rows = List.copyOf(rows);
		steps = List.copyOf(steps);
		if (weavePreset != null && !PRESETS.contains(weavePreset)) {
			throw new IllegalArgumentException("Unknown weave preset: " + weavePreset);
		}
	}

	private static final java.util.regex.Pattern HEX = java.util.regex.Pattern.compile("#[0-9A-Fa-f]{6}");

	/** Whether the renderer for {@link #kind} has everything it draws: no blank label or cell, cells matching the columns. */
	public boolean wellFormed() {
		return switch (kind) {
			case NONE -> true;
			case WEAVE -> weavePreset != null;
			case COMPARE -> columns.size() >= 2 && columns.size() <= 3 && columns.stream().noneMatch(DiagramSpec::blank)
					&& !rows.isEmpty() && rows.size() <= 5
					&& rows.stream().allMatch(r -> !blank(r.label()) && r.cells().size() == columns.size() && r.cells().stream().noneMatch(DiagramSpec::blank));
			case STEPS, TIMELINE -> steps.size() >= 2 && steps.size() <= 4
					&& steps.stream().allMatch(step -> !blank(step.label()) && !blank(step.detail()));
			case SWATCH -> !rows.isEmpty() && rows.size() <= 4
					&& rows.stream().allMatch(r -> !blank(r.label()) && r.cells().size() == 2 && r.cells().get(0) != null
							&& HEX.matcher(r.cells().get(0).strip()).matches() && !blank(r.cells().get(1)));
		};
	}

	private static boolean blank(String text) {
		return text == null || text.isBlank();
	}

	/** Selects the fixed renderer for the diagram. */
	public enum Kind {
		NONE, WEAVE, COMPARE, STEPS,
		/** steps read as points in time: label = year or era ("1953"), detail = what happened */
		TIMELINE,
		/** rows read as color swatches: label = English color name, cells = [hex "#RRGGBB", short note] */
		SWATCH
	}

	/** Groups cells under their comparison label. */
	public record Row(String label, List<String> cells) {
		public Row { cells = List.copyOf(cells); }
	}

	/** Gives a step a short label and supporting detail. */
	public record Step(String label, String detail) { }
}
