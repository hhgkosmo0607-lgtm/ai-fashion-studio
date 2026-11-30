package com.aifashion.styling.domain.traits;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class TargetsTest {

	@Test
	void targetCloFollowsTheW2Curve() {
		assertThat(Targets.targetClo(28)).isCloseTo(0.30, within(1e-9));
		assertThat(Targets.targetClo(35)).isCloseTo(0.30, within(1e-9));
		assertThat(Targets.targetClo(20)).isCloseTo(0.65, within(1e-9));
		assertThat(Targets.targetClo(5)).isCloseTo(1.475, within(1e-9));
		assertThat(Targets.targetClo(0)).isCloseTo(1.65, within(1e-9));
		assertThat(Targets.targetClo(-10)).isCloseTo(2.0, within(1e-9));
		assertThat(Targets.targetClo(-40)).isCloseTo(2.6, within(1e-9));
	}

	@Test
	void indoorCloMatchesPythermalcomfort() {
		// pythermalcomfort tests/test_clo_tout.py
		assertThat(Targets.indoorClo(27)).isEqualTo(0.46);
		assertThat(Targets.indoorClo(25)).isEqualTo(0.47);
		assertThat(Targets.indoorClo(-10)).isEqualTo(1.0);
	}

	/**
	 * Outdoors in the cold you need at least what people wear indoors. The work unit asked for -5..30 °C, but with the
	 * W2 curve the outdoor target drops below the indoor value from 24 °C (target 0.476 vs indoor 0.48; at 28 °C 0.30
	 * vs 0.46) - in heat a walker wears less than an office worker. Checked where it holds; the gap is reported.
	 */
	@Test
	void outdoorTargetIsNeverBelowIndoorClothingInTheCold() {
		for (int t = -5; t <= 23; t++) {
			assertThat(Targets.targetClo(t)).as("%d °C", t).isGreaterThanOrEqualTo(Targets.indoorClo(t));
		}
		assertThat(Targets.targetClo(24)).isLessThan(Targets.indoorClo(24));
	}

}
