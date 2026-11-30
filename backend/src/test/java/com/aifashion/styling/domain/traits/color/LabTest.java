package com.aifashion.styling.domain.traits.color;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class LabTest {

	@Test
	void whiteAndBlack() {
		Lab white = Lab.fromHex("#FFFFFF");
		assertThat(white.l()).isCloseTo(100, within(0.01));
		assertThat(white.a()).isCloseTo(0, within(0.01));
		assertThat(white.b()).isCloseTo(0, within(0.01));
		Lab black = Lab.fromHex("#000000");
		assertThat(black.l()).isCloseTo(0, within(0.01));
		assertThat(black.a()).isCloseTo(0, within(0.01));
		assertThat(black.b()).isCloseTo(0, within(0.01));
	}

	@Test
	void redAndGrey() {
		Lab red = Lab.fromHex("#FF0000");
		assertThat(red.l()).isCloseTo(53.24, within(0.05));
		assertThat(red.a()).isCloseTo(80.09, within(0.05));
		assertThat(red.b()).isCloseTo(67.20, within(0.05));
		assertThat(Lab.fromHex("#808080").l()).isCloseTo(53.59, within(0.05));
		assertThat(Lab.fromHex("#ff0000")).isEqualTo(red);
	}

	@Test
	void lchOfRed() {
		Lch lch = Lab.fromHex("#FF0000").lch();
		assertThat(lch.c()).isCloseTo(104.55, within(0.05));
		assertThat(lch.hDegrees()).isCloseTo(40.0, within(0.1));
	}

	@Test
	void rejectsBadHex() {
		assertThatThrownBy(() -> Lab.fromHex("red")).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void rybHueStretchesRedToYellow() {
		assertThat(RybHue.fromHsvHue(30)).isEqualTo(60);
		assertThat(RybHue.fromHsvHue(60)).isEqualTo(120);
		assertThat(RybHue.fromHsvHue(90)).isEqualTo(150);
		assertThat(RybHue.fromHsvHue(180)).isEqualTo(210);
		assertThat(RybHue.fromHsvHue(300)).isEqualTo(300);
		assertThat(RybHue.hsvHue("#00FF00")).isEqualTo(120);
	}

}
