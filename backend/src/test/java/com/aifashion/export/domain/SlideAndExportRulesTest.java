package com.aifashion.export.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.aifashion.platform.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SlideAndExportRulesTest {

	private static final Instant NOW = Instant.EPOCH;

	private Slide outfitSlide() {
		return new SlideComposer().compose(ExportDomainTest.deck(), UUID::randomUUID, NOW).get(1);
	}

	@Test
	void onlyExistingTextFieldsCanBeEdited() {
		var slide = outfitSlide();
		var edited = slide.editText(Map.of("titleKo", "새 제목"), NOW);
		assertThat(edited.content()).containsEntry("titleKo", "새 제목");
		assertThat(edited.contentRevision()).isEqualTo(slide.contentRevision() + 1);
		assertThatThrownBy(() -> slide.editText(Map.of("colors", "x"), NOW)).isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> slide.editText(Map.of("nope", "x"), NOW)).isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> slide.editText(Map.of("titleKo", "가".repeat(201)), NOW)).isInstanceOf(DomainException.class);
	}

	@Test
	void nestedContentCannotBeChangedFromOutside() {
		var colors = new ArrayList<Object>(List.of(Map.of("hex", "#000000")));
		var slide = new Slide(UUID.randomUUID(), UUID.randomUUID(), SlideFormat.CAROUSEL_4x5, 2, SlideType.OUTFIT, "outfit.v1",
				null, null, 50, 50, Map.of("colors", colors), 1, NOW, NOW);
		colors.clear();
		assertThat((List<?>) slide.content().get("colors")).hasSize(1);
		assertThatThrownBy(() -> ((List<Object>) slide.content().get("colors")).add("x"))
			.isInstanceOf(UnsupportedOperationException.class);
	}

	@Test
	void exportStatesFollowTheirOrder() {
		var e = MediaExport.queue(UUID.randomUUID(), UUID.randomUUID(), MediaExport.Kind.REEL, "h", NOW);
		assertThatThrownBy(() -> e.finish(List.of(), Map.of(), NOW)).isInstanceOf(DomainException.class);
		e.start(NOW);
		e.finish(List.of(), Map.of(), NOW);
		assertThat(e.status()).isEqualTo(MediaExport.Status.READY);
		assertThatThrownBy(() -> e.fail("late", Map.of(), NOW)).isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> e.start(NOW)).isInstanceOf(DomainException.class);
	}

}
