package com.aifashion.explainer.domain;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.aifashion.platform.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Exercises editorial rules without a Spring context or provider calls. */
class ExplainerTest {
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-11T00:00:00Z"), ZoneOffset.UTC);
	private static final DiagramSpec NONE = new DiagramSpec(DiagramSpec.Kind.NONE, null, List.of(), List.of(), List.of());
	private static final DiagramSpec WEAVE = new DiagramSpec(DiagramSpec.Kind.WEAVE, "plain-1-1-v1", List.of(), List.of(), List.of());
	private static final DiagramSpec COMPARE = new DiagramSpec(DiagramSpec.Kind.COMPARE, null,
			List.of("A", "B"), List.of(new DiagramSpec.Row("차이", List.of("하나", "둘"))), List.of());
	private static final SlideKind[] KINDS = { SlideKind.COVER, SlideKind.DEFINITION, SlideKind.DIAGRAM,
			SlideKind.COMPARISON, SlideKind.CARE, SlideKind.STYLING_TIP, SlideKind.ORIGIN, SlideKind.MYTH, SlideKind.SUMMARY };

	private Manuscript manuscript() {
		var slides = new ArrayList<SlideDraft>();
		for (int i = 0; i < KINDS.length; i++) {
			var kind = KINDS[i];
			var diagram = kind == SlideKind.DIAGRAM ? WEAVE : kind == SlideKind.COMPARISON ? COMPARE : NONE;
			slides.add(new SlideDraft("slide-" + (i + 1), i + 1, kind, "제목 " + i,
					List.of(new Sentence("s%02d-1".formatted(i + 1), "본문 " + i, Sentence.Kind.FACT)), diagram));
		}
		return new Manuscript("주제", "한국어", "English", slides);
	}

	private Manuscript replace(Manuscript original, int index, SlideDraft slide) {
		var slides = new ArrayList<>(original.slides());
		slides.set(index, slide);
		return new Manuscript(original.topic(), original.titleKo(), original.titleEn(), slides);
	}

	private Manuscript changeText(Manuscript original, int index, String text) {
		var slide = original.slides().get(index);
		return replace(original, index, new SlideDraft(slide.id(), slide.position(), slide.kind(), slide.title(),
				List.of(new Sentence(slide.sentences().getFirst().id(), text, Sentence.Kind.FACT)), slide.diagram()));
	}

	private Explainer reviewed(VerificationReport report) {
		var explainer = Explainer.start("주제", UUID.randomUUID(), CLOCK);
		explainer.requestWriting();
		explainer.written(manuscript());
		assertThat(explainer.verified(report)).isTrue();
		return explainer;
	}

	private VerificationReport report(Manuscript manuscript, Finding... findings) {
		var all = new ArrayList<Finding>();
		manuscript.items().keySet().forEach(id -> all.add(new Finding(id, Verdict.OK, "reviewed", null)));
		for (var finding : findings) {
			all.removeIf(existing -> existing.itemId().equals(finding.itemId()));
			all.add(finding);
		}
		return new VerificationReport(manuscript.hash(), all, List.of(), "astra", "v1");
	}

	@Test
	void validatesStructureAndHash() {
		var original = manuscript();
		assertThat(original.problems()).isEmpty();
		assertThat(new Manuscript(original.topic(), original.titleKo(), original.titleEn(), original.slides()).hash())
				.isEqualTo(original.hash());
		assertThat(changeText(original, 1, "수정").hash()).isNotEqualTo(original.hash());
		assertThat(original.items()).containsKeys("s01-t", "s04-r1c1", "s04-r1c2", "s03-d");
	}

	@Test
	void itemsAreShownWithTheirContextButHashTheirOwnText() {
		var original = manuscript();
		var cell = original.itemList().stream().filter(item -> item.id().equals("s04-r1c1")).findFirst().orElseThrow();
		assertThat(cell.shown()).isEqualTo(cell.label() + ": " + cell.text()).contains(" / ");
		assertThat(original.items().get("s04-r1c1")).isEqualTo(cell.text());
		var title = original.itemList().getFirst();
		assertThat(title.id()).isEqualTo("s01-t");
		assertThat(title.shown()).isEqualTo(title.text());
		assertThat(original.itemList()).extracting(Manuscript.Item::id).containsExactlyElementsOf(original.items().keySet());
		assertThat(original.itemList()).filteredOn(Manuscript.Item::sentence)
			.allMatch(item -> original.slides().stream().flatMap(s -> s.sentences().stream()).anyMatch(t -> t.id().equals(item.id())));
	}

