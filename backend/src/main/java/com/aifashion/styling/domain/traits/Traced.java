package com.aifashion.styling.domain.traits;

import java.util.Objects;

/** A garment value with where it came from. A null value (unknown) is always DEFAULT; DEFAULT may also carry a fallback. */
public record Traced<T>(T value, Provenance provenance) {

	public Traced {
		Objects.requireNonNull(provenance, "provenance");
	}

	public static <T> Traced<T> read(T value) {
		return new Traced<>(value, Provenance.READ);
	}

	public static <T> Traced<T> unknown() {
		return new Traced<>(null, Provenance.DEFAULT);
	}

	/** READ when the shape has it, else the guess from text (INFERRED), else unknown. */
	static <T> Traced<T> of(T read, T inferred) {
		if (read != null) {
			return read(read);
		}
		return inferred != null ? new Traced<>(inferred, Provenance.INFERRED) : unknown();
	}

	public boolean known() {
		return value != null;
	}

}
