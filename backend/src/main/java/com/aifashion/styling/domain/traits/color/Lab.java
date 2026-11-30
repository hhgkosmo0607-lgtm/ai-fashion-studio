package com.aifashion.styling.domain.traits.color;

/**
 * CIELAB colour (D65, 2° observer). Conversion ported from michel-leonard/ciede2000-color-matching
 * (experiments/style-rules/vendor/rgb-xyz-lab.java), released into the public domain - see THIRD-PARTY-NOTICES.md.
 */
public record Lab(double l, double a, double b) {

	private static final double REF_X = 95.047;
	private static final double REF_Y = 100.000;
	private static final double REF_Z = 108.883;

	/** "#RRGGBB" (sRGB) → CIELAB. */
	public static Lab fromHex(String hex) {
		if (hex == null || !hex.matches("#[0-9A-Fa-f]{6}")) {
			throw new IllegalArgumentException("hex must be #RRGGBB: " + hex);
		}
		int n = Integer.parseInt(hex.substring(1), 16);
		return fromRgb((n >> 16 & 0xff) / 255.0, (n >> 8 & 0xff) / 255.0, (n & 0xff) / 255.0);
	}

	/** sRGB channels in 0..1. */
	static Lab fromRgb(double r, double g, double b) {
		r = linear(r);
		g = linear(g);
		b = linear(b);
		double x = r * 41.24564390896921145 + g * 35.75760776439090507 + b * 18.04374830853290341;
		double y = r * 21.26728514056222474 + g * 71.51521552878181013 + b * 7.21749933075596513;
		double z = r * 1.93338955823293176 + g * 11.91919550818385936 + b * 95.03040770337479886;
		double fx = f(x / REF_X);
		double fy = f(y / REF_Y);
		double fz = f(z / REF_Z);
		return new Lab(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz));
	}

	public Lch lch() {
		double h = Math.toDegrees(Math.atan2(b, a));
		return new Lch(l, Math.hypot(a, b), h < 0 ? h + 360.0 : h);
	}

	private static double linear(double c) {
		return c < 0.040448236277105097 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
	}

	private static double f(double t) {
		return t < 216.0 / 24389.0 ? (841.0 / 108.0) * t + 4.0 / 29.0 : Math.cbrt(t);
	}

}
