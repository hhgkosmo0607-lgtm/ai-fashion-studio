package com.aifashion.styling.domain;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Checks proposed outfits against the rules that make the wardrobe mode trustworthy (DOMAIN-MODEL §3, P1–P8).
 * The AI's output is never trusted as is: everything it returns passes through here.
 */
public final class OutfitSelectionPolicy {
	private final LayeringCheck layering = new LayeringCheck();

	public List<SelectionViolation> validate(List<OutfitDraft> drafts, WardrobeSnapshot wardrobe, StylingMode mode,
			UUID anchorGarmentId, boolean includeWishlist) {
		List<SelectionViolation> violations = new ArrayList<>();
		Map<Set<String>, Integer> seen = new HashMap<>();
		for (OutfitDraft draft : drafts) {
			violations.addAll(validateOne(draft, wardrobe, mode, anchorGarmentId, includeWishlist));
			Set<String> signature = draft.items().stream().map(OutfitSelectionPolicy::signature).collect(Collectors.toSet());
			Integer earlier = seen.putIfAbsent(signature, draft.position());
			if (earlier != null) {
				violations.add(new SelectionViolation(draft.position(), "DUPLICATE_OUTFIT", "same items as outfit " + earlier));
			}
		}
		return violations;
	}

	List<SelectionViolation> validateOne(OutfitDraft draft, WardrobeSnapshot wardrobe, StylingMode mode,
			UUID anchorGarmentId, boolean includeWishlist) {
		int pos = draft.position();
		List<SelectionViolation> v = new ArrayList<>();
		if (draft.items().stream().noneMatch(i -> i.anchor() && anchorGarmentId.equals(i.garmentId()))) {
			v.add(new SelectionViolation(pos, "ANCHOR_MISSING", "the anchor garment must be in every outfit"));
		}
		Map<Slot, Integer> perSlot = new EnumMap<>(Slot.class);
		for (OutfitItem item : draft.items()) {
			perSlot.merge(item.slot(), 1, Integer::sum);
			if (mode == StylingMode.WARDROBE) {
				v.addAll(checkWardrobeItem(pos, item, wardrobe, anchorGarmentId, includeWishlist));
			}
		}
		perSlot.forEach((slot, count) -> {
			if (count > slot.maxPerOutfit()) {
				v.add(new SelectionViolation(pos, "SLOT_CONFLICT", count + " items in " + slot));
			}
		});
		boolean dress = perSlot.containsKey(Slot.DRESS);
		if (!dress && !(perSlot.containsKey(Slot.TOP) && perSlot.containsKey(Slot.BOTTOM))) {
			v.add(new SelectionViolation(pos, "INCOMPLETE_OUTFIT", "needs a top and a bottom, or a dress"));
		}
		if (mode == StylingMode.WARDROBE) {
			for (LayeringNote note : layering.check(draft.items(), wardrobe)) {
				if (note.verdict() == LayeringNote.Verdict.NO) {
					v.add(new SelectionViolation(pos, "LAYERING_TOO_TIGHT", String.join("; ", note.reasons())));
				}
			}
		}
		return v;
	}

	private static List<SelectionViolation> checkWardrobeItem(int pos, OutfitItem item, WardrobeSnapshot wardrobe,
			UUID anchorGarmentId, boolean includeWishlist) {
		if (!item.fromWardrobe()) {
			return List.of(new SelectionViolation(pos, "SUGGESTION_NOT_ALLOWED", "wardrobe mode uses owned garments only"));
		}
		Optional<WardrobeSnapshot.Entry> entry = wardrobe.find(item.garmentId());
		if (entry.isEmpty()) {
			return List.of(new SelectionViolation(pos, "UNKNOWN_GARMENT", "no garment " + item.garmentId()));
		}
		List<SelectionViolation> v = new ArrayList<>();
		WardrobeSnapshot.Entry e = entry.get();
		if (e.archived()) {
			v.add(new SelectionViolation(pos, "ARCHIVED_GARMENT", e.nameKo()));
		}
		boolean isAnchor = item.garmentId().equals(anchorGarmentId);
		if (!isAnchor && !e.owned() && !includeWishlist) {
			v.add(new SelectionViolation(pos, "NOT_OWNED", e.nameKo() + " is on the wishlist"));
		}
		return v;
	}

	private static String signature(OutfitItem item) {
		return item.slot() + ":" + (item.fromWardrobe() ? item.garmentId().toString()
				: item.suggestion().descriptionKo().strip().toLowerCase());
	}

}
