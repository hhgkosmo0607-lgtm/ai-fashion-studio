package com.aifashion.explainer.domain;

import java.util.List;
import java.util.Objects;

/**
 * Holds one editable slide: its text, its structured diagram, the photo it should carry (any page that reads better
 * with a picture, always for PHOTO slides) and the small English label printed above the title.
 */
public record SlideDraft(String id, int position, SlideKind kind, String title, List<Sentence> sentences, DiagramSpec diagram,
		PhotoSpec photo, String labelEn) {

	/** A slide without a label of its own (the page kind is printed instead). */
	public SlideDraft(String id, int position, SlideKind kind, String title, List<Sentence> sentences, DiagramSpec diagram,
			PhotoSpec photo) {
		this(id, position, kind, title, sentences, diagram, photo, "");
	}

	/** A slide without a photo. */
	public SlideDraft(String id, int position, SlideKind kind, String title, List<Sentence> sentences, DiagramSpec diagram) {
		this(id, position, kind, title, sentences, diagram, null, "");
	}

	public SlideDraft {
		Objects.requireNonNull(id);
		Objects.requireNonNull(kind);
		Objects.requireNonNull(title);
		sentences = List.copyOf(sentences);
		Objects.requireNonNull(diagram);
		// rows saved before 2026-11-18 have no label
		labelEn = labelEn == null ? "" : labelEn.strip();
	}
}
