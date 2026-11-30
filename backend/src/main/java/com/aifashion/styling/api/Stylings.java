package com.aifashion.styling.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface Stylings {

	/** Outfits of the lookbook's active styling that the user approved, by position. */
	List<OutfitView> approvedOutfits(UUID lookbookId);

	/** Starts AI-free styling (new revision) with the user's note. */
	StylingView startAiFree(UUID lookbookId, String userNotes);

	Optional<StylingView> current(UUID lookbookId);

	/** Approves every proposed outfit of the active styling. */
	StylingView approveAll(UUID lookbookId);

	/** Any outfit of the lookbook's active styling, approved or not. */
	java.util.Optional<OutfitView> outfit(UUID lookbookId, UUID outfitId);

}
