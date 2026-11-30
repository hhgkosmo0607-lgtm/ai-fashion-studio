package com.aifashion.styling.application.port;

import java.util.Optional;

/** Port to the one row of styling settings (work unit SR-11): cold sensitivity and thermal underwear. */
public interface StylePrefs {

	/** The saved settings; empty until the user changes one. */
	Optional<Prefs> current();

	/** Replaces the saved settings: there is only ever one row. */
	void save(Prefs prefs);

	default Prefs currentOrDefault() {
		return current().orElse(Prefs.DEFAULT);
	}

	/**
	 * How the cold feels to the user (STYLE-RULES §9, WX-34).
	 * @param offsetC added to the apparent temperature: COLD reads the day 3 °C colder, HEAT 3 °C warmer
	 */
	enum ColdSensitivity {
		COLD(-3), NORMAL(0), HEAT(3);

		private final double offsetC;

		ColdSensitivity(double offsetC) {
			this.offsetC = offsetC;
		}

		public double offsetC() {
			return offsetC;
		}
	}

	record Prefs(ColdSensitivity coldSensitivity, boolean thermalUnderwear) {

		public static final Prefs DEFAULT = new Prefs(ColdSensitivity.NORMAL, false);

		public Prefs {
			if (coldSensitivity == null) {
				throw new IllegalArgumentException("coldSensitivity is COLD, NORMAL or HEAT");
			}
		}

	}

}
