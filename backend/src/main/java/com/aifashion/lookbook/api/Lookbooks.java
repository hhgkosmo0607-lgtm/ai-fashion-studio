package com.aifashion.lookbook.api;

import java.util.Optional;
import java.util.UUID;

public interface Lookbooks {

	/** Starts a lookbook around an uploaded garment; null preset/gender mean the defaults. */
	LookbookView create(String title, UUID anchorGarmentId, StylePreset preset, GenderMode genderMode);

	Optional<LookbookView> find(UUID lookbookId);

	/** Moves the lookbook along L1; illegal moves throw. Moving to the current status is a no-op. */
	LookbookView advanceTo(UUID lookbookId, LookbookStatus target);

}
