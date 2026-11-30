package com.aifashion.styling.domain.traits.color;

import java.util.ArrayList;
import java.util.List;

import com.aifashion.styling.domain.traits.Keywords;

/** The bounds of style/color-classes.csv (color.md P2), checked in file order within each kind. */
public record ColorClassTable(Bounds achromatic, Keywords<Neutral> names, List<Region> neutrals,
		List<Region> achromaticSplit, Bounds muted, Bounds vivid, Bounds noTemperature, Bounds warmRyb) {

	/** min ≤ x < max; a null bound is open. h is CIELAB hue, except for the RYB warm range. */
	public record Bounds(Double lMin, Double lMax, Double cMin, Double cMax, Double hMin, Double hMax) {

		public boolean contains(Lch c) {
			return in(c.l(), lMin, lMax) && in(c.c(), cMin, cMax) && containsHue(c.hDegrees());
		}

		public boolean containsHue(double h) {
			return in(h, hMin, hMax);
		}

		private static boolean in(double v, Double min, Double max) {
			return (min == null || v >= min) && (max == null || v < max);
		}

	}

	public record Region(Neutral neutral, Bounds bounds) {
	}

	/** One line of color-classes.csv. */
	public record Row(String kind, String name, String keyword, Bounds bounds) {
	}

	public static ColorClassTable of(List<Row> rows) {
		Bounds achromatic = null, muted = null, vivid = null, none = null, warm = null;
		List<Keywords.Entry<Neutral>> names = new ArrayList<>();
		List<Region> neutrals = new ArrayList<>();
		List<Region> split = new ArrayList<>();
		for (Row r : rows) {
			switch (r.kind()) {
				case "CLASS" -> achromatic = r.bounds();
				case "NAME" -> names.add(new Keywords.Entry<>(r.keyword(), Neutral.valueOf(r.name())));
				case "NEUTRAL" -> neutrals.add(new Region(Neutral.valueOf(r.name()), r.bounds()));
				case "ACHROMATIC" -> split.add(new Region(Neutral.valueOf(r.name()), r.bounds()));
				case "CHROMA" -> {
					if (r.name().equals("MUTED")) {
						muted = r.bounds();
					}
					else {
						vivid = r.bounds();
					}
				}
				case "TEMPERATURE" -> {
					if (r.name().equals("NONE")) {
						none = r.bounds();
					}
					else {
						warm = r.bounds();
					}
				}
				default -> throw new IllegalArgumentException("unknown colour class kind: " + r.kind());
			}
		}
		return new ColorClassTable(achromatic, new Keywords<>(names), neutrals, split, muted, vivid, none, warm);
	}

}