		@Test
	void reportsEachStructuralRule() {
		var original = manuscript();
		assertThat(new Manuscript("a", "b", "c", original.slides().subList(0, 8)).problems())
				.anyMatch(p -> p.startsWith("SLIDE_COUNT:"));
		assertThat(replace(original, 0, slide(original, 0, SlideKind.MYTH, NONE)).problems())
				.contains("FIRST_NOT_COVER:1");
		assertThat(replace(original, 8, slide(original, 8, SlideKind.MYTH, NONE)).problems())
				.contains("LAST_NOT_SUMMARY:9");
		var few = original;
		for (int i = 2; i < 8; i++) {
			few = replace(few, i, slide(few, i, SlideKind.DEFINITION, NONE));
		}
		assertThat(few.problems()).anyMatch(p -> p.startsWith("TYPES_TOO_FEW:"))
				.anyMatch(p -> p.startsWith("SAME_KIND_3_IN_ROW:"));
		assertThat(replace(original, 2, slide(original, 2, SlideKind.DIAGRAM, NONE)).problems())
				.contains("DIAGRAM_MISSING:3");
		var longSlide = new SlideDraft("slide-2", 2, SlideKind.DEFINITION, "제목",
				List.of(new Sentence("s02-1", "가".repeat(121), Sentence.Kind.FACT)), NONE);
		assertThat(replace(original, 1, longSlide).problems()).contains("TEXT_TOO_LONG:2");
		var oneLongWord = new SlideDraft("slide-2", 2, SlideKind.DEFINITION, "헤링본트윌의구조와차이",
				original.slides().get(1).sentences(), NONE);
		assertThat(replace(original, 1, oneLongWord).problems()).contains("TITLE_WORD_TOO_LONG:2");
	}

	/** Gaps a renderer would only find after approval and translation (review of 2026-11-27). */
	@Test
	void diagramDataMustBeComplete() {
		var original = manuscript();
		var missingCell = new DiagramSpec(DiagramSpec.Kind.COMPARE, null, List.of("A", "B"),
				List.of(new DiagramSpec.Row("차이", List.of("하나"))), List.of());
		assertThat(replace(original, 3, slide(original, 3, SlideKind.COMPARISON, missingCell)).problems())
				.contains("DIAGRAM_DATA:4");
		var noPreset = new DiagramSpec(DiagramSpec.Kind.WEAVE, null, List.of(), List.of(), List.of());
		assertThat(replace(original, 2, slide(original, 2, SlideKind.DIAGRAM, noPreset)).problems())
				.contains("DIAGRAM_DATA:3");
		var badHex = new DiagramSpec(DiagramSpec.Kind.SWATCH, null, List.of(),
				List.of(new DiagramSpec.Row("SAGE", List.of("sage", "세이지"))), List.of());
		assertThat(badHex.wellFormed()).isFalse();
		var swatch = new DiagramSpec(DiagramSpec.Kind.SWATCH, null, List.of(),
				List.of(new DiagramSpec.Row("SAGE", List.of("#8A9A5B", "세이지"))), List.of());
		assertThat(swatch.wellFormed()).isTrue();
		var oneStep = new DiagramSpec(DiagramSpec.Kind.STEPS, null, List.of(), List.of(), List.of(new DiagramSpec.Step("1", "적시기")));
		assertThat(oneStep.wellFormed()).isFalse();
		assertThat(original.problems()).isEmpty();
	}

	/** A diagram finding names a page; it used to match no item, so a wrong table could not hold up approval. */
	@Test
	void aWrongDiagramHoldsUpItsPage() {
		var m = manuscript();
		var wrongTable = new Finding("slide-4", Verdict.WRONG, "표의 값이 반대", null);
		var wrongWeave = new Finding("slide-3", Verdict.WRONG, "평직이 아니다", null);
		var report = new VerificationReport(m.hash(), report(m).findings(), List.of(wrongTable, wrongWeave), "astra", "v1");
		var explainer = reviewed(report);
		assertThat(explainer.pendingItems()).contains("s04-t", "s03-d");
		assertThat(report.byItem(m).get("s04-t").reason()).startsWith("도식:");
		assertThat(report.byItem(m).get("s04-t").suggestedCorrection()).isNull();
		// an OK diagram does not hide its page title's own question
		var askedTitle = new Finding("s04-t", Verdict.CHECK, "제목 확인", null);
		var calm = new VerificationReport(m.hash(), report(m, askedTitle).findings(),
				List.of(new Finding("slide-4", Verdict.OK, "맞음", null)), "astra", "v1");
		assertThat(calm.byItem(m).get("s04-t").verdict()).isEqualTo(Verdict.CHECK);
	}

