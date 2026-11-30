package com.aifashion.export.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import com.aifashion.platform.DomainException;

/** Freezes approved editorial text into slides without reading mutable explainer state. */
public final class ExplainerSlideComposer {

	private static final int MAX_PAGES = 20;

	/** Kinds whose text is a short statement and reads well over a photo; tables, diagrams and lists stay on paper. */
	private static final Set<String> PHOTO_BACKED = Set.of("DEFINITION", "ORIGIN", "STYLING_TIP", "CARE");

	private static final Map<String, String> KIND_EN = Map.ofEntries(Map.entry("DEFINITION", "Definition"),
			Map.entry("DIAGRAM", "Structure"), Map.entry("COMPARISON", "Compare"), Map.entry("CARE", "Care"),
			Map.entry("STYLING_TIP", "Styling"), Map.entry("ORIGIN", "Origin"), Map.entry("MYTH", "Myth & Fact"),
			Map.entry("CHECKLIST", "Checklist"), Map.entry("GLOSSARY", "Glossary"), Map.entry("SUMMARY", "Summary"),
			Map.entry("PHOTO", "Fabric"), Map.entry("COVER", "Cover"));

	public List<Slide> compose(UUID explainerId, ExplainerSource manuscript, Supplier<UUID> ids, Instant now) {
		List<Slide> result = new ArrayList<>();
		List<ExplainerSource.Page> source = manuscript.pages();
		// the carousel ends on the logo page while Instagram's 20-page limit leaves room for it
		boolean closing = source.size() < MAX_PAGES;
		int count = source.size() + (closing ? 1 : 0);
		for (int i = 0; i < source.size(); i++) {
			result.add(slide(explainerId, manuscript, source.get(i), SlideFormat.CAROUSEL_4x5, i + 1, count, ids, now));
		}
		if (closing) {
			result.add(closing(explainerId, manuscript, count, ids, now));
		}
		return List.copyOf(result);
	}

	/** "경사(warp): 원단 길이 방향…" → term and definition; a line without a colon is all definition. */
	static Map<String, String> term(String line) {
		int colon = line.indexOf(':');
		if (colon <= 0 || colon > 40) {
			return Map.of("term", "", "def", line.strip());
		}
		return Map.of("term", line.substring(0, colon).strip(), "def", line.substring(colon + 1).strip());
	}

	/**
	 * Short text is set in very large type for reading on a phone (user 2026-11-18: "글씨가 너무 작음"); a page with
	 * more text than that falls back to the smaller "dense" setting so nothing overflows.
	 */
	static boolean roomy(ExplainerSource.Page page) {
		int total = page.sentences().stream().mapToInt(String::length).sum();
		boolean shortLines = page.sentences().stream().allMatch(line -> line.length() <= 32);
		var d = page.diagram();
		boolean smallTable = d.rows().size() <= 4
				&& d.rows().stream().flatMap(row -> row.cells().stream()).allMatch(cell -> cell.length() <= 9) && d.columns().size() <= 2;
		boolean shortSteps = (d.steps().isEmpty() || total <= 40) && d.steps().size() <= 3 && d.steps().stream().allMatch(step -> step.detail().length() <= 18);
		return total <= 80 && shortLines && page.sentences().size() <= 4 && smallTable && shortSteps;
	}

	/** Keeps codes like "MA-1" or "B-15" on one line: a word joiner on both sides of a hyphen between letters or digits. */
	static String unbroken(String text) {
		return text.replaceAll("(?<=[A-Za-z0-9])-(?=[A-Za-z0-9])", "\u2060-\u2060");
	}

	/** The accepted photo of the page nearest to {@code position} (its own first), if the piece has any. */
	private static java.util.Optional<ExplainerSource.Photo> nearestPhoto(ExplainerSource manuscript, int position) {
		return manuscript.pages().stream()
			.filter(page -> manuscript.photos().stream().anyMatch(photo -> photo.pageId().equals(page.id())))
			.min(java.util.Comparator.comparingInt(page -> Math.abs(page.position() - position)))
			.flatMap(page -> manuscript.photos().stream().filter(photo -> photo.pageId().equals(page.id())).findFirst());
	}

