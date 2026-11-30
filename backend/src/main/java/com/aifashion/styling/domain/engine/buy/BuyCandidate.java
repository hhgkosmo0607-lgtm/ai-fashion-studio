package com.aifashion.styling.domain.engine.buy;

import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import com.aifashion.styling.domain.engine.Candidate;

/**
 * Something the user might buy: a wishlist garment or a template row.
 *
 * @param kind the sub-type's last word, singular ("straight jeans" → "jean"): what "a similar garment" compares
 * @param wishlist a garment the user already wants; such candidates are looked at first
 * @param formulaCount the template's count in the formulas, 0 for a wishlist garment
 */
public record BuyCandidate(Candidate garment, String kind, boolean wishlist, int formulaCount) {

	public BuyCandidate {
		Objects.requireNonNull(garment, "garment");
		kind = kind == null ? "" : kind;
	}

	/** The last word of a sub-type, lower case and singular; a few spellings of one kind made one. */
	public static String kindWord(String subtype) {
		if (subtype == null || subtype.isBlank()) {
			return "";
		}
		String[] words = subtype.strip().toLowerCase(Locale.ROOT).split("\\s+");
		return normal(words[words.length - 1]);
	}

	/** The words of a garment's name and sub-type, normalized like {@link #kindWord}. */
	static Set<String> words(String text) {
		Set<String> out = new HashSet<>();
		for (String w : text.toLowerCase(Locale.ROOT).split("\\s+")) {
			if (!w.isEmpty()) {
				out.add(normal(w));
			}
		}
		return out;
	}

	private static String normal(String word) {
		// "t-shirt" and "tee" are one kind; splitting on the hyphen instead would make every t-shirt a "shirt"
		if (word.equals("t-shirt") || word.equals("t-shirts") || word.equals("tshirt")) {
			return "tee";
		}
		return word.length() > 3 && word.endsWith("s") && !word.endsWith("ss") ? word.substring(0, word.length() - 1)
				: word;
	}

}
