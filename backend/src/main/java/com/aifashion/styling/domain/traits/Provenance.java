package com.aifashion.styling.domain.traits;

/**
 * Where a garment value came from. The style rules reject an outfit only over values that were READ (STYLE-RULES §3
 * "모르는 값으로는 절대 금지하지 않는다"); INFERRED and DEFAULT values may only move a score.
 */
public enum Provenance {
	/** Set in the garment's shape (photo analysis or the user). */
	READ,
	/** Guessed from free text (sub-type, fit, length, material). */
	INFERRED,
	/** Nothing to go on: a fallback value, or none. */
	DEFAULT
}
