package com.aifashion.explainer.domain;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Validates a complete editorial and supplies stable content identities for review. */
public record Manuscript(String topic, String titleKo, String titleEn, List<SlideDraft> slides, Genre genre, String caption) {

	/** Tables and drawings fill their page; every other kind may carry a photo (user 2026-11-19: "가급적 모든 장에"). */
	private static final Set<SlideKind> NO_PHOTO = Set.of(SlideKind.DIAGRAM, SlideKind.COMPARISON);

	/** Item id of the post caption in verification and decisions. */
	public static final String CAPTION_ITEM = "cap";

	public Manuscript {
		slides = List.copyOf(slides);
		// rows saved before 2026-11-18 have no genre, before 2026-11-19 no caption
		genre = genre == null ? Genre.HERITAGE : genre;
		caption = caption == null ? "" : caption.strip();
	}

	public Manuscript(String topic, String titleKo, String titleEn, List<SlideDraft> slides, Genre genre) {
		this(topic, titleKo, titleEn, slides, genre, "");
	}

	public Manuscript(String topic, String titleKo, String titleEn, List<SlideDraft> slides) {
		this(topic, titleKo, titleEn, slides, Genre.HERITAGE, "");
	}

	/** The same piece with other slides (a slide removed or its text changed). */
	public Manuscript withSlides(List<SlideDraft> changed) {
		return new Manuscript(topic, titleKo, titleEn, changed, genre, caption);
	}

	public List<String> problems() {
		var result = new ArrayList<String>();
		int count = slides.size();
		if (count < 9 || count > 20) {
			result.add("SLIDE_COUNT:" + count);
		}
		if (count == 0) {
			return List.copyOf(result);
		}
		if (slides.getFirst().kind() != SlideKind.COVER) {
			result.add("FIRST_NOT_COVER:1");
		}
		if (slides.getLast().kind() != SlideKind.SUMMARY) {
			result.add("LAST_NOT_SUMMARY:" + count);
		}
		if (slides.stream().noneMatch(s -> s.kind() == SlideKind.DEFINITION)) {
			result.add("NO_DEFINITION");
		}
		int distinct = (int) slides.stream().map(SlideDraft::kind).distinct().count();
		int needed = (count + 1) / 2;
		if (distinct < needed) {
			result.add("TYPES_TOO_FEW:" + distinct + "<" + needed);
		}
		var sentenceIds = new HashSet<String>();
		var slideIds = new HashSet<String>();
		for (int i = 0; i < count; i++) {
			var slide = slides.get(i);
			int position = i + 1;
			if (slide.position() != position) {
				result.add("POSITION:" + position);
			}
			if (i >= 2 && slide.kind() == slides.get(i - 1).kind() && slide.kind() == slides.get(i - 2).kind()) {
				result.add("SAME_KIND_3_IN_ROW:" + position);
			}
			if (slide.kind() == SlideKind.PHOTO && slide.photo() == null
					|| NO_PHOTO.contains(slide.kind()) && slide.photo() != null) {
				result.add("PHOTO_SPEC:" + position);
			}
			if (position == 1 && caption.length() > 600) {
				result.add("CAPTION_TOO_LONG");
			}
			if (slide.labelEn().length() > 28) {
				result.add("LABEL_TOO_LONG:" + position);
			}
			int maxSentences = Set.of(SlideKind.CHECKLIST, SlideKind.GLOSSARY).contains(slide.kind()) ? 5 : 3;
			if (slide.sentences().size() > maxSentences) {
				result.add("TOO_MANY_SENTENCES:" + position);
			}
			int length = slide.sentences().stream().mapToInt(s -> s.text().length()).sum();
			// measured with the renderer (2026-11-27): 120 characters fit every page kind at its allowed number of lines; 130 and
			// more overflow the table, myth and checklist pages
			if (length > 120) {
				result.add("TEXT_TOO_LONG:" + position);
			}
			if (slide.title().length() > 24) {
				result.add("TITLE_TOO_LONG:" + position);
			}
			// a title wraps only at spaces; one word of 11 characters or more runs past the page edge
			if (Arrays.stream(slide.title().split("\\s+")).anyMatch(word -> word.length() > 10)) {
				result.add("TITLE_WORD_TOO_LONG:" + position);
			}
			if (!slideIds.add(itemPrefix(slide.id()))) {
				result.add("DUPLICATE_SLIDE_ID:" + slide.id());
			}
			for (var sentence : slide.sentences()) {
				if (!sentenceIds.add(sentence.id())) {
					result.add("DUPLICATE_SENTENCE_ID:" + sentence.id());
				}
			}
			if (slide.kind() == SlideKind.DIAGRAM && !Set.of(DiagramSpec.Kind.WEAVE, DiagramSpec.Kind.STEPS,
					DiagramSpec.Kind.TIMELINE, DiagramSpec.Kind.SWATCH).contains(slide.diagram().kind())) {
				result.add("DIAGRAM_MISSING:" + position);
			}
			if (slide.kind() == SlideKind.COMPARISON && slide.diagram().kind() != DiagramSpec.Kind.COMPARE) {
				result.add("COMPARISON_MISSING:" + position);
			}
			// the renderer draws only well-formed data; a gap found here costs an edit, found at render it costs a re-approval
			if (!slide.diagram().wellFormed()) {
				result.add("DIAGRAM_DATA:" + position);
			}
		}
		return List.copyOf(result);
	}

