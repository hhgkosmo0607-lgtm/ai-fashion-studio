package com.aifashion.styling.domain.engine;

import java.util.Objects;
import java.util.UUID;

import com.aifashion.styling.domain.traits.GarmentTraits;

/**
 * One garment the engine may use.
 *
 * @param nameKo the garment's name and kind words (e.g. "네이비 울 블레이저"); the few rules that need the kind of
 *     garment (blazer, hoodie, boots, scarf …) read it, since GarmentTraits keeps numbers, not words
 */
public record Candidate(UUID id, GarmentTraits traits, String nameKo, History history) {

	public Candidate {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(traits, "traits");
		nameKo = nameKo == null ? "" : nameKo;
		history = history == null ? History.NONE : history;
	}

}
