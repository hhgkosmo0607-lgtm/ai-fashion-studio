package com.aifashion.styling.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class OutfitSelectionPolicyTest {

	private final OutfitSelectionPolicy policy = new OutfitSelectionPolicy();

	private final UUID coat = UUID.randomUUID();
	private final UUID knit = UUID.randomUUID();
	private final UUID shirt = UUID.randomUUID();
	private final UUID trousers = UUID.randomUUID();
	private final UUID jeans = UUID.randomUUID();
	private final UUID loafers = UUID.randomUUID();
	private final UUID wishlistBoots = UUID.randomUUID();
	private final UUID archivedScarf = UUID.randomUUID();

	private final WardrobeSnapshot wardrobe = new WardrobeSnapshot(List.of(
			entry(coat, Slot.OUTER, false, false), entry(knit, Slot.TOP, true, false), entry(shirt, Slot.TOP, true, false),
			entry(trousers, Slot.BOTTOM, true, false), entry(jeans, Slot.BOTTOM, true, false),
			entry(loafers, Slot.SHOES, true, false), entry(wishlistBoots, Slot.SHOES, false, false),
			entry(archivedScarf, Slot.SCARF, true, true)));

	private static WardrobeSnapshot.Entry entry(UUID id, Slot slot, boolean owned, boolean archived) {
		return new WardrobeSnapshot.Entry(id, slot, owned, archived, slot.name(), slot.name().toLowerCase(), null);
	}

	private OutfitDraft draft(int position, OutfitItem... items) {
		return new OutfitDraft(position, "룩 " + position, "Look", "", ModelSlot.PRIMARY, List.of(items), List.of(), "");
	}

	private OutfitItem anchor() {
		return OutfitItem.wardrobe(Slot.OUTER, coat, true);
	}

	private OutfitItem w(Slot slot, UUID id) {
		return OutfitItem.wardrobe(slot, id, false);
	}

	private static OutfitItem suggestion(Slot slot, String text) {
		return OutfitItem.suggested(slot, new SuggestedItem(text, text, "브라운", "#3B2418", "wool"));
	}

	private List<String> codes(StylingMode mode, boolean wishlist, OutfitDraft... drafts) {
		return policy.validate(List.of(drafts), wardrobe, mode, coat, wishlist).stream().map(SelectionViolation::code).toList();
	}

	@Test
	void validWardrobeOutfitPasses() {
		assertThat(codes(StylingMode.WARDROBE, false,
				draft(1, anchor(), w(Slot.TOP, knit), w(Slot.BOTTOM, trousers), w(Slot.SHOES, loafers)))).isEmpty();
	}

	@Test
	void noLayeringIsViolationOnlyInWardrobeMode() {
		var sized = new WardrobeSnapshot(List.of(
				new WardrobeSnapshot.Entry(coat, Slot.OUTER, true, false, "코트", "coat",
						new WardrobeSnapshot.Fit(java.util.Map.of("CHEST", 58.0), Thickness.THICK)),
				new WardrobeSnapshot.Entry(knit, Slot.TOP, true, false, "후드", "hoodie",
						new WardrobeSnapshot.Fit(java.util.Map.of("CHEST", 62.0), Thickness.THICK))));
		var outfit = draft(1, anchor(), w(Slot.TOP, knit), w(Slot.BOTTOM, trousers));
		assertThat(policy.validate(List.of(outfit), sized, StylingMode.WARDROBE, coat, false))
			.extracting(SelectionViolation::code).contains("LAYERING_TOO_TIGHT");
		assertThat(policy.validate(List.of(outfit), sized, StylingMode.AI_FREE, coat, false))
			.extracting(SelectionViolation::code).doesNotContain("LAYERING_TOO_TIGHT");
	}

	@Test
	void p1UnknownGarment() {
		assertThat(codes(StylingMode.WARDROBE, false,
				draft(1, anchor(), w(Slot.TOP, UUID.randomUUID()), w(Slot.BOTTOM, trousers)))).containsExactly("UNKNOWN_GARMENT");
	}

	@Test
	void p2SuggestionNotAllowedInWardrobeModeButFineInAiMode() {
		var d = draft(1, anchor(), suggestion(Slot.TOP, "아이보리 케이블 니트"), w(Slot.BOTTOM, trousers));
		assertThat(codes(StylingMode.WARDROBE, false, d)).containsExactly("SUGGESTION_NOT_ALLOWED");
		assertThat(codes(StylingMode.AI_FREE, false, d)).isEmpty();
	}

	@Test
	void p3AnchorMissingInEitherMode() {
		var d = draft(1, w(Slot.TOP, knit), w(Slot.BOTTOM, trousers));
		assertThat(codes(StylingMode.WARDROBE, false, d)).containsExactly("ANCHOR_MISSING");
		assertThat(codes(StylingMode.AI_FREE, false, d)).containsExactly("ANCHOR_MISSING");
	}

	@Test
	void p3AnchorFlagWithoutTheRightGarmentDoesNotCount() {
		var fake = OutfitItem.wardrobe(Slot.OUTER, UUID.randomUUID(), true);
		assertThat(codes(StylingMode.AI_FREE, false, draft(1, fake, w(Slot.TOP, knit), w(Slot.BOTTOM, trousers))))
			.contains("ANCHOR_MISSING");
	}

	@Test
	void p4WishlistOnlyWhenAllowedAndTheAnchorIsAlwaysAllowed() {
		var d = draft(1, anchor(), w(Slot.TOP, knit), w(Slot.BOTTOM, trousers), w(Slot.SHOES, wishlistBoots));
		assertThat(codes(StylingMode.WARDROBE, false, d)).containsExactly("NOT_OWNED");
		assertThat(codes(StylingMode.WARDROBE, true, d)).isEmpty();
	}

	@Test
	void p5ArchivedGarment() {
		assertThat(codes(StylingMode.WARDROBE, false,
				draft(1, anchor(), w(Slot.TOP, knit), w(Slot.BOTTOM, trousers), w(Slot.SCARF, archivedScarf))))
			.containsExactly("ARCHIVED_GARMENT");
	}

	@Test
	void p6SlotConflictButTwoAccessoriesAreFine() {
		assertThat(codes(StylingMode.WARDROBE, false,
				draft(1, anchor(), w(Slot.TOP, knit), w(Slot.TOP, shirt), w(Slot.BOTTOM, trousers))))
			.containsExactly("SLOT_CONFLICT");
		assertThat(codes(StylingMode.AI_FREE, false, draft(1, anchor(), suggestion(Slot.TOP, "셔츠"),
				suggestion(Slot.BOTTOM, "바지"), suggestion(Slot.ACCESSORY, "시계"), suggestion(Slot.ACCESSORY, "반지"))))
			.isEmpty();
	}

	@ParameterizedTest
	@EnumSource(value = Slot.class, names = { "TOP", "BOTTOM" })
	void p7NeedsTopAndBottom(Slot only) {
		assertThat(codes(StylingMode.AI_FREE, false, draft(1, anchor(), suggestion(only, "하나만"))))
			.containsExactly("INCOMPLETE_OUTFIT");
	}

	@Test
	void p7DressAloneIsComplete() {
		assertThat(codes(StylingMode.AI_FREE, false, draft(1, anchor(), suggestion(Slot.DRESS, "니트 원피스")))).isEmpty();
	}

	@Test
	void p8DuplicateOutfitsAcrossTheSix() {
		var a = draft(1, anchor(), w(Slot.TOP, knit), w(Slot.BOTTOM, trousers));
		var b = draft(2, w(Slot.BOTTOM, trousers), anchor(), w(Slot.TOP, knit));
		var c = draft(3, anchor(), w(Slot.TOP, shirt), w(Slot.BOTTOM, trousers));
		var violations = policy.validate(List.of(a, b, c), wardrobe, StylingMode.WARDROBE, coat, false);
		assertThat(violations).extracting(SelectionViolation::position, SelectionViolation::code)
			.containsExactly(org.assertj.core.groups.Tuple.tuple(2, "DUPLICATE_OUTFIT"));
	}

	@Test
	void randomInjectedIdsAreAlwaysCaught() {
		// property: whatever IDs a model invents, wardrobe mode never lets an unknown one through
		var random = new java.util.Random(7);
		for (int run = 0; run < 200; run++) {
			List<OutfitItem> items = new ArrayList<>(List.of(anchor(), w(Slot.BOTTOM, trousers)));
			UUID injected = new UUID(random.nextLong(), random.nextLong());
			items.add(w(Slot.TOP, injected));
			var v = policy.validate(List.of(new OutfitDraft(1, "x", "", "", null, items, List.of(), "")), wardrobe,
					StylingMode.WARDROBE, coat, true);
			assertThat(v).extracting(SelectionViolation::code).contains("UNKNOWN_GARMENT");
		}
	}

	@Test
	void capacityCountsCombinations() {
		var cap = new WardrobeCapacity();
		// 2 tops × 2 bottoms × (1 + 1 owned shoe) = 8
		assertThat(cap.check(wardrobe, coat, false)).isEqualTo(new WardrobeCapacity.Result.Enough(8));
		var tiny = new WardrobeSnapshot(List.of(entry(coat, Slot.OUTER, true, false), entry(knit, Slot.TOP, true, false)));
		assertThat(cap.check(tiny, coat, false)).isInstanceOfSatisfying(WardrobeCapacity.Result.Insufficient.class,
				i -> assertThat(i.missing()).contains("TOP", "BOTTOM"));
	}

	@Test
	void suggestedItemHasNoProductFields() {
		var fields = IntStream.range(0, SuggestedItem.class.getRecordComponents().length)
			.mapToObj(i -> SuggestedItem.class.getRecordComponents()[i].getName().toLowerCase())
			.toList();
		assertThat(fields).noneMatch(f -> f.contains("brand") || f.contains("price") || f.contains("url")
				|| f.contains("product") || f.contains("shop"));
	}

}
