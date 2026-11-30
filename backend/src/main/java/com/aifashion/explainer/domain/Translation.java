package com.aifashion.explainer.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The Simplified Chinese edition of a piece: the same manuscript with its words translated. It belongs to one version
 * of the Korean manuscript ({@code sourceHash}); once the Korean text changes it is stale and has to be made again.
 */
public record Translation(UUID explainerId, String sourceHash, Status status, Manuscript manuscript, String failure,
		Instant updatedAt) {

	public enum Status { PENDING, READY, FAILED }

	public static Translation pending(UUID explainerId, Manuscript source, Instant now) {
		return new Translation(explainerId, source.hash(), Status.PENDING, null, null, now);
	}

	public Translation ready(Manuscript translated, Instant now) {
		return new Translation(explainerId, sourceHash, Status.READY, translated, null, now);
	}

	public Translation failed(String reason, Instant now) {
		return new Translation(explainerId, sourceHash, Status.FAILED, null, reason, now);
	}

	/** True while the Korean manuscript is still the one this edition was made from. */
	public boolean current(Manuscript source) {
		return source != null && sourceHash.equals(source.hash());
	}

	/**
	 * What a translation may not change: pages, their kinds, sentence ids, diagram shapes, photos, labels, genre.
	 * Returns the first difference, or null when the shape is the same.
	 */
	public static String shapeDifference(Manuscript source, Manuscript translated) {
		if (source.slides().size() != translated.slides().size()) {
			return "slide count " + translated.slides().size() + " instead of " + source.slides().size();
		}
		for (int i = 0; i < source.slides().size(); i++) {
			SlideDraft a = source.slides().get(i);
			SlideDraft b = translated.slides().get(i);
			String at = "slide " + (i + 1) + ": ";
			if (!a.id().equals(b.id()) || a.kind() != b.kind() || a.position() != b.position()) {
				return at + "id, kind or position changed";
			}
			List<String> ids = a.sentences().stream().map(Sentence::id).toList();
			if (!ids.equals(b.sentences().stream().map(Sentence::id).toList())) {
				return at + "sentence ids changed";
			}
			DiagramSpec d = a.diagram();
			DiagramSpec t = b.diagram();
			if (d.kind() != t.kind() || d.rows().size() != t.rows().size() || d.steps().size() != t.steps().size()
					|| d.columns().size() != t.columns().size() || !java.util.Objects.equals(d.weavePreset(), t.weavePreset())) {
				return at + "diagram shape changed";
			}
		}
		return null;
	}

	/**
	 * The translated words on the source's own structure: photos, labels, genre, weave presets and swatch colors are
	 * taken from the source, so a translation can never change what is drawn or generated.
	 */
	public static Manuscript onSourceStructure(Manuscript source, Manuscript translated) {
		List<SlideDraft> slides = new java.util.ArrayList<>();
		for (int i = 0; i < source.slides().size(); i++) {
			SlideDraft a = source.slides().get(i);
			SlideDraft b = translated.slides().get(i);
			DiagramSpec d = a.diagram();
			DiagramSpec t = b.diagram();
			List<DiagramSpec.Row> rows = new java.util.ArrayList<>();
			for (int r = 0; r < d.rows().size(); r++) {
				// a swatch row keeps its English name and hex; only the note is translated
				rows.add(d.kind() == DiagramSpec.Kind.SWATCH
						? new DiagramSpec.Row(d.rows().get(r).label(), List.of(d.rows().get(r).cells().getFirst(),
								t.rows().get(r).cells().size() > 1 ? t.rows().get(r).cells().get(1) : ""))
						: t.rows().get(r));
			}
			slides.add(new SlideDraft(a.id(), a.position(), a.kind(), b.title(), b.sentences(),
					new DiagramSpec(d.kind(), d.weavePreset(), t.columns(), rows, t.steps()), a.photo(), a.labelEn()));
		}
		return new Manuscript(source.topic(), translated.titleKo(), source.titleEn(), slides, source.genre(), translated.caption());
	}
}