	/** Slides with a photo, each of which costs one generated image. */
	public int photoCount() {
		return (int) slides.stream().filter(s -> s.photo() != null).count();
	}

	/** Includes every field that can change the displayed content or verification input. */
	public String hash() {
		try {
			var bytes = new ByteArrayOutputStream();
			var out = new DataOutputStream(bytes);
			write(out, topic);
			write(out, titleKo);
			write(out, titleEn);
			// written only when present, so manuscripts saved before captions existed keep their hash
			if (!caption.isEmpty()) {
				write(out, caption);
			}
			out.writeInt(slides.size());
			for (var slide : slides) {
				write(out, slide.id());
				out.writeInt(slide.position());
				write(out, slide.kind().name());
				write(out, slide.title());
				out.writeInt(slide.sentences().size());
				for (var sentence : slide.sentences()) {
					write(out, sentence.id());
					write(out, sentence.text());
					write(out, sentence.kind().name());
				}
				var diagram = slide.diagram();
				write(out, diagram.kind().name());
				write(out, diagram.weavePreset());
				writeStrings(out, diagram.columns());
				out.writeInt(diagram.rows().size());
				for (var row : diagram.rows()) {
					write(out, row.label());
					writeStrings(out, row.cells());
				}
				out.writeInt(diagram.steps().size());
				for (var step : diagram.steps()) {
					write(out, step.label());
					write(out, step.detail());
				}
				write(out, slide.photo() == null ? null : slide.photo().purpose().name());
				write(out, slide.photo() == null ? null : slide.photo().briefEn());
				// written only when present, so manuscripts saved before labels existed keep their hash
				if (!slide.labelEn().isEmpty()) {
					write(out, slide.labelEn());
				}
			}
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
		} catch (IOException | NoSuchAlgorithmException e) {
			throw new IllegalStateException("Cannot hash manuscript", e);
		}
	}

	private static void writeStrings(DataOutputStream out, List<String> values) throws IOException {
		out.writeInt(values.size());
		for (var value : values) {
			write(out, value);
		}
	}

	private static void write(DataOutputStream out, String value) throws IOException {
		if (value == null) {
			out.writeInt(-1);
			return;
		}
		var bytes = value.getBytes(StandardCharsets.UTF_8);
		out.writeInt(bytes.length);
		out.write(bytes);
	}

	/**
	 * One checkable piece of the manuscript. {@code checkText} is what verification and decisions hash (do not change
	 * it, or recorded decisions go stale); {@code label} and {@code text} are for showing it to a person.
	 */
	public record Item(String id, String label, String text, String checkText, boolean sentence, String tag) {

		/** "label: text", or the text alone when there is no label. */
		public String shown() {
			return label.isEmpty() ? text : label + ": " + text;
		}

	}

	private static final java.util.regex.Pattern NUMBERED_SLIDE = java.util.regex.Pattern.compile("slide-(\\d{1,4})");

