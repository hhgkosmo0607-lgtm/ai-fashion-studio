package com.aifashion.styling.domain;

/**
 * An item the AI proposes that the user does not have. Deliberately has no brand, product name, price or URL field:
 * the lookbook must never present a real product (PRD scope).
 */
public record SuggestedItem(String descriptionKo, String descriptionEn, String colorNameKo, String hex, String material) {

	public SuggestedItem {
		if (descriptionKo == null || descriptionKo.isBlank()) {
			throw new IllegalArgumentException("a suggested item needs a description");
		}
		if (hex != null && !hex.matches("#[0-9A-Fa-f]{6}")) {
			hex = null;
		}
	}

}
