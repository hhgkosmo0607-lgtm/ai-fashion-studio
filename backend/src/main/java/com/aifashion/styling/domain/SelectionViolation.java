package com.aifashion.styling.domain;

/**
 * @param code UNKNOWN_GARMENT, SUGGESTION_NOT_ALLOWED, ANCHOR_MISSING, NOT_OWNED, ARCHIVED_GARMENT, SLOT_CONFLICT,
 * INCOMPLETE_OUTFIT or DUPLICATE_OUTFIT (DOMAIN-MODEL §3)
 */
public record SelectionViolation(int position, String code, String detail) {

	@Override
	public String toString() {
		return "outfit " + position + ": " + code + " (" + detail + ")";
	}

}
