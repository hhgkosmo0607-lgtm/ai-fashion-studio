package com.aifashion.styling.domain;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** docs/PLAN-CLOSET.md §4: what a closet look must be before it is shown. */
class ClosetPolicyTest {

	final ClosetPolicy policy = new ClosetPolicy();
	final UUID shirt = UUID.randomUUID();
	final UUID knit = UUID.randomUUID();
	final UUID chinos = UUID.randomUUID();
	final UUID jeans = UUID.randomUUID();
	final UUID loafers = UUID.randomUUID();
	final UUID wishCoat = UUID.randomUUID();
	final WardrobeSnapshot wardrobe = new WardrobeSnapshot(List.of(entry(shirt, Slot.TOP, true), entry(knit, Slot.TOP, true),
			entry(chinos, Slot.BOTTOM, true), entry(jeans, Slot.BOTTOM, true), entry(loafers, Slot.SHOES, true),
			entry(wishCoat, Slot.OUTER, false)));

	static WardrobeSnapshot.Entry entry(UUID id, Slot slot, boolean owned) {
		return new WardrobeSnapshot.Entry(id, slot, owned, false, slot.name(), slot.name().toLowerCase(), null);
	}

	static OutfitItem w(Slot slot, UUID id) {
		return OutfitItem.wardrobe(slot, id, false);
	}

	static OutfitItem described(Slot slot, String name) {
		return OutfitItem.suggested(slot, new SuggestedItem(name, name, "", null, ""));
	}

	static ClosetLook look(ClosetLook.Group group, int position, OutfitItem... items) {
		return new ClosetLook(group, position, "룩", "이유", "", List.of(), List.of(items), null);
	}

	List<String> codes(ClosetSet.Kind kind, ClosetLook... looks) {
		return policy.validate(kind, List.of(looks), wardrobe, null, Set.of()).stream().map(SelectionViolation::code).toList();
	}

