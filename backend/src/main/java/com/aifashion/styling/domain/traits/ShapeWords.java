package com.aifashion.styling.domain.traits;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** style/shape-words.csv: words that stand for a shape value, by field (FIT, LENGTH, LEG, SKIRT, TUCKABLE …). */
public final class ShapeWords {

	public record Row(String field, String keyword, String value) {
	}

	private final Map<String, Keywords<String>> byField = new LinkedHashMap<>();

	public ShapeWords(List<Row> rows) {
		Map<String, List<Keywords.Entry<String>>> grouped = new LinkedHashMap<>();
		for (Row r : rows) {
			grouped.computeIfAbsent(r.field(), f -> new ArrayList<>()).add(new Keywords.Entry<>(r.keyword(), r.value()));
		}
		grouped.forEach((field, entries) -> byField.put(field, new Keywords<>(entries)));
	}

	public Optional<String> find(String field, String text) {
		Keywords<String> words = byField.get(field);
		return words == null ? Optional.empty() : words.find(text);
	}

	public boolean says(String field, String text) {
		return find(field, text).map(Boolean::parseBoolean).orElse(false);
	}

}
