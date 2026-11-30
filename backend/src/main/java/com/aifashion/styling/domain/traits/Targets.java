package com.aifashion.styling.domain.traits;

/** How much insulation (clo) a day asks for. */
public final class Targets {

	private Targets() {
	}

	/**
	 * STYLE-RULES W2 / weather.md WX-03: target outfit clo for a walking city commuter at the design (apparent)
	 * temperature. A curve fitted to the Korean temperature-to-clothes table, not a published model.
	 */
	public static double targetClo(double designTempC) {
		double t = designTempC;
		double clo;
		if (t >= 28) {
			clo = 0.30;
		}
		// The two branches meet 0.002 apart at 20 °C; 20 belongs to the cold branch (0.65, the work unit's anchor).
		else if (t > 20) {
			clo = 0.30 + 0.044 * (28 - t);
		}
		else {
			// Below 5 °C the slope flattens (0.035/°C): Korean winter formulas (FORMULAS F-KW, 2026-11-30) dress a
			// short city commute at -10 °C in about 2.0 clo, not the 2.3 the straight line asks for.
			clo = t >= 5 ? 0.65 + 0.055 * (20 - t) : 0.65 + 0.055 * 15 + 0.035 * (5 - t);
		}
		return Math.clamp(clo, 0.25, 2.6);
	}

	/**
	 * ASHRAE 55 Fig. 5-1 indoor clothing vs outdoor air temperature (Schiavon and Lee 2013), as pythermalcomfort
	 * clo_tout (MIT) computes it. Only a cross-check for targetClo in tests, not used by the rules.
	 */
	public static double indoorClo(double outdoorTempC) {
		double t = outdoorTempC;
		double clo;
		if (t < -5) {
			clo = 1.0;
		}
		else if (t < 5) {
			clo = 0.818 - 0.0364 * t;
		}
		else if (t < 26) {
			clo = Math.pow(10, -0.1635 - 0.0066 * t);
		}
		else {
			clo = 0.46;
		}
		return Math.round(clo * 100.0) / 100.0;
	}

}
