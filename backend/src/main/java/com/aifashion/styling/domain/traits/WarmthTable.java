package com.aifashion.styling.domain.traits;

import java.util.List;

import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.wardrobe.api.GarmentCategory;

/** style/clo-by-kind.csv: clo of a garment kind at each thickness (STYLE-RULES §2.2, W2). */
public final class WarmthTable {

	/** One kind's clo by thickness; a null cell means the kind does not come that thick or thin. */
	public record Clo(Double thin, Double medium, Double thick, String source) {

		/** The asked thickness, else the nearest one the kind has. */
		public double at(Warmth w) {
			Double[] order = switch (w) {
				case THIN -> new Double[] { thin, medium, thick };
				case MEDIUM -> new Double[] { medium, thin, thick };
				case THICK -> new Double[] { thick, medium, thin };
			};
			for (Double v : order) {
				if (v != null) {
					return v;
				}
			}
			return 0.0;
		}

	}

	private final SlotKeywords<Clo> kinds;

	public WarmthTable(List<SlotKeywords.Row<Clo>> rows) {
		this.kinds = new SlotKeywords<>(rows);
	}

	/** clo of the kind before the material multiplier; a garment of no known kind takes its slot's fallback. */
	public double clo(GarmentCategory category, String subtype, Warmth thickness) {
		return kinds.find(category, subtype).map(Keywords.Entry::value)
			.or(() -> kinds.fallback(category))
			.map(c -> c.at(thickness))
			.orElse(0.0);
	}

}
