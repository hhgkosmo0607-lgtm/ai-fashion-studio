package com.aifashion.styling.domain.traits.color;

import java.util.Locale;
import java.util.Optional;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.styling.domain.traits.color.ColorClassTable.Region;

/**
 * One garment colour as the colour rules compute with it (color.md P1–P2).
 *
 * @param rybHue painter's wheel hue 0–360 (RybHue)
 * @param neutral which neutral, or null for a chromatic colour
 * @param temperature null when the colour is too grey to be warm or cool
 */
public record ColorTraits(String hex, Role role, Lab lab, Lch lch, double rybHue, ColorClass colorClass,
		Neutral neutral, Saturation saturation, Temperature temperature) {

	public enum Role { PRIMARY, SECONDARY, ACCENT }

	/** MUTED C* < 30, VIVID C* > 50 (P2); in between MODERATE. */
	public enum Saturation { MUTED, MODERATE, VIVID }

	public enum Temperature { WARM, COOL }

	/**
	 * @param denim the garment is denim (material or sub-type), so blue counts as the DENIM neutral
	 */
	public static ColorTraits of(ColorSpec spec, boolean denim, ColorClassTable table) {
		Lab lab = Lab.fromHex(spec.hex());
		Lch lch = lab.lch();
		double ryb = RybHue.fromHsvHue(RybHue.hsvHue(spec.hex()));
		String name = ((spec.nameEn() == null ? "" : spec.nameEn()) + " " + (spec.nameKo() == null ? "" : spec.nameKo()))
			.toLowerCase(Locale.ROOT);
		Optional<Neutral> named = table.names().find(name);

		ColorClass cls;
		Neutral neutral;
		if (named.filter(ColorTraits::achromaticName).isPresent()) {
			cls = ColorClass.ACHROMATIC;
			neutral = named.get();
		}
		else if (table.achromatic().contains(lch)) {
			cls = ColorClass.ACHROMATIC;
			neutral = table.achromaticSplit().stream().filter(r -> r.bounds().contains(lch)).map(Region::neutral)
				.findFirst().orElse(Neutral.GREY);
		}
		else {
			neutral = fashionNeutral(lch, denim, named, table);
			cls = neutral == null ? ColorClass.CHROMATIC : ColorClass.FASHION_NEUTRAL;
		}

		Saturation saturation = table.muted().contains(lch) ? Saturation.MUTED
				: table.vivid().contains(lch) ? Saturation.VIVID : Saturation.MODERATE;
		Temperature temperature = table.noTemperature().contains(lch) ? null
				: table.warmRyb().containsHue(ryb) ? Temperature.WARM : Temperature.COOL;
		return new ColorTraits(spec.hex(), role(spec.role()), lab, lch, ryb, cls, neutral, saturation, temperature);
	}

	private static Neutral fashionNeutral(Lch lch, boolean denim, Optional<Neutral> named, ColorClassTable table) {
		for (Region r : table.neutrals()) {
			if (r.neutral() == Neutral.DENIM && !denim) {
				continue;
			}
			if (r.bounds().contains(lch)) {
				// One region holds camel, beige and khaki (P2); the colour's name tells them apart.
				if (r.neutral() == Neutral.BEIGE) {
					return named.filter(n -> n == Neutral.CAMEL || n == Neutral.KHAKI).orElse(Neutral.BEIGE);
				}
				return r.neutral();
			}
		}
		return null;
	}

	private static boolean achromaticName(Neutral n) {
		return n == Neutral.BLACK || n == Neutral.WHITE || n == Neutral.GREY;
	}

	private static Role role(String role) {
		if (role != null) {
			for (Role r : Role.values()) {
				if (r.name().equalsIgnoreCase(role.trim())) {
					return r;
				}
			}
		}
		// The analysis promises one of the three; anything else is treated as a supporting colour.
		return Role.SECONDARY;
	}

}
