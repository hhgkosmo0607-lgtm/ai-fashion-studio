package com.aifashion.styling.domain.traits.color;

/**
 * CIEDE2000 colour difference ΔE00. Ported from michel-leonard/ciede2000-color-matching
 * (experiments/style-rules/vendor/ciede-2000.java), released into the public domain, not affiliated with the CIE - see
 * THIRD-PARTY-NOTICES.md. Uses the mean-hue line of Sharma's formulation so it matches the Sharma et al. (2005) test
 * data.
 */
public final class Ciede2000 {

	private Ciede2000() {
	}

	public static double deltaE(Lab x, Lab y) {
		final double kL = 1.0, kC = 1.0, kH = 1.0;
		final double l1 = x.l(), a1 = x.a(), b1 = x.b();
		final double l2 = y.l(), a2 = y.a(), b2 = y.b();
		double n = (Math.sqrt(a1 * a1 + b1 * b1) + Math.sqrt(a2 * a2 + b2 * b2)) * 0.5;
		n = n * n * n * n * n * n * n;
		n = 1.0 + 0.5 * (1.0 - Math.sqrt(n / (n + 6103515625.0)));
		final double c1 = Math.sqrt(a1 * a1 * n * n + b1 * b1);
		final double c2 = Math.sqrt(a2 * a2 * n * n + b2 * b2);
		double h1 = Math.atan2(b1, a1 * n);
		double h2 = Math.atan2(b2, a2 * n);
		if (h1 < 0.0) {
			h1 += 2.0 * Math.PI;
		}
		if (h2 < 0.0) {
			h2 += 2.0 * Math.PI;
		}
		n = Math.abs(h2 - h1);
		if (Math.PI - 1E-14 < n && n < Math.PI + 1E-14) {
			n = Math.PI;
		}
		double hm = (h1 + h2) * 0.5;
		double hd = (h2 - h1) * 0.5;
		if (Math.PI < n) {
			hd += Math.PI;
			hm += hm < Math.PI ? Math.PI : -Math.PI;
		}
		final double p = 36.0 * hm - 55.0 * Math.PI;
		n = (c1 + c2) * 0.5;
		n = n * n * n * n * n * n * n;
		final double rT = -2.0 * Math.sqrt(n / (n + 6103515625.0))
				* Math.sin(Math.PI / 3.0 * Math.exp(p * p / (-25.0 * Math.PI * Math.PI)));
		n = (l1 + l2) * 0.5;
		n = (n - 50.0) * (n - 50.0);
		final double l = (l2 - l1) / (kL * (1.0 + 0.015 * n / Math.sqrt(20.0 + n)));
		final double t = 1.0 + 0.24 * Math.sin(2.0 * hm + Math.PI * 0.5)
				+ 0.32 * Math.sin(3.0 * hm + 8.0 * Math.PI / 15.0)
				- 0.17 * Math.sin(hm + Math.PI / 3.0)
				- 0.20 * Math.sin(4.0 * hm + 3.0 * Math.PI / 20.0);
		n = c1 + c2;
		final double h = 2.0 * Math.sqrt(c1 * c2) * Math.sin(hd) / (kH * (1.0 + 0.0075 * n * t));
		final double c = (c2 - c1) / (kC * (1.0 + 0.0225 * n));
		return Math.sqrt(l * l + h * h + c * c + c * h * rT);
	}

}
