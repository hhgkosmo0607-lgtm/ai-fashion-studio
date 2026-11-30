package com.aifashion.export.domain;

import java.util.List;
import java.util.UUID;

/**
 * What the export needs from an approved explainer, in export's own terms: the pages as written and the photos the
 * user accepted. The application layer builds it from the explainer module's view, so this domain stays independent
 * of that module's API.
 */
public record ExplainerSource(String topic, String titleKo, String titleEn, List<Page> pages, List<Photo> photos,
		String genre, String caption) {

	public ExplainerSource(String topic, String titleKo, String titleEn, List<Page> pages, List<Photo> photos, String genre) {
		this(topic, titleKo, titleEn, pages, photos, genre, "");
	}

	public ExplainerSource(String topic, String titleKo, String titleEn, List<Page> pages, List<Photo> photos) {
		this(topic, titleKo, titleEn, pages, photos, "HERITAGE", "");
	}


	public ExplainerSource {
		pages = List.copyOf(pages);
		photos = List.copyOf(photos);
		genre = genre == null ? "HERITAGE" : genre;
		caption = caption == null ? "" : caption;
	}

	public record Page(String id, int position, String kind, String title, List<String> sentences, Diagram diagram,
			String labelEn) {

		public Page(String id, int position, String kind, String title, List<String> sentences, Diagram diagram) {
			this(id, position, kind, title, sentences, diagram, "");
		}

		public Page {
			sentences = List.copyOf(sentences);
			labelEn = labelEn == null ? "" : labelEn;
		}

	}

	public record Diagram(String kind, String weavePreset, List<String> columns, List<Row> rows, List<Step> steps) {

		public static final Diagram NONE = new Diagram("NONE", null, List.of(), List.of(), List.of());

	}

	public record Row(String label, List<String> cells) {
	}

	public record Step(String label, String detail) {
	}

	/**
	 * An accepted photo for the page with {@code pageId}.
	 * @param people true for full-length shots of people, which need a tall pane and a crop that keeps the head
	 */
	public record Photo(String pageId, UUID imageId, boolean people) {

		public Photo(String pageId, UUID imageId) {
			this(pageId, imageId, false);
		}
	}

}