	/**
	 * One page in the CLOSET ARCHIVE system (docs/CLOSET-ARCHIVE.md): a layout, an English label, a title, one or two
	 * body lines, gold aside lines, and a photo where the piece has one.
	 */
	private static Slide slide(UUID id, ExplainerSource manuscript, ExplainerSource.Page draft, SlideFormat format,
			int position, int count, Supplier<UUID> ids, Instant now) {
		String kind = draft.kind();
		List<String> texts = draft.sentences().stream().limit(5).map(ExplainerSlideComposer::unbroken).toList();
		Map<String, Object> content = new LinkedHashMap<>();
		content.put("title", unbroken(draft.title()));
		content.put("labelEn", draft.labelEn().isEmpty() ? KIND_EN.getOrDefault(kind, "").toUpperCase(java.util.Locale.ROOT)
				: draft.labelEn().toUpperCase(java.util.Locale.ROOT));
		content.put("theme", manuscript.genre().toLowerCase(java.util.Locale.ROOT));
		content.put("sentences", texts);
		var diagram = draft.diagram();
		content.put("diagram", Map.of("kind", diagram.kind(),
				"weavePreset", diagram.weavePreset() == null ? "" : diagram.weavePreset(),
				"columns", diagram.columns(),
				"rows", diagram.rows().stream().map(r -> Map.of("label", r.label(), "cells", r.cells())).toList(),
				"steps", diagram.steps().stream().map(st -> Map.of("label", st.label(), "detail", st.detail())).toList()));

		java.util.Optional<ExplainerSource.Photo> photo = switch (kind) {
			case "PHOTO" -> java.util.Optional.of(manuscript.photos().stream().filter(p -> draft.id().equals(p.pageId())).findFirst()
				.orElseThrow(() -> new DomainException("EXPLAINER_PHOTO_MISSING", "accepted photo missing")));
			case "COVER" -> manuscript.pages().stream()
				.flatMap(page -> manuscript.photos().stream().filter(p -> p.pageId().equals(page.id()))).findFirst();
			case "DIAGRAM", "COMPARISON" -> java.util.Optional.empty();
			default -> {
				// the page's own photo first; older pieces with one or two photos lend the nearest to statement pages
				var own = manuscript.photos().stream().filter(p -> draft.id().equals(p.pageId())).findFirst();
				yield own.isPresent() ? own : PHOTO_BACKED.contains(kind) && manuscript.photos().size() <= 2
						? nearestPhoto(manuscript, draft.position()) : java.util.Optional.<ExplainerSource.Photo>empty();
			}
		};
		photo.ifPresent(p -> content.put("photoId", p.imageId().toString()));
		// the same photo may serve several pages: a different crop each time keeps them from looking repeated
		boolean people = photo.map(ExplainerSource.Photo::people).orElse(false);
		content.put("photoPos", people || kind.equals("COVER") ? "50% 18%" : List.of("50% 35%", "30% 60%", "70% 50%").get(position % 3));

		String layout = switch (kind) {
			case "COVER" -> "cover";
			case "DIAGRAM" -> switch (diagram.kind()) {
				case "TIMELINE" -> "timeline";
				case "SWATCH" -> "swatches";
				default -> "figure";
			};
			case "COMPARISON" -> "table";
			// a list page with a photo shows it as a band across the top
			case "MYTH", "CHECKLIST", "GLOSSARY", "SUMMARY" -> photo.isEmpty() ? "list" : "list-photo";
			// a full-length person needs the tall pane; a wide crop would cut the head or the shoes
			default -> photo.isEmpty() ? "text"
					: people ? (position % 2 == 0 ? "split-left" : "split-right")
					: List.of("split-left", "top-photo", "split-right").get(position % 3);
		};
		content.put("layout", layout);
		if (kind.equals("COVER") && !manuscript.caption().isEmpty()) {
			// travels with the cover so the carousel job can pack it as caption.txt
			content.put("caption", manuscript.caption());
		}
		content.put("tone", List.of("cream", "mist", "blush", "stone").get(position % 4));
		content.put("density", roomy(draft) ? "roomy" : "dense");

		if (layout.equals("timeline")) {
			content.put("points", diagram.steps().stream().map(st -> Map.of("year", st.label(), "detail", st.detail())).toList());
		}
		if (layout.equals("swatches")) {
			content.put("swatches", diagram.rows().stream().map(row -> Map.of("name", row.label(),
					"hex", row.cells().isEmpty() ? "#cccccc" : row.cells().getFirst(),
					"note", row.cells().size() > 1 ? row.cells().get(1) : "")).toList());
		}
		if (layout.startsWith("list")) {
			content.put("items", items(kind, texts));
		}
		else if (kind.equals("COMPARISON")) {
			content.put("lines", texts.isEmpty() ? List.of() : texts.subList(0, 1));
			content.put("aside", texts.size() > 1 ? texts.subList(1, texts.size()) : List.of());
		}
		else {
			// two body lines, anything after them is the gold aside
			content.put("lines", texts.subList(0, Math.min(2, texts.size())));
			content.put("aside", texts.size() > 2 ? texts.subList(2, texts.size()) : List.of());
		}
		content.put("num", "%02d".formatted(position));
		content.put("total", "%02d".formatted(count));
		content.put("topic", manuscript.topic());
		content.put("series", manuscript.titleKo());
		content.put("titleEn", manuscript.titleEn());
		SlideType type = SlideType.valueOf("EX_" + kind);
		return new Slide(ids.get(), ExportOwner.explainer(id), format, position, type,
				type.name().toLowerCase().replace('_', '-') + ".v2", null, null, 50, 50, content, 1, now, now);
	}

	/** Rows of a list page: a number or tag, a headline, and for glossary entries a second line. */
	private static List<Map<String, String>> items(String kind, List<String> texts) {
		List<Map<String, String>> items = new ArrayList<>();
		for (int i = 0; i < texts.size(); i++) {
			String no = "%02d".formatted(i + 1);
			switch (kind) {
				case "GLOSSARY" -> {
					var term = term(texts.get(i));
					items.add(term.get("term").isEmpty() ? Map.of("no", no, "head", term.get("def"), "body", "")
							: Map.of("no", no, "head", term.get("term"), "body", term.get("def")));
				}
				case "MYTH" -> items.add(Map.of("no", i == 0 ? "MYTH" : "FACT", "head", texts.get(i), "body", "",
						"tag", i == 0 ? "myth" : "fact"));
				default -> items.add(Map.of("no", no, "head", texts.get(i), "body", ""));
			}
		}
		return items;
	}

	/** The last page of the carousel: the logo on a dark ground. */
	private static Slide closing(UUID id, ExplainerSource manuscript, int position, Supplier<UUID> ids, Instant now) {
		Map<String, Object> content = new LinkedHashMap<>();
		content.put("layout", "closing");
		content.put("theme", manuscript.genre().toLowerCase(java.util.Locale.ROOT));
		content.put("title", "");
		content.put("titleEn", manuscript.titleEn());
		content.put("num", "%02d".formatted(position));
		content.put("total", "%02d".formatted(position));
		return new Slide(ids.get(), ExportOwner.explainer(id), SlideFormat.CAROUSEL_4x5, position, SlideType.EX_CLOSING,
				"ex-closing.v2", null, null, 50, 50, content, 1, now, now);
	}
}