	private SlideDraft slide(Manuscript original, int index, SlideKind kind, DiagramSpec diagram) {
		var old = original.slides().get(index);
		return new SlideDraft(old.id(), old.position(), kind, old.title(), old.sentences(), diagram);
	}

	@Test
	void transitionsAndOldVerification() {
		var explainer = Explainer.start("주제", null, CLOCK);
		assertThat(explainer.status()).isEqualTo(ExplainerStatus.DRAFT);
		explainer.requestWriting();
		assertThatThrownBy(explainer::requestWriting).isInstanceOf(DomainException.class);
		explainer.fail("AI_ERROR");
		explainer.requestWriting();
		explainer.written(manuscript());
		int version = explainer.version();
		assertThat(explainer.verified(report(changeText(manuscript(), 1, "old")))).isFalse();
		assertThat(explainer.status()).isEqualTo(ExplainerStatus.VERIFYING);
		assertThat(explainer.version()).isEqualTo(version);
		assertThat(explainer.verified(report(manuscript()))).isTrue();
		explainer.requestVerification();
		explainer.fail("VERIFY_ERROR");
		assertThat(explainer.manuscript()).isNotNull();
		explainer.requestVerification();
		assertThat(explainer.verified(report(manuscript()))).isTrue();
	}

	@Test
	void keepsOnlyDecisionsForUnchangedItemsAndTracksPendingReasons() {
		var original = manuscript();
		var explainer = reviewed(report(original,
				new Finding("s02-1", Verdict.CHECK, "uncertain", null),
				new Finding("s03-1", Verdict.WRONG, "incorrect", null)));
		assertThat(explainer.pendingItems()).contains("s02-1", "s03-1", "s05-1");
		explainer.decide("s02-1", Choice.KEEP_CONFIRMED);
		explainer.decide("s03-1", Choice.KEEP_CONFIRMED);
		explainer.decide("s05-1", Choice.KEEP_CONFIRMED);
		var changed = changeText(original, 1, "다른 본문");
		explainer.edit(changed);
		assertThat(explainer.decisions()).containsKeys("s03-1", "s05-1").doesNotContainKey("s02-1");
		assertThat(explainer.pendingItems()).contains("s02-1").doesNotContain("s03-1", "s05-1");
		var second = changed.slides().get(1);
		var added = replace(changed, 1, new SlideDraft(second.id(), second.position(), second.kind(), second.title(),
				List.of(second.sentences().getFirst(), new Sentence("s02-2", "새 문장", Sentence.Kind.FACT)), second.diagram()));
		explainer.edit(added);
		assertThat(explainer.pendingItems()).contains("s02-2");
		explainer.decide("s02-2", Choice.EDIT);
		explainer.decide("s02-1", Choice.EDIT);
		assertThatThrownBy(() -> explainer.approve(false)).isInstanceOf(DomainException.class)
				.hasMessageContaining("confirm a wrong claim");
		explainer.approve(true);
		assertThat(explainer.status()).isEqualTo(ExplainerStatus.APPROVED);
		explainer.edit(added);
		assertThat(explainer.status()).isEqualTo(ExplainerStatus.REVIEW);
	}

	@Test
	void deleteRemovesOnlyASentence() {
		var original = manuscript();
		var explainer = reviewed(report(original, new Finding("s02-1", Verdict.WRONG, "wrong", null)));
		assertThatThrownBy(() -> explainer.decide("s02-t", Choice.DELETE)).isInstanceOf(DomainException.class);
		explainer.decide("s02-1", Choice.DELETE);
		assertThat(explainer.manuscript().slides().get(1).sentences()).isEmpty();
		assertThat(explainer.manuscript().hash()).isNotEqualTo(original.hash());
	}
}
