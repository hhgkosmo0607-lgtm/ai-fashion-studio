package com.aifashion.styling.domain.traits;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Keyword → value lookup over free text: lower-case substring match, longest keyword first (SR-2), so "linen blend"
 * wins over "linen" and "sweatshirt" over "shirt". Equal lengths keep the table's order.
 */
public record Keywords<V>(List<Entry<V>> entries) {

	public record Entry<V>(String keyword, V value) {

		public Entry {
			keyword = keyword.toLowerCase(Locale.ROOT);
		}

	}

	public Keywords {
		List<Entry<V>> sorted = new ArrayList<>(entries);
		sorted.sort(Comparator.comparingInt((Entry<V> e) -> e.keyword().length()).reversed());
		entries = List.copyOf(sorted);
	}

	public Optional<Entry<V>> longest(String text) {
		if (text == null || text.isBlank()) {
			return Optional.empty();
		}
		String t = text.toLowerCase(Locale.ROOT);
		for (Entry<V> e : entries) {
			if (t.contains(e.keyword())) {
				return Optional.of(e);
			}
		}
		return Optional.empty();
	}

	public Optional<V> find(String text) {
		return longest(text).map(Entry::value);
	}

	/** Every entry whose keyword is in the text. */
	public List<Entry<V>> all(String text) {
		if (text == null || text.isBlank()) {
			return List.of();
		}
		String t = text.toLowerCase(Locale.ROOT);
		return entries.stream().filter(e -> t.contains(e.keyword())).toList();
	}

	/** The non-null parts joined with spaces, for matching several fields at once. */
	static String text(Iterable<String> parts) {
		StringBuilder b = new StringBuilder();
		for (String p : parts) {
			if (p != null && !p.isBlank()) {
				b.append(b.isEmpty() ? "" : " ").append(p);
			}
		}
		return b.toString();
	}

}