	@Test
	void ownedLooksUseOnlyClothesTheUserHas() {
		assertThat(codes(ClosetSet.Kind.TODAY, look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos)))).isEmpty();
		assertThat(codes(ClosetSet.Kind.TODAY, look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos),
				w(Slot.OUTER, wishCoat)))).containsExactly("NOT_OWNED");
		assertThat(codes(ClosetSet.Kind.TODAY, look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos),
				described(Slot.OUTER, "카멜 코트")))).containsExactly("SUGGESTION_NOT_ALLOWED");
		assertThat(codes(ClosetSet.Kind.TODAY, look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, UUID.randomUUID()))))
			.containsExactly("UNKNOWN_GARMENT");
	}

	@Test
	void buyLooksAddOneOrTwoItemsTheUserDoesNotOwn() {
		assertThat(codes(ClosetSet.Kind.ON_REQUEST, look(ClosetLook.Group.BUY, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos))))
			.containsExactly("BUY_NEW_ITEMS");
		assertThat(codes(ClosetSet.Kind.ON_REQUEST, look(ClosetLook.Group.BUY, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos),
				w(Slot.OUTER, wishCoat)))).isEmpty();
		assertThat(codes(ClosetSet.Kind.ON_REQUEST, look(ClosetLook.Group.BUY, 1, described(Slot.TOP, "니트"), described(Slot.BOTTOM, "팬츠"),
				described(Slot.SHOES, "로퍼")))).containsExactly("BUY_NEW_ITEMS");
	}

	@Test
	void outfitsAreCompleteAndDifferent() {
		assertThat(codes(ClosetSet.Kind.TODAY, look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.SHOES, loafers))))
			.containsExactly("INCOMPLETE_OUTFIT");
		assertThat(codes(ClosetSet.Kind.TODAY, look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.TOP, knit), w(Slot.BOTTOM, chinos))))
			.containsExactly("SLOT_CONFLICT");
		assertThat(codes(ClosetSet.Kind.TODAY, look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos)),
				look(ClosetLook.Group.OWNED, 2, w(Slot.BOTTOM, chinos), w(Slot.TOP, shirt)))).containsExactly("DUPLICATE_OUTFIT");
	}

	@Test
	void dailySetsHaveTheirOwnGroup() {
		assertThat(codes(ClosetSet.Kind.TODAY, look(ClosetLook.Group.BUY, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos),
				w(Slot.OUTER, wishCoat)))).containsExactly("WRONG_GROUP");
		assertThat(codes(ClosetSet.Kind.PICK, look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos))))
			.contains("WRONG_GROUP");
	}

	/** The midday pick is one item: every look of it shows that same item with different owned clothes. */
	@Test
	void theLooksOfAPickShareTheItem() {
		assertThat(codes(ClosetSet.Kind.PICK,
				look(ClosetLook.Group.BUY, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos), w(Slot.OUTER, wishCoat)),
				look(ClosetLook.Group.BUY, 2, w(Slot.TOP, knit), w(Slot.BOTTOM, jeans), w(Slot.OUTER, wishCoat)))).isEmpty();
		assertThat(codes(ClosetSet.Kind.PICK,
				look(ClosetLook.Group.BUY, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos), w(Slot.OUTER, wishCoat)),
				look(ClosetLook.Group.BUY, 2, w(Slot.TOP, knit), w(Slot.BOTTOM, jeans), described(Slot.OUTER, "네이비 코트"))))
			.containsExactly("PICK_NOT_SHARED", "PICK_NOT_SHARED");
	}

	@Test
	void theMorningDoesNotRepeatTheLastDays() {
		var again = look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos));
		assertThat(policy.validate(ClosetSet.Kind.TODAY, List.of(again), wardrobe, null, Set.of(Set.of(shirt, chinos))))
			.extracting(SelectionViolation::code).containsExactly("RECENT_REPEAT");
		// a set on request may show a combination worn before
		assertThat(policy.validate(ClosetSet.Kind.ON_REQUEST, List.of(again), wardrobe, null, Set.of(Set.of(shirt, chinos)))).isEmpty();
	}

	/** A wishlist garment as the anchor: the "buy this" looks are built around it, the owned looks go without it. */
	@Test
	void aWishlistAnchorIsOnlyRequiredInBuyLooks() {
		var owned = look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos));
		var buyWithout = look(ClosetLook.Group.BUY, 2, w(Slot.TOP, knit), w(Slot.BOTTOM, jeans), described(Slot.SHOES, "부츠"));
		assertThat(policy.validate(ClosetSet.Kind.ON_REQUEST, List.of(owned, buyWithout), wardrobe, wishCoat, Set.of()))
			.extracting(v -> v.position() + v.code()).containsExactly("2ANCHOR_MISSING");
		var ownedAnchor = policy.validate(ClosetSet.Kind.ON_REQUEST, List.of(look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, knit),
				w(Slot.BOTTOM, jeans))), wardrobe, shirt, Set.of());
		assertThat(ownedAnchor).extracting(SelectionViolation::code).containsExactly("ANCHOR_MISSING");
	}

	@Test
	void picksPutTheItemThatMakesTheMostLooksFirst() {
		var looks = List.of(look(ClosetLook.Group.OWNED, 1, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos)),
				look(ClosetLook.Group.BUY, 2, w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos), described(Slot.SHOES, "브라운 로퍼")),
				look(ClosetLook.Group.BUY, 3, w(Slot.TOP, knit), w(Slot.BOTTOM, jeans), w(Slot.OUTER, wishCoat), described(Slot.SHOES, "브라운 로퍼")),
				look(ClosetLook.Group.BUY, 4, w(Slot.TOP, knit), w(Slot.BOTTOM, chinos), w(Slot.OUTER, wishCoat)));
		var picks = BuyPicks.of(looks, wardrobe);
		assertThat(picks).hasSize(2);
		// both appear twice; the wishlist coat (wanted already) comes before the described loafers
		assertThat(picks.get(0).item().garmentId()).isEqualTo(wishCoat);
		assertThat(picks.get(0).positions()).containsExactly(3, 4);
		assertThat(picks.get(1).item().suggestion().descriptionKo()).isEqualTo("브라운 로퍼");
	}

}
