package com.aifashion.platform.color;

import java.util.Locale;
import java.util.Objects;

public record Rgb(int r, int g, int b) {

	public Rgb {
		if (r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) {
			throw new IllegalArgumentException("RGB channels must be between 0 and 255");
		}
	}

	public static Rgb fromHex(String hex) {
		Objects.requireNonNull(hex, "hex");
		if (!hex.matches("#[0-9a-fA-F]{6}")) {
			throw new IllegalArgumentException("Expected #RRGGBB");
		}
		int value = Integer.parseInt(hex.substring(1), 16);
		return new Rgb((value >> 16) & 255, (value >> 8) & 255, value & 255);
	}

	public String toHex() {
		return String.format(Locale.ROOT, "#%02X%02X%02X", r, g, b);
	}

}
