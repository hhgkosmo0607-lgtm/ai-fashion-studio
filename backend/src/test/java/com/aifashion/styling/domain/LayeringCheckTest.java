package com.aifashion.styling.domain;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LayeringCheckTest {
	private final LayeringCheck check = new LayeringCheck();
	private final UUID inner = UUID.randomUUID();
	private final UUID outer = UUID.randomUUID();

	private List<LayeringNote> result(Map<String, Double> inside, Thickness thickness, Map<String, Double> outside) {
		return result(inside, thickness, outside, Slot.TOP, Slot.OUTER);
	}

	private List<LayeringNote> result(Map<String, Double> inside, Thickness thickness, Map<String, Double> outside,
			Slot innerSlot, Slot outerSlot) {
		var wardrobe = new WardrobeSnapshot(List.of(
				new WardrobeSnapshot.Entry(inner, innerSlot, true, false, "후드", "hoodie",
						inside == null ? null : new WardrobeSnapshot.Fit(inside, thickness)),
				new WardrobeSnapshot.Entry(outer, outerSlot, true, false, "코트", "coat",
						outside == null ? null : new WardrobeSnapshot.Fit(outside, Thickness.THICK))));
		return check.check(List.of(OutfitItem.wardrobe(outerSlot, outer, false),
				OutfitItem.wardrobe(innerSlot, inner, false)), wardrobe);
	}

	private void chest(double innerChest, double outerChest, Thickness thickness, LayeringNote.Verdict verdict) {
		assertThat(result(Map.of("CHEST", innerChest), thickness, Map.of("CHEST", outerChest)))
			.singleElement().extracting(LayeringNote::verdict).isEqualTo(verdict);
	}

	@Test void coatAndHoodieNo() { chest(62, 58, Thickness.THICK, LayeringNote.Verdict.NO); }
	@Test void coatAndShirtOk() { chest(55, 58, Thickness.THIN, LayeringNote.Verdict.OK); }
	@Test void jacketAndKnitTight() { chest(55, 58, Thickness.MEDIUM, LayeringNote.Verdict.TIGHT); }
	@Test void thinLowerBoundaryIsTight() { chest(55, 56, Thickness.THIN, LayeringNote.Verdict.TIGHT); }
	@Test void thinBelowLowerBoundaryIsNo() { chest(55, 55.5, Thickness.THIN, LayeringNote.Verdict.NO); }
	@Test void mediumOkAtFive() { chest(55, 60, Thickness.MEDIUM, LayeringNote.Verdict.OK); }
	@Test void mediumTightAtTwo() { chest(55, 57, Thickness.MEDIUM, LayeringNote.Verdict.TIGHT); }
	@Test void thickOkAtSeven() { chest(55, 62, Thickness.THICK, LayeringNote.Verdict.OK); }
	@Test void thickTightAtFour() { chest(55, 59, Thickness.THICK, LayeringNote.Verdict.TIGHT); }
	@Test void thickBelowFourIsNo() { chest(55, 58.9, Thickness.THICK, LayeringNote.Verdict.NO); }
	@Test void missingChestUsesShoulder() {
		assertThat(result(Map.of("SHOULDER", 52.0), Thickness.MEDIUM, Map.of("SHOULDER", 48.0)))
			.singleElement().extracting(LayeringNote::verdict).isEqualTo(LayeringNote.Verdict.TIGHT);
	}
	@Test void shoulderAtThreeIsOk() {
		assertThat(result(Map.of("SHOULDER", 51.0), Thickness.MEDIUM, Map.of("SHOULDER", 48.0)))
			.singleElement().extracting(LayeringNote::verdict).isEqualTo(LayeringNote.Verdict.OK);
	}
	@Test void missingChestAndShoulderSkipsPair() {
		assertThat(result(Map.of("LENGTH", 70.0), Thickness.THIN, Map.of("LENGTH", 80.0))).isEmpty();
	}
	@Test void missingFitSkipsPair() {
		assertThat(result(null, Thickness.THIN, Map.of("CHEST", 58.0))).isEmpty();
	}
	@Test void sleeveAndLengthAreNotesOnly() {
		assertThat(result(Map.of("CHEST", 55.0, "SLEEVE", 66.0, "LENGTH", 85.0), Thickness.THIN,
				Map.of("CHEST", 58.0, "SLEEVE", 63.0, "LENGTH", 80.0)))
				.singleElement().satisfies(n -> {
					assertThat(n.verdict()).isEqualTo(LayeringNote.Verdict.OK);
					assertThat(n.notes()).containsExactly("소매가 밖으로 나와요", "안 옷이 아래로 보여요");
				});
	}
	@Test void suggestedItemSkipsPair() {
		var wardrobe = new WardrobeSnapshot(List.of(new WardrobeSnapshot.Entry(outer, Slot.OUTER, true, false,
				"코트", "coat", new WardrobeSnapshot.Fit(Map.of("CHEST", 58.0), Thickness.THICK))));
		assertThat(check.check(List.of(OutfitItem.suggested(Slot.TOP,
				new SuggestedItem("셔츠", "shirt", "흰색", "#ffffff", "cotton")),
				OutfitItem.wardrobe(Slot.OUTER, outer, false)), wardrobe)).isEmpty();
	}
	@Test void thicknessKeywords() {
		assertThat(Thickness.of(Slot.TOP, "T-SHIRT")).isEqualTo(Thickness.THIN);
		assertThat(Thickness.of(Slot.TOP, "후드")).isEqualTo(Thickness.THICK);
		assertThat(Thickness.of(Slot.TOP, "knit")).isEqualTo(Thickness.MEDIUM);
		assertThat(Thickness.of(Slot.TOP, "sweatshirt")).isEqualTo(Thickness.MEDIUM);
		assertThat(Thickness.of(Slot.OUTER)).isEqualTo(Thickness.THICK);
		// "down" alone must not turn a button-down shirt into a down jacket
		assertThat(Thickness.of(Slot.TOP, "oxford button-down shirt", "cotton")).isEqualTo(Thickness.THIN);
		assertThat(Thickness.of(Slot.MID_LAYER, "down jacket", "nylon")).isEqualTo(Thickness.THICK);
	}
}
