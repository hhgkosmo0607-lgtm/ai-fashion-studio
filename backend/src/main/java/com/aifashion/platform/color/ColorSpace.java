package com.aifashion.platform.color;

public final class ColorSpace {

	private static final double DELTA = 6.0 / 29.0;

	private ColorSpace() {
	}

	public static Lab toLab(Rgb rgb) {
		double r = linear(rgb.r());
		double g = linear(rgb.g());
		double b = linear(rgb.b());
		double x = labCurve((0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047);
		double y = labCurve(0.2126729 * r + 0.7151522 * g + 0.0721750 * b);
		double z = labCurve((0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883);
		return new Lab(116 * y - 16, 500 * (x - y), 200 * (y - z));
	}

	public static Rgb toRgb(Lab lab) {
		double y = (lab.l() + 16) / 116;
		double x = 0.95047 * inverseLabCurve(y + lab.a() / 500);
		double z = 1.08883 * inverseLabCurve(y - lab.b() / 200);
		y = inverseLabCurve(y);
		return new Rgb(encoded(3.2404542 * x - 1.5371385 * y - 0.4985314 * z),
				encoded(-0.9692660 * x + 1.8760108 * y + 0.0415560 * z),
				encoded(0.0556434 * x - 0.2040259 * y + 1.0572252 * z));
	}

	private static double linear(int channel) {
		double value = channel / 255.0;
		return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
	}

	private static int encoded(double value) {
		double channel = value <= 0.0031308 ? 12.92 * value : 1.055 * Math.pow(value, 1 / 2.4) - 0.055;
		return (int) Math.round(255 * Math.clamp(channel, 0, 1));
	}

	private static double labCurve(double value) {
		return value > DELTA * DELTA * DELTA ? Math.cbrt(value) : value / (3 * DELTA * DELTA) + 4.0 / 29;
	}

	private static double inverseLabCurve(double value) {
		return value > DELTA ? value * value * value : 3 * DELTA * DELTA * (value - 4.0 / 29);
	}

}
