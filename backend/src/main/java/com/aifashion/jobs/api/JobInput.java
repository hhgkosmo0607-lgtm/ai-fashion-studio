package com.aifashion.jobs.api;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A job's input: a small set of named strings and string lists. The jobs module stores it; callers never see JSON.
 */
public record JobInput(Map<String, Object> values) {

	public static final JobInput EMPTY = new JobInput(Map.of());

	public JobInput {
		Map<String, Object> copy = new LinkedHashMap<>();
		values.forEach((k, v) -> {
			if (v instanceof List<?> list) {
				copy.put(k, list.stream().map(String::valueOf).toList());
			}
			else if (v != null) {
				copy.put(k, String.valueOf(v));
			}
		});
		values = java.util.Collections.unmodifiableMap(copy);
	}

	public static JobInput of(String key, Object value) {
		return new JobInput(Map.of(key, value));
	}

	public JobInput with(String key, Object value) {
		Map<String, Object> next = new LinkedHashMap<>(values);
		next.put(key, value);
		return new JobInput(next);
	}

	public String text(String key) {
		Object v = values.get(key);
		return v instanceof String s ? s : null;
	}

	public UUID uuid(String key) {
		String v = text(key);
		return v == null ? null : UUID.fromString(v);
	}

	@SuppressWarnings("unchecked")
	public List<String> list(String key) {
		Object v = values.get(key);
		return v instanceof List<?> l ? (List<String>) l : List.of();
	}

}
