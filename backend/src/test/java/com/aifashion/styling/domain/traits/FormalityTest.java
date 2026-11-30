package com.aifashion.styling.domain.traits;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.api.GarmentShape;
import com.aifashion.wardrobe.api.GarmentCategory;

import static com.aifashion.wardrobe.api.GarmentCategory.ACCESSORY;
import static com.aifashion.wardrobe.api.GarmentCategory.BAG;
import static com.aifashion.wardrobe.api.GarmentCategory.BOTTOM;
import static com.aifashion.wardrobe.api.GarmentCategory.DRESS;
import static com.aifashion.wardrobe.api.GarmentCategory.OUTER;
import static com.aifashion.wardrobe.api.GarmentCategory.SHOES;
import static com.aifashion.wardrobe.api.GarmentCategory.TOP;
import static org.assertj.core.api.Assertions.assertThat;

/** FRM-01: T1 base + T2 modifiers. */
class FormalityTest {

	static double formality(GarmentCategory c, String subtype) {
		return GarmentTraits.of(c, TestTables.garment(c, subtype), TestTables.TABLES).formality();
	}

	static double formality(GarmentAttributes a) {
		return GarmentTraits.of(a.category(), a, TestTables.TABLES).formality();
	}

	@Test
	void baseValuesFromT1() {
		assertThat(formality(TOP, "hoodie")).isEqualTo(1.5);
		assertThat(formality(TOP, "oxford button-down shirt")).isEqualTo(3);
		assertThat(formality(OUTER, "blazer")).isEqualTo(4);
		assertThat(formality(SHOES, "derby")).isEqualTo(4);
		assertThat(formality(SHOES, "running shoe")).isEqualTo(1);
		assertThat(formality(TOP, "후드티")).isEqualTo(1.5);
		assertThat(formality(BOTTOM, "슬랙스")).isEqualTo(4);
	}

	@Test
	void distressedJeansDropToAthletic() {
		GarmentAttributes ripped = TestTables.garment(BOTTOM, "ripped jeans", "denim", null, null, null,
				List.of("distressed"), List.of(), null);
		assertThat(formality(ripped)).isLessThanOrEqualTo(1.5);
		// The shape flag counts like the word.
		GarmentAttributes flagged = TestTables.garment(BOTTOM, "jeans", "denim", null, null, null, List.of(),
				List.of(), new GarmentShape(null, null, null, null, null, null, null, null, null, null, null, true, null));
		assertThat(formality(flagged)).isEqualTo(1.5);
	}

	@Test
	void unknownKindTakesTheSlotDefault() {
		assertThat(formality(TOP, "zzz")).isEqualTo(2);
		assertThat(formality(BOTTOM, "zzz")).isEqualTo(2.5);
		assertThat(formality(SHOES, "zzz")).isEqualTo(2.5);
		assertThat(formality(OUTER, "zzz")).isEqualTo(2.5);
		assertThat(formality(DRESS, "zzz")).isEqualTo(3);
		assertThat(formality(BAG, "zzz")).isEqualTo(2.5);
		assertThat(formality(ACCESSORY, "zzz")).isEqualTo(2.5);
		assertThat(formality(TOP, null)).isEqualTo(2);
		GarmentAttributes a = TestTables.garment(TOP, "zzz");
		assertThat(Formality.of(TOP, a, false, false, false, TestTables.TABLES.formality()).source())
			.isEqualTo(Provenance.DEFAULT);
	}

	@Test
	void modifiersFromT2() {
		// Denim wash: mid −0.5, light −1 from the dark/raw base.
		assertThat(formality(TestTables.garment(BOTTOM, "light wash jeans", "denim", null, null, null, List.of(),
				List.of(), null))).isEqualTo(1.5);
		assertThat(formality(TestTables.garment(BOTTOM, "중청 청바지", "데님", null, null, null, List.of(),
				List.of(), null))).isEqualTo(2);
		// A T1 keyword that already names the wash is not lowered twice.
		assertThat(formality(TestTables.garment(BOTTOM, "중청", "데님", null, null, null, List.of(), List.of(), null)))
			.isEqualTo(2);
		// Linen lowers tailoring only; silk raises tops only.
		assertThat(formality(TestTables.garment(OUTER, "blazer", "linen", null, null, null, List.of(), List.of(),
				null))).isEqualTo(3.5);
		assertThat(formality(TestTables.garment(TOP, "shirt", "linen", null, null, null, List.of(), List.of(), null)))
			.isEqualTo(3);
		assertThat(formality(TestTables.garment(TOP, "camisole", "silk", null, null, null, List.of(), List.of(),
				null))).isEqualTo(3);
		// The tweed of a tweed jacket is already in its base.
		assertThat(formality(TestTables.garment(OUTER, "tweed jacket", "wool tweed", null, null, null, List.of(),
				List.of(), null))).isEqualTo(3.5);
		// Dark colour on tailoring +0.25, graphic pattern −1.
		assertThat(formality(TestTables.garment(OUTER, "blazer", null, null, null, null, List.of(),
				List.of(new ColorSpec("네이비", "navy", "#1F2A44", "PRIMARY")), null))).isEqualTo(4.25);
		assertThat(formality(TestTables.garment(TOP, "t-shirt", "cotton", "graphic print", null, null, List.of(),
				List.of(), null))).isEqualTo(1);
		// Clamped to 1–5.
		assertThat(formality(TestTables.garment(BOTTOM, "sweatpants", "fleece", null, null, null,
				List.of("drawstring"), List.of(), null))).isEqualTo(1);
	}

	@Test
	void paddingWordsCountOnlyOnPaddingAddedUpToOne() {
		double longPadding = formality(OUTER, "롱패딩");
		// A belted trench is not a padding: K1 leaves it alone.
		assertThat(formality(TestTables.garment(OUTER, "trench coat", null, null, null, null, List.of("belted"),
				List.of(), null))).isEqualTo(formality(OUTER, "trench coat"));
		// One K1 word +0.5; matte, hoodless and coat-style add up but stop at +1.
		assertThat(formality(TestTables.garment(OUTER, "롱패딩", null, null, null, null, List.of("무광"), List.of(),
				null))).isEqualTo(longPadding + 0.5);
		assertThat(formality(TestTables.garment(OUTER, "롱패딩", null, null, null, null,
				List.of("무광", "후드 없는", "코트형"), List.of(), null))).isEqualTo(longPadding + 1);
		assertThat(formality(TestTables.garment(OUTER, "puffer jacket", null, null, null, null,
				List.of("glossy", "large quilting", "shiny"), List.of(), null)))
			.isEqualTo(formality(OUTER, "puffer jacket") - 1);
		// "Hoodless" is not the hood's −0.5 on any outer.
		assertThat(formality(TestTables.garment(OUTER, "wool coat", null, null, null, null, List.of("hoodless"),
				List.of(), null))).isEqualTo(formality(OUTER, "wool coat"));
	}

	@Test
	void eveningMark() {
		GarmentAttributes tux = TestTables.garment(OUTER, "tuxedo jacket");
		assertThat(GarmentTraits.of(OUTER, tux, TestTables.TABLES).evening()).isTrue();
		assertThat(GarmentTraits.of(OUTER, TestTables.garment(OUTER, "blazer"), TestTables.TABLES).evening()).isFalse();
	}

}
