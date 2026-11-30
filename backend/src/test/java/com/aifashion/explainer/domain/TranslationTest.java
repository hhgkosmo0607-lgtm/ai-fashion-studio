package com.aifashion.explainer.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A translation may change words only: the structure, photos, labels and colors stay the source's. */
class TranslationTest {

	@Test
	void sameShapeIsAcceptedAndPutOnTheSourceStructure() throws Exception {
		Manuscript source = SampleManuscriptsTest.read("twill-herringbone-v4");
		Manuscript translated = SampleManuscriptsTest.read("twill-herringbone-zh");
		assertThat(Translation.shapeDifference(source, translated)).isNull();
		Manuscript merged = Translation.onSourceStructure(source, translated);
		assertThat(merged.titleKo()).isEqualTo("斜纹与人字纹，读懂斜线");
		assertThat(merged.titleEn()).isEqualTo(source.titleEn());
		assertThat(merged.slides().get(1).title()).isEqualTo("什么是斜纹");
		assertThat(merged.slides().get(2).diagram().weavePreset()).isEqualTo("twill-2-2-v1");
		assertThat(merged.caption()).contains("#斜纹");
		assertThat(merged.problems()).isEmpty();
	}

	@Test
	void droppedPageOrChangedIdsAreRejected() throws Exception {
		Manuscript source = SampleManuscriptsTest.read("twill-herringbone-v4");
		Manuscript translated = SampleManuscriptsTest.read("twill-herringbone-zh");
		var fewer = new ArrayList<>(translated.slides());
		fewer.removeLast();
		assertThat(Translation.shapeDifference(source, translated.withSlides(fewer))).startsWith("slide count");
		var renamed = new ArrayList<>(translated.slides());
		SlideDraft second = renamed.get(1);
		renamed.set(1, new SlideDraft(second.id(), second.position(), SlideKind.ORIGIN, second.title(), second.sentences(), second.diagram()));
		assertThat(Translation.shapeDifference(source, translated.withSlides(renamed))).contains("slide 2");
	}

	@Test
	void editionGoesStaleWhenTheKoreanTextChanges() throws Exception {
		Manuscript source = SampleManuscriptsTest.read("twill-herringbone-v4");
		Translation pending = Translation.pending(UUID.randomUUID(), source, Instant.EPOCH);
		assertThat(pending.current(source)).isTrue();
		var edited = new ArrayList<>(source.slides());
		SlideDraft cover = edited.getFirst();
		edited.set(0, new SlideDraft(cover.id(), cover.position(), cover.kind(), "다른 제목", cover.sentences(), cover.diagram()));
		assertThat(pending.current(source.withSlides(edited))).isFalse();
	}
}
