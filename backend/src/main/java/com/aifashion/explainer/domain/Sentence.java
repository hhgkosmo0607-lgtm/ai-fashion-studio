package com.aifashion.explainer.domain;

import java.util.Objects;

/** Keeps a stable review identity when sentence text changes. */
public record Sentence(String id, String text, Kind kind) {
	public Sentence {
		Objects.requireNonNull(id);
		Objects.requireNonNull(text);
		Objects.requireNonNull(kind);
	}

	/** Separates factual claims from suggestions. */
	public enum Kind { FACT, OPINION }
}
