package com.aifashion.styling.domain;

public record PaletteColor(String nameKo, String nameEn, String hex) {

	public PaletteColor {
		if (hex == null || !hex.matches("#[0-9A-Fa-f]{6}")) {
			throw new IllegalArgumentException("palette hex must be #RRGGBB: " + hex);
		}
		hex = hex.toUpperCase();
	}

}
