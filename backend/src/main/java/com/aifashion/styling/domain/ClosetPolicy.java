package com.aifashion.styling.domain;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The rules every closet look must pass before it is shown (docs/PLAN-CLOSET.md §4). The AI's answer is never
 * trusted as it is.
 * <ul>
 * <li>every wardrobe id exists and is not archived; one item per slot (two accessories); a top and a bottom, or a dress</li>
 * <li>OWNED looks: owned garments only — no wishlist garment, no described item</li>
 * <li>BUY looks: one or two items not owned (wishlist garment or described item), the rest owned</li>
 * <li>PICK sets: every look shares one new item (the pick)</li>
 * <li>the anchor, when given, is in every look it can be in (a wishlist anchor only in BUY looks)</li>
 * <li>no two looks of a set alike; a morning look is not one of the combinations of the last days</li>
 * <li>owned layers that cannot be worn one over the other (size charts) are refused</li>
 * </ul>
 */
public final class ClosetPolicy {

	static final int MAX_NEW_ITEMS = 2;

	private final LayeringCheck layering = new LayeringCheck();

	/**
	 * @param recent the garment ids of outfits recommended or worn in the last days, which a TODAY look must not repeat
	 */
	public List<SelectionViolation> validate(ClosetSet.Kind kind, List<ClosetLook> looks, WardrobeSnapshot wardrobe,
			UUID anchorGarmentId, Set<Set<UUID>> recent) {
		List<SelectionViolation> violations = new ArrayList<>();
		Map<Set<String>, Integer> seen = new HashMap<>();
		for (ClosetLook look : looks) {
			violations.addAll(validateOne(kind, look, wardrobe, anchorGarmentId));
			Integer earlier = seen.putIfAbsent(look.signature(), look.position());
			if (earlier != null) {
				violations.add(new SelectionViolation(look.position(), "DUPLICATE_OUTFIT", "same items as look " + earlier));
			}
			if (kind == ClosetSet.Kind.TODAY && recent.contains(look.garmentIds())) {
				violations.add(new SelectionViolation(look.position(), "RECENT_REPEAT", "recommended or worn in the last days"));
			}
		}
		if (kind == ClosetSet.Kind.PICK) {
			Set<String> shared = null;
			for (ClosetLook look : looks) {
				Set<String> keys = new HashSet<>();
				look.newItems(wardrobe).forEach(i -> keys.add(ClosetLook.key(i)));
				if (shared == null) {
					shared = keys;
				}
				else {
					shared.retainAll(keys);
				}
			}
			if (shared != null && shared.isEmpty()) {
				looks.forEach(l -> violations.add(new SelectionViolation(l.position(), "PICK_NOT_SHARED",
						"every look of the pick must use the same new item")));
			}
		}
		return violations;
	}

	List<SelectionViolation> validateOne(ClosetSet.Kind kind, ClosetLook look, WardrobeSnapshot wardrobe, UUID anchorGarmentId) {
		int pos = look.position();
		List<SelectionViolation> v = new ArrayList<>();
		if (kind == ClosetSet.Kind.TODAY && look.group() != ClosetLook.Group.OWNED
				|| kind == ClosetSet.Kind.PICK && look.group() != ClosetLook.Group.BUY) {
			v.add(new SelectionViolation(pos, "WRONG_GROUP", kind + " sets have no " + look.group() + " looks"));
		}
		Map<Slot, Integer> perSlot = new EnumMap<>(Slot.class);
		int newItems = 0;
		for (OutfitItem item : look.items()) {
			perSlot.merge(item.slot(), 1, Integer::sum);
			if (!item.fromWardrobe()) {
				newItems++;
				if (look.group() == ClosetLook.Group.OWNED) {
					v.add(new SelectionViolation(pos, "SUGGESTION_NOT_ALLOWED", "owned looks use the user's clothes only"));
				}
				continue;
			}
			var entry = wardrobe.find(item.garmentId());
			if (entry.isEmpty()) {
				v.add(new SelectionViolation(pos, "UNKNOWN_GARMENT", "no garment " + item.garmentId()));
				continue;
			}
			if (entry.get().archived()) {
				v.add(new SelectionViolation(pos, "ARCHIVED_GARMENT", entry.get().nameKo()));
			}
			if (!entry.get().owned()) {
				newItems++;
				if (look.group() == ClosetLook.Group.OWNED) {
					v.add(new SelectionViolation(pos, "NOT_OWNED", entry.get().nameKo() + " is on the wishlist"));
				}
			}
		}
		if (look.group() == ClosetLook.Group.BUY && (newItems < 1 || newItems > MAX_NEW_ITEMS)) {
			v.add(new SelectionViolation(pos, "BUY_NEW_ITEMS", newItems + " items not owned; a buy look has 1 to " + MAX_NEW_ITEMS));
		}
		perSlot.forEach((slot, count) -> {
			if (count > slot.maxPerOutfit()) {
				v.add(new SelectionViolation(pos, "SLOT_CONFLICT", count + " items in " + slot));
			}
		});
		if (!perSlot.containsKey(Slot.DRESS) && !(perSlot.containsKey(Slot.TOP) && perSlot.containsKey(Slot.BOTTOM))) {
			v.add(new SelectionViolation(pos, "INCOMPLETE_OUTFIT", "needs a top and a bottom, or a dress"));
		}
		if (anchorGarmentId != null && anchorBelongs(look.group(), anchorGarmentId, wardrobe)
				&& look.items().stream().noneMatch(i -> anchorGarmentId.equals(i.garmentId()))) {
			v.add(new SelectionViolation(pos, "ANCHOR_MISSING", "the chosen garment must be in this look"));
		}
		for (LayeringNote note : layering.check(look.items(), wardrobe)) {
			if (note.verdict() == LayeringNote.Verdict.NO) {
				v.add(new SelectionViolation(pos, "LAYERING_TOO_TIGHT", String.join("; ", note.reasons())));
			}
		}
		return v;
	}

	/** A wishlist anchor cannot be in an owned-only look; there it is simply left out. */
	static boolean anchorBelongs(ClosetLook.Group group, UUID anchorGarmentId, WardrobeSnapshot wardrobe) {
		boolean owned = wardrobe.find(anchorGarmentId).map(WardrobeSnapshot.Entry::owned).orElse(true);
		return group == ClosetLook.Group.BUY || owned;
	}

}
