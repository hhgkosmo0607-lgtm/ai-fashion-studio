package com.aifashion.platform.color;

import java.util.Random;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ColorSpaceTest {

	@Test
	void convertsD65ReferenceColors() {
		assertLab(ColorSpace.toLab(Rgb.fromHex("#FFFFFF")), new Lab(100, 0, 0), 0.01);
		assertLab(ColorSpace.toLab(Rgb.fromHex("#000000")), new Lab(0, 0, 0), 0.0);
		assertLab(ColorSpace.toLab(Rgb.fromHex("#FF0000")), new Lab(53.24, 80.09, 67.20), 0.05);
	}

	@Test
	void roundTripsOneThousandRandomColors() {
		Random random = new Random(42);
		for (int i = 0; i < 1_000; i++) {
			Rgb original = new Rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256));
			Rgb result = ColorSpace.toRgb(ColorSpace.toLab(original));
			assertThat(result.r()).isCloseTo(original.r(), within(1));
			assertThat(result.g()).isCloseTo(original.g(), within(1));
			assertThat(result.b()).isCloseTo(original.b(), within(1));
		}
	}

	@Test
	void clipsOutOfGamutValues() {
		assertThat(ColorSpace.toRgb(new Lab(-20, 0, 0))).isEqualTo(new Rgb(0, 0, 0));
		assertThat(ColorSpace.toRgb(new Lab(120, 0, 0))).isEqualTo(new Rgb(255, 255, 255));
		Rgb saturated = ColorSpace.toRgb(new Lab(50, 200, 0));
		assertThat(saturated.r()).isEqualTo(255);
		assertThat(saturated.g()).isZero();
		assertThat(saturated.b()).isBetween(0, 255);
	}

	private static void assertLab(Lab actual, Lab expected, double tolerance) {
		assertThat(actual.l()).isCloseTo(expected.l(), within(tolerance));
		assertThat(actual.a()).isCloseTo(expected.a(), within(tolerance));
		assertThat(actual.b()).isCloseTo(expected.b(), within(tolerance));
	}

}