	/**
	 * The start of a page's item ids comes from the page's own id, never from where it stands: taking a page out or
	 * moving one must leave every other page's decisions and findings where they are. It used to be the position, so
	 * dropping one photo page turned every later title and table cell back into "to be checked" and attached the
	 * verifier's findings to the wrong pages (review of 2026-11-27). The writer names pages slide-NN; those keep the
	 * sNN form the stored decisions already use.
	 */
	static String itemPrefix(String slideId) {
		var numbered = NUMBERED_SLIDE.matcher(slideId);
		return numbered.matches() ? "s%02d".formatted(Integer.parseInt(numbered.group(1))) : slideId;
	}

	/**
	 * Every checkable item in reading order. The single owner of the item id rules (sNN-t titles, sentence ids,
	 * sNN-rRcC table cells and swatch notes, sNN-d weave diagrams, sNN-stK steps and timeline points), which mirror
	 * the trial tool so decisions survive unrelated edits. {@code tag} tells the verifier what kind of line it is.
	 */
	public List<Item> itemList() {
		var items = new ArrayList<Item>();
		for (var slide : slides) {
			String prefix = itemPrefix(slide.id());
			items.add(new Item(prefix + "-t", "", slide.title(), slide.title(), false, "title"));
			for (var sentence : slide.sentences()) {
				items.add(new Item(sentence.id(), "", sentence.text(), sentence.text(), true, sentence.kind().name()));
			}
			var diagram = slide.diagram();
			switch (diagram.kind()) {
				case COMPARE -> {
					for (int row = 0; row < diagram.rows().size(); row++) {
						var cells = diagram.rows().get(row).cells();
						for (int col = 0; col < cells.size(); col++) {
							String column = col < diagram.columns().size() ? diagram.columns().get(col) : "";
							String label = diagram.rows().get(row).label() + " / " + column;
							items.add(new Item(prefix + "-r" + (row + 1) + "c" + (col + 1), label, cells.get(col), cells.get(col),
									false, "table: " + label));
						}
					}
				}
				case SWATCH -> {
					for (int row = 0; row < diagram.rows().size(); row++) {
						var swatch = diagram.rows().get(row);
						String note = swatch.cells().size() > 1 ? swatch.cells().get(1) : "";
						items.add(new Item(prefix + "-r" + (row + 1) + "c1", swatch.label(), note, swatch.label() + ": " + note,
								false, "color"));
					}
				}
				case WEAVE -> items.add(new Item(prefix + "-d", "직조 도식", diagram.weavePreset(),
						diagram.weavePreset() + "|" + slide.title(), false, "diagram WEAVE"));
				case STEPS, TIMELINE -> {
					for (int step = 0; step < diagram.steps().size(); step++) {
						var value = diagram.steps().get(step);
						items.add(new Item(prefix + "-st" + (step + 1), value.label(), value.detail(),
								value.label() + ": " + value.detail(), false, diagram.kind() == DiagramSpec.Kind.TIMELINE ? "timeline" : "step"));
					}
				}
				case NONE -> { }
			}
		}
		if (!caption.isEmpty()) {
			items.add(new Item(CAPTION_ITEM, "게시글 캡션", caption, caption, false, "post caption"));
		}
		return List.copyOf(items);
	}

	/**
	 * The item a diagram finding about the page {@code slideKey} (a page id, as the verifier names it) belongs to: the
	 * weave item of a weave page, else the page's title, which stands for the page. Null when no such page.
	 */
	public String diagramItem(String slideKey) {
		for (var slide : slides) {
			String prefix = itemPrefix(slide.id());
			if (slide.id().equals(slideKey) || prefix.equals(slideKey) || prefix.equals(itemPrefix(slideKey))) {
				return slide.diagram().kind() == DiagramSpec.Kind.WEAVE ? prefix + "-d" : prefix + "-t";
			}
		}
		return null;
	}

	/** Item id → the text verification checks and decisions hash. */
	public Map<String, String> items() {
		var items = new LinkedHashMap<String, String>();
		itemList().forEach(item -> items.put(item.id(), item.checkText()));
		return Collections.unmodifiableMap(items);
	}
}
