package com.aifashion.platform.storage;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Relative, slash-separated location of a stored file, e.g. {@code garments/0193.../original.jpg}.
 * Only safe characters are allowed so a key can never climb out of the storage root.
 */
public record StorageKey(String value) {

	private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,127}");

	public StorageKey {
		Objects.requireNonNull(value, "value");
		String[] segments = value.split("/", -1);
		if (segments.length > 8) {
			throw new IllegalArgumentException("storage key too deep: " + value);
		}
		for (String segment : segments) {
			if (!SEGMENT.matcher(segment).matches() || segment.contains("..")) {
				throw new IllegalArgumentException("invalid storage key: " + value);
			}
		}
	}

	public static StorageKey of(String first, String... more) {
		return new StorageKey(more.length == 0 ? first : first + "/" + String.join("/", more));
	}

	@Override
	public String toString() {
		return value;
	}

}
