package com.aifashion.styling.domain.traits.color;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.styling.domain.traits.TestTables;
import com.aifashion.styling.domain.traits.color.ColorTraits.Saturation;
import com.aifashion.styling.domain.traits.color.ColorTraits.Temperature;

import static org.assertj.core.api.Assertions.assertThat;

class ColorTraitsTest {

	final ColorClassTable table = TestTables.TABLES.colorClasses();

	ColorTraits of(String nameEn, String hex) {
		return ColorTraits.of(new ColorSpec("", nameEn, hex, "PRIMARY"), false, table);
	}

	@Test
	void navyIsAFashionNeutral() {
		ColorTraits navy = of("", "#1F2A44");
		assertThat(navy.colorClass()).isEqualTo(ColorClass.FASHION_NEUTRAL);
		assertThat(navy.neutral()).isEqualTo(Neutral.NAVY);
		assertThat(navy.role()).isEqualTo(ColorTraits.Role.PRIMARY);
	}

	@Test
	void camelByName() {
		ColorTraits camel = of("camel", "#C19A6B");
		assertThat(camel.colorClass()).isEqualTo(ColorClass.FASHION_NEUTRAL);
		assertThat(camel.neutral()).isEqualTo(Neutral.CAMEL);
		// Same colour without a name falls to beige, the region's default.
		assertThat(of("", "#C19A6B").neutral()).isEqualTo(Neutral.BEIGE);
	}

	@Test
	void blackIsAchromatic() {
		ColorTraits black = of("", "#000000");
		assertThat(black.colorClass()).isEqualTo(ColorClass.ACHROMATIC);
		assertThat(black.neutral()).isEqualTo(Neutral.BLACK);
		assertThat(black.temperature()).isNull();
		// A name makes a colour achromatic whatever its measured chroma (cream).
		assertThat(ColorTraits.of(new ColorSpec("크림", "", "#F3E5AB", "SECONDARY"), false, table).colorClass())
			.isEqualTo(ColorClass.ACHROMATIC);
	}

	@Test
	void vividWarmRed() {
		ColorTraits red = of("red", "#E53935");
		assertThat(red.colorClass()).isEqualTo(ColorClass.CHROMATIC);
		assertThat(red.neutral()).isNull();
		assertThat(red.saturation()).isEqualTo(Saturation.VIVID);
		assertThat(red.temperature()).isEqualTo(Temperature.WARM);
	}

	@Test
	void greyBlueIsCool() {
		ColorTraits greyBlue = of("slate blue", "#6A7F99");
		assertThat(greyBlue.temperature()).isEqualTo(Temperature.COOL);
		assertThat(greyBlue.saturation()).isEqualTo(Saturation.MUTED);
	}

	@Test
	void blueIsDenimOnlyOnDenim() {
		ColorSpec blue = new ColorSpec("중청", "mid blue", "#4A6A9A", "PRIMARY");
		assertThat(ColorTraits.of(blue, true, table).neutral()).isEqualTo(Neutral.DENIM);
		assertThat(ColorTraits.of(blue, false, table).neutral()).isNotEqualTo(Neutral.DENIM);
	}

}
