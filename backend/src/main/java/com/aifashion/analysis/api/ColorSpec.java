package com.aifashion.analysis.api;

/**
 * @param role PRIMARY, SECONDARY or ACCENT
 */
public record ColorSpec(String nameKo, String nameEn, String hex, String role) {

	public ColorSpec {
		if (hex == null || !hex.matches("#[0-9A-Fa-f]{6}")) {
			throw new IllegalArgumentException("hex must be #RRGGBB: " + hex);
		}
		hex = hex.toUpperCase();
	}

}
