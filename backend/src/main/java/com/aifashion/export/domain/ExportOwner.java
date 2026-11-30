package com.aifashion.export.domain;

import java.util.Objects;
import java.util.UUID;

/** Identifies which editorial owns a slide or rendered file. */
public record ExportOwner(Kind kind, UUID id) {
	public enum Kind { LOOKBOOK, EXPLAINER }

	public ExportOwner {
		Objects.requireNonNull(kind);
		Objects.requireNonNull(id);
	}

	public static ExportOwner lookbook(UUID id) { return new ExportOwner(Kind.LOOKBOOK, id); }
	public static ExportOwner explainer(UUID id) { return new ExportOwner(Kind.EXPLAINER, id); }
}
