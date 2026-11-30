package com.aifashion.styling.domain.traits;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.styling.application.StyleTables;
import com.aifashion.wardrobe.api.GarmentCategory;

import static com.aifashion.wardrobe.api.GarmentCategory.BOTTOM;
import static com.aifashion.wardrobe.api.GarmentCategory.OUTER;
import static com.aifashion.wardrobe.api.GarmentCategory.SHOES;
import static com.aifashion.wardrobe.api.GarmentCategory.TOP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Our kind × thickness table against whole ASHRAE ensembles (clo-garments.csv ENSEMBLE rows). */
class CloTest {

	final WarmthTable warmth = TestTables.TABLES.warmth();
	final Map<String, Double> ensembles = StyleTables.readCsv("style/clo-garments.csv").rows().stream()
		.filter(r -> r.get(0).equals("ENSEMBLE"))
		.collect(Collectors.toMap(r -> r.get(1), r -> Double.parseDouble(r.get(2))));

	record Piece(GarmentCategory category, String subtype) {
	}

	/** MEDIUM thickness, plus shoes with socks (0.04) standing in for shoes, socks and underwear. */
	double outfit(Piece... pieces) {
		double sum = warmth.clo(SHOES, "shoes", Warmth.MEDIUM);
		for (Piece p : pieces) {
			sum += warmth.clo(p.category(), p.subtype(), Warmth.MEDIUM);
		}
		return sum;
	}

	@Test
	void ensemblesWithinTolerance() {
		assertThat(outfit(new Piece(BOTTOM, "trousers"), new Piece(TOP, "long-sleeve shirt")))
			.isCloseTo(ensembles.get("Trousers, long-sleeve shirt"), within(0.12));
		assertThat(outfit(new Piece(BOTTOM, "walking shorts"), new Piece(TOP, "short-sleeve shirt")))
			.isCloseTo(ensembles.get("Walking shorts, short-sleeve shirt"), within(0.12));
		assertThat(outfit(new Piece(OUTER, "jacket"), new Piece(BOTTOM, "trousers"),
				new Piece(TOP, "long-sleeve shirt")))
			.isCloseTo(ensembles.get("Jacket, Trousers, long-sleeve shirt"), within(0.12));
	}

	@Test
	void missingThicknessTakesTheNearest() {
		// A coat has no THIN value in the table: the MEDIUM one stands in.
		assertThat(warmth.clo(OUTER, "wool coat", Warmth.THIN)).isEqualTo(0.60);
		assertThat(warmth.clo(OUTER, "wool coat", Warmth.THICK)).isEqualTo(0.75);
		// Unknown kinds use the slot's fallback row.
		assertThat(warmth.clo(TOP, "zzz", Warmth.MEDIUM)).isEqualTo(0.25);
		// A cardigan filed as OUTER still finds the MID row.
		assertThat(warmth.clo(OUTER, "cardigan", Warmth.MEDIUM)).isEqualTo(0.28);
	}

	@Test
	void materialFactorScalesClo() {
		var linen = TestTables.garment(TOP, "shirt", "linen", null, null, null, List.of(), List.of(), null);
		var wool = TestTables.garment(TOP, "shirt", "wool", null, null, null, List.of(), List.of(), null);
		double base = warmth.clo(TOP, "shirt", Warmth.THIN);
		assertThat(GarmentTraits.of(TOP, linen, TestTables.TABLES).clo()).isCloseTo(base * 0.8, within(1e-9));
		assertThat(GarmentTraits.of(TOP, wool, TestTables.TABLES).clo()).isCloseTo(base * 1.15, within(1e-9));
	}

}
