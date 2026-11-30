package com.aifashion.explainer.api;

import java.util.List;

/** Carries editable editorial content across the module boundary. */
public record ManuscriptView(String topic, String titleKo, String titleEn, List<Slide> slides, String genre, String caption) {

	public ManuscriptView(String topic, String titleKo, String titleEn, List<Slide> slides, String genre) {
		this(topic, titleKo, titleEn, slides, genre, "");
	}

	/** A manuscript in the default design. */
	public ManuscriptView(String topic, String titleKo, String titleEn, List<Slide> slides) {
		this(topic, titleKo, titleEn, slides, null, "");
	}

	/**
	 * Gives a web client stable IDs for slide editing.
	 * @param labelEn the small English label above the title; empty prints the page kind
	 */
	public record Slide(String id, int position, String kind, String title, List<Sentence> sentences, Diagram diagram,
			Photo photo, String labelEn) {

		public Slide(String id, int position, String kind, String title, List<Sentence> sentences, Diagram diagram, Photo photo) {
			this(id, position, kind, title, sentences, diagram, photo, "");
		}

		/** A slide without a photo. */
		public Slide(String id, int position, String kind, String title, List<Sentence> sentences, Diagram diagram) {
			this(id, position, kind, title, sentences, diagram, null, "");
		}
	}
	/** What the slide's photo shows; null when the slide has none. */
	public record Photo(String purpose, String briefEn) { }
	/** Identifies a claim independently of its current text. */
	public record Sentence(String id, String text, String kind) { }
	/** Keeps diagrams in the schema's restricted shape. */
	public record Diagram(String kind, String weavePreset, List<String> columns, List<Row> rows, List<Step> steps) { }
	/** Holds one labeled comparison row. */
	public record Row(String label, List<String> cells) { }
	/** Holds one diagram step. */
	public record Step(String label, String detail) { }
}
