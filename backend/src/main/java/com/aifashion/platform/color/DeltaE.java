package com.aifashion.platform.color;

public final class DeltaE {

	private DeltaE() {
	}

	public static double ciede2000(Lab first, Lab second) {
		double meanChroma = (Math.hypot(first.a(), first.b()) + Math.hypot(second.a(), second.b())) / 2;
		double g = 0.5 * (1 - chromaFactor(meanChroma));
		double a1 = (1 + g) * first.a();
		double a2 = (1 + g) * second.a();
		double c1 = Math.hypot(a1, first.b());
		double c2 = Math.hypot(a2, second.b());
		double h1 = hue(a1, first.b());
		double h2 = hue(a2, second.b());
		double deltaHue = h2 - h1;
		if (c1 * c2 == 0) {
			deltaHue = 0;
		}
		else if (deltaHue > 180) {
			deltaHue -= 360;
		}
		else if (deltaHue < -180) {
			deltaHue += 360;
		}
		double meanHue;
		if (c1 * c2 == 0) {
			meanHue = h1 + h2;
		}
		else if (Math.abs(h1 - h2) <= 180) {
			meanHue = (h1 + h2) / 2;
		}
		else {
			meanHue = (h1 + h2 + (h1 + h2 < 360 ? 360 : -360)) / 2;
		}
		double meanL = (first.l() + second.l()) / 2;
		double meanC = (c1 + c2) / 2;
		double t = 1 - 0.17 * cos(meanHue - 30) + 0.24 * cos(2 * meanHue)
				+ 0.32 * cos(3 * meanHue + 6) - 0.20 * cos(4 * meanHue - 63);
		double lightnessOffset = (meanL - 50) * (meanL - 50);
		double sl = 1 + 0.015 * lightnessOffset / Math.sqrt(20 + lightnessOffset);
		double sc = 1 + 0.045 * meanC;
		double sh = 1 + 0.015 * meanC * t;
		double theta = 30 * Math.exp(-Math.pow((meanHue - 275) / 25, 2));
		double rt = -2 * chromaFactor(meanC) * sin(2 * theta);
		double dl = (second.l() - first.l()) / sl;
		double dc = (c2 - c1) / sc;
		double dh = 2 * Math.sqrt(c1 * c2) * sin(deltaHue / 2) / sh;
		return Math.sqrt(dl * dl + dc * dc + dh * dh + rt * dc * dh);
	}

	private static double chromaFactor(double chroma) {
		double power = Math.pow(chroma, 7);
		return Math.sqrt(power / (power + Math.pow(25, 7)));
	}

	private static double hue(double a, double b) {
		if (a == 0 && b == 0) {
			return 0;
		}
		double degrees = Math.toDegrees(Math.atan2(b, a));
		return degrees < 0 ? degrees + 360 : degrees;
	}

	private static double sin(double degrees) {
		return Math.sin(Math.toRadians(degrees));
	}

	private static double cos(double degrees) {
		return Math.cos(Math.toRadians(degrees));
	}

}
