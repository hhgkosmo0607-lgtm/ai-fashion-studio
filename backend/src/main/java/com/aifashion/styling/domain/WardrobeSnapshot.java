package com.aifashion.styling.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The wardrobe as styling sees it at one moment: only what the policy and the AI need (no images).
 */
public record WardrobeSnapshot(List<Entry> entries) {

	public WardrobeSnapshot {
		entries = List.copyOf(entries);
	}

	public Optional<Entry> find(UUID garmentId) {
		return Optional.ofNullable(index().get(garmentId));
	}

	private Map<UUID, Entry> index() {
		return entries.stream().collect(Collectors.toMap(Entry::id, Function.identity(), (a, b) -> a));
	}

	/**
	 * @param owned false means wishlist
	 * @param description short English summary for the AI, e.g. "ecru cable-knit crewneck sweater, wool"
	 */
	public record Entry(UUID id, Slot slot, boolean owned, boolean archived, String nameKo, String description, Fit fit) {
	}

	public record Fit(Map<String, Double> cm, Thickness thickness) {
		public Fit {
			cm = Map.copyOf(cm);
		}
	}

}
