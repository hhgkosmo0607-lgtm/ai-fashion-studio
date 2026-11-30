package com.aifashion.styling.domain.traits.color;

/**
 * Painter's (RYB) colour wheel hue, for the colour-wheel rules (analogous, complementary): color.md P1. Stretches the
 * red–yellow part of the HSV wheel so complements land where painters put them (red opposite green, not cyan).
 */
public final class RybHue {

	private RybHue() {
	}

	/** HSV hue 0–360 → RYB hue 0–360, piecewise linear. */
	public static double fromHsvHue(double hsv) {
		double h = ((hsv % 360.0) + 360.0) % 360.0;
		if (h < 60.0) {
			return h * 2.0;
		}
		if (h < 120.0) {
			return 120.0 + (h - 60.0);
		}
		if (h < 240.0) {
			return 180.0 + (h - 120.0) * 0.5;
		}
		return h;
	}

	/** HSV hue of "#RRGGBB"; 0 for greys. */
	public static double hsvHue(String hex) {
		int n = Integer.parseInt(hex.substring(1), 16);
		double r = (n >> 16 & 0xff) / 255.0, g = (n >> 8 & 0xff) / 255.0, b = (n & 0xff) / 255.0;
		double max = Math.max(r, Math.max(g, b));
		double min = Math.min(r, Math.min(g, b));
		double d = max - min;
		if (d == 0) {
			return 0.0;
		}
		double h;
		if (max == r) {
			h = ((g - b) / d) % 6.0;
		}
		else if (max == g) {
			h = (b - r) / d + 2.0;
		}
		else {
			h = (r - g) / d + 4.0;
		}
		h *= 60.0;
		return h < 0 ? h + 360.0 : h;
	}

}
