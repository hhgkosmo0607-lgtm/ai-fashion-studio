package com.aifashion.export.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class ExportDomainTest {

	@Test
	void timelineHasOneSceneForEveryCarouselPage() {
		var t = ReelTimeline.of(16);
		assertThat(t.sceneFrames()).hasSize(16).startsWith(84, 66);
		assertThat(t.totalFrames()).isEqualTo(84 + 15 * 66 - 15 * 9);
		assertThat(t.fadeOffsetFrames(1)).isEqualTo(84 - 9);
		assertThat(t.fadeOffsetFrames(15) + t.sceneFrames().get(15)).isEqualTo(t.totalFrames());
		assertThat(t.width()).isEqualTo(1080);
		assertThat(t.height()).isEqualTo(1350);
	}

	@Test
	void timelineRejectsScenesShorterThanTheirCrossfades() {
		assertThatIllegalArgumentException().isThrownBy(() -> new ReelTimeline(List.of(84), 9, 30, 1080, 1350));
		assertThatIllegalArgumentException().isThrownBy(() -> new ReelTimeline(List.of(84, 18, 66), 9, 30, 1080, 1350));
	}

	@Test
	void composerMakesSixteenCarouselSlidesAndNoSeparateReelPages() {
		var deck = deck();
		var slides = new SlideComposer().compose(deck, UUID::randomUUID, Instant.EPOCH);
		assertThat(slides).hasSize(16).allMatch(s -> s.format() == SlideFormat.CAROUSEL_4x5);
		assertThat(slides).extracting(Slide::position)
			.containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(1, 16).boxed().toList());
		assertThat(slides).extracting(Slide::type).containsExactly(SlideType.COVER, SlideType.OUTFIT, SlideType.OUTFIT_DETAIL,
				SlideType.OUTFIT, SlideType.OUTFIT_DETAIL, SlideType.OUTFIT, SlideType.OUTFIT_DETAIL,
				SlideType.OUTFIT, SlideType.OUTFIT_DETAIL, SlideType.OUTFIT, SlideType.OUTFIT_DETAIL,
				SlideType.OUTFIT, SlideType.OUTFIT_DETAIL, SlideType.COLOR_GUIDE, SlideType.LAYERING_GUIDE, SlideType.CLOSING);
		var colorGuide = slides.stream().filter(s -> s.type() == SlideType.COLOR_GUIDE).findFirst().orElseThrow();
		@SuppressWarnings("unchecked")
		var colors = (List<java.util.Map<String, Object>>) colorGuide.content().get("colors");
		// one accent per look, never the anchor's own color
		assertThat(colors).hasSize(6).noneMatch(c -> "#3B2418".equals(c.get("hex")));
	}

	@Test
	void detailAndClosingReuseTheLookData() {
		var deck = deck();
		var slides = new SlideComposer().compose(deck, UUID::randomUUID, Instant.EPOCH);
		var detail = slides.get(2);
		assertThat(detail.cropX()).isEqualTo(50);
		assertThat(detail.cropY()).isEqualTo(32);
		assertThat(detail.content()).containsEntry("zoom", 1.8).containsEntry("rationale", "첫 문장. 둘째 문장.");
		assertThat((List<?>) detail.content().get("items")).hasSize(2);
		assertThat((List<?>) detail.content().get("items")).first().isEqualTo(java.util.Map.of(
				"slot", "TOP", "slotKo", "상의", "name", "버건디 니트"));
		var closing = slides.get(15);
		assertThat(closing.content()).containsEntry("heading", "6 Looks · Suede Coat").containsEntry("headingKo", "스웨이드 코트 6가지 코디");
		assertThat((List<?>) closing.content().get("looks")).hasSize(6);
		assertThat(closing.content().get("looks")).isEqualTo(deck.looks().stream().map(look -> java.util.Map.of(
				"number", String.format("%02d", look.position()), "titleKo", look.titleKo(),
				"assetId", look.assetId().toString())).toList());
	}

	@Test
	void detailRationaleStopsAtSentenceBoundaryAndOldContentKeepsItsShape() {
		var deck = deck();
		var longLook = new SlideComposer.Look(deck.looks().getFirst().outfitId(), 1, "첫 룩", "First", "컨셉",
				deck.looks().getFirst().palette(), deck.looks().getFirst().items(), deck.looks().getFirst().assetId(),
				"첫 문장. " + "긴 설명 ".repeat(25) + "끝. 다음 문장.");
		var looks = new java.util.ArrayList<>(deck.looks());
		looks.set(0, longLook);
		var changed = new SlideComposer.Deck(deck.lookbookId(), deck.anchorTitleEn(), deck.anchorNameKo(),
				deck.anchorColor(), deck.coverAssetId(), looks, deck.aiDisclosure());
		var slides = new SlideComposer().compose(changed, UUID::randomUUID, Instant.EPOCH);
		assertThat(slides.get(2).content().get("rationale")).isEqualTo("첫 문장.");
		assertThat(slides.get(0).content()).containsOnlyKeys("titleEn", "subtitleEn", "titleKo", "kicker", "aiDisclosure", "anchorHex", "series", "theme");
		assertThat(slides.get(1).content()).containsOnlyKeys("number", "titleKo", "titleEn", "concept", "colors", "items", "anchorNameKo", "variant", "density", "aiDisclosure", "anchorHex", "series", "theme");
		// layouts alternate per look: text left, text right, gallery print
		assertThat(SlideComposer.variant(1)).isEqualTo("split-left");
		assertThat(SlideComposer.variant(2)).isEqualTo("split-right");
		assertThat(SlideComposer.variant(3)).isEqualTo("gallery");
		assertThat(SlideComposer.variant(4)).isEqualTo("split-left");
		assertThat(slides.get(13).content()).containsOnlyKeys("heading", "headingEn", "colors", "recipeHeading", "recipes", "aiDisclosure", "anchorHex", "series", "theme");
		assertThat(slides.get(14).content()).containsOnlyKeys("heading", "headingEn", "rows", "aiDisclosure", "anchorHex", "series", "theme");
	}

	@Test
	void renderHashChangesOnlyWithVisibleChanges() {
		var slide = new SlideComposer().compose(deck(), UUID::randomUUID, Instant.EPOCH).get(1);
		String before = slide.renderHash("v1");
		assertThat(slide.withCrop(50, 50, Instant.EPOCH).renderHash("v1")).isEqualTo(before);
		assertThat(slide.withCrop(40, 50, Instant.EPOCH).renderHash("v1")).isNotEqualTo(before);
		var edited = new java.util.HashMap<>(slide.content());
		edited.put("titleKo", "새 제목");
		assertThat(slide.withContent(edited, Instant.EPOCH).renderHash("v1")).isNotEqualTo(before);
	}

	@Test
	void layeringUsesShortItemNames() {
		assertThat(SlideComposer.short_("버건디 파인 게이지 캐시미어 터틀넥으로, 목을 부드럽게 감싸는")).isEqualTo("버건디 파인 게이지 캐시미어 터틀넥");
	}

	@Test
	void exportGate() {
		var gate = new ExportGate();
		assertThat(gate.checkSlideJpeg("01.jpg", 1080, 1350, 900_000)).isEmpty();
		assertThat(gate.checkSlideJpeg("01.jpg", 1080, 1349, 900_000)).hasSize(1);
		var timeline = ReelTimeline.of(9);
		int frames = timeline.totalFrames();
		assertThat(gate.checkReel(new VideoProbe(1080, 1350, "h264", "High", "yuv420p", "30/1", frames, frames / 30.0, true), timeline)).isEmpty();
		assertThat(gate.checkReel(new VideoProbe(1080, 1920, "h264", "High", "yuv420p", "30/1", frames - 1, frames / 30.0, false), timeline)).hasSize(3);
	}

	static SlideComposer.Deck deck() {
		var anchor = new SlideComposer.Color("초콜릿 브라운", "chocolate brown", "#3B2418");
		// the real six palettes of the first ZARA suede coat lookbook (3-4 colors each)
		String[][][] palettes = {
				{ { "버건디", "Burgundy", "#702D3C" }, { "미디엄 그레이", "Medium Grey", "#85847F" } },
				{ { "포레스트 그린", "Forest Green", "#294B3C" }, { "에크루", "Ecru", "#E8DFC9" } },
				{ { "네이비", "Navy", "#233249" }, { "페일 블루", "Pale Blue", "#C7D7E3" } },
				{ { "머스터드", "Mustard", "#B18A35" }, { "차콜", "Charcoal", "#484847" }, { "크림", "Cream", "#EEE6D6" } },
				{ { "카멜", "Camel", "#BB9265" }, { "오트밀", "Oatmeal", "#D8CEBA" } },
				{ { "아이보리", "Ivory", "#F0EBDD" }, { "토프", "Taupe", "#A39381" } } };
		String[] titles = { "버건디의 깊이", "포레스트 컨트리", "네이비 시티", "머스터드 위켄드", "카멜 클럽", "아이보리 매너" };
		var looks = IntStream.rangeClosed(1, 6).mapToObj(p -> {
			List<SlideComposer.Color> palette = new java.util.ArrayList<>(List.of(anchor));
			for (String[] c : palettes[p - 1]) {
				palette.add(new SlideComposer.Color(c[0], c[1], c[2]));
			}
			return new SlideComposer.Look(UUID.randomUUID(), p, titles[p - 1], "Look " + p, "컨셉 " + p, palette,
					List.of(new SlideComposer.Item("TOP", palettes[p - 1][0][0] + " 니트, 부드러운"), new SlideComposer.Item("BOTTOM", "차콜 팬츠")),
					UUID.randomUUID(), "첫 문장. 둘째 문장. 셋째 문장.");
		}).toList();
		return new SlideComposer.Deck(UUID.randomUUID(), "Suede Coat", "스웨이드 코트", anchor, UUID.randomUUID(), looks, true);
	}

}
