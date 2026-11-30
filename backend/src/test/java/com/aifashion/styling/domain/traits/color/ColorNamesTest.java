package com.aifashion.styling.domain.traits.color;

import org.junit.jupiter.api.Test;

import com.aifashion.styling.domain.traits.TestTables;

import static org.assertj.core.api.Assertions.assertThat;

class ColorNamesTest {

	final ColorNames names = TestTables.TABLES.colorNames();

	@Test
	void exactXkcdValues() {
		// xkcd rgb.txt holds 949 colours (the work unit said 954).
		assertThat(names.names()).hasSize(949);
		assertThat(names.nearest(Lab.fromHex("#FFFFFF"))).isEqualTo("white");
		assertThat(names.nearest(Lab.fromHex("#000000"))).isEqualTo("black");
		assertThat(names.nearest(Lab.fromHex("#15B01A"))).isEqualTo("green");
	}

}
