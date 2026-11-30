package com.aifashion.styling.application;

import com.aifashion.styling.application.port.StylePrefs;
import com.aifashion.styling.application.port.StylePrefs.ColdSensitivity;
import com.aifashion.styling.application.port.StylePrefs.Prefs;

import org.springframework.stereotype.Service;

/**
 * The closet's styling settings (work unit SR-11). The web adapter calls this instead of the port, so what may be saved
 * is checked here.
 */
@Service
public class ClosetPrefs {

	private final StylePrefs prefs;

	ClosetPrefs(StylePrefs prefs) {
		this.prefs = prefs;
	}

	/** The saved settings, or NORMAL without thermal underwear while nothing is saved. */
	public Prefs prefs() {
		return prefs.currentOrDefault();
	}

	/** @param coldSensitivity the name of a {@link ColdSensitivity} */
	public Prefs save(String coldSensitivity, Boolean thermalUnderwear) {
		ColdSensitivity parsed;
		try {
			parsed = ColdSensitivity.valueOf(coldSensitivity);
		}
		catch (IllegalArgumentException | NullPointerException e) {
			throw new IllegalArgumentException("coldSensitivity is COLD, NORMAL or HEAT");
		}
		if (thermalUnderwear == null) {
			throw new IllegalArgumentException("thermalUnderwear is true or false");
		}
		var saved = new Prefs(parsed, thermalUnderwear);
		prefs.save(saved);
		return saved;
	}

}
