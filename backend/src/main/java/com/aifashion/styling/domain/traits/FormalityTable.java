package com.aifashion.styling.domain.traits;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** style/formality.csv (T1) and style/formality-modifiers.csv (T2, T6). */
public final class FormalityTable {

	/** A sub-type's base formality and the ★ evening mark. */
	public record Base(double formality, boolean evening) {
	}

	/**
	 * One modifier row.
	 *
	 * @param scope null, or TAILORED / PADDED / OUTER / TOP / SHOES: the row applies only to such garments
	 */
	public record Modifier(String field, String scope, String keyword, double delta) {

		public Modifier {
			keyword = keyword.toLowerCase(Locale.ROOT);
		}

		/** "material:TAILORED" → field material, scope TAILORED. */
		public static Modifier of(String fieldAndScope, String keyword, double delta) {
			int colon = fieldAndScope.indexOf(':');
			return colon < 0 ? new Modifier(fieldAndScope, null, keyword, delta)
					: new Modifier(fieldAndScope.substring(0, colon), fieldAndScope.substring(colon + 1), keyword, delta);
		}

	}

	/** The scope of the K1 padding modifiers, which add up instead of the longest one counting. */
	static final String PADDED = "PADDED";

	private static final double PADDED_CAP = 1.0;

	private final SlotKeywords<Base> bases;
	private final List<Modifier> modifiers;

	public FormalityTable(List<SlotKeywords.Row<Base>> bases, List<Modifier> modifiers) {
		this.bases = new SlotKeywords<>(bases);
		List<Modifier> sorted = new ArrayList<>(modifiers);
		sorted.sort(Comparator.comparingInt((Modifier m) -> m.keyword().length()).reversed());
		this.modifiers = List.copyOf(sorted);
	}

	SlotKeywords<Base> bases() {
		return bases;
	}

	/**
	 * The longest modifier of this field found in the text whose scope applies, leaving out keywords the matched
	 * base keyword already contains (트위드자켓 is already tweed). PADDED rows are left to {@link #padded}.
	 */
	Optional<Modifier> modifier(String field, String text, List<String> scopes, String baseKeyword) {
		return found(field, text, scopes, baseKeyword).filter(m -> !PADDED.equals(m.scope())).findFirst();
	}

	/**
	 * K1: every PADDED modifier of this field in the text added up, held to ±{@value #PADDED_CAP}, since a padding
	 * reads dressier the more of matte, hoodless and coat-style it is. A word inside a longer one found is not
	 * counted again.
	 */
	double padded(String field, String text, List<String> scopes, String baseKeyword) {
		List<String> counted = new ArrayList<>();
		double sum = 0;
		for (Modifier m : found(field, text, scopes, baseKeyword).filter(m -> PADDED.equals(m.scope())).toList()) {
			if (counted.stream().noneMatch(k -> k.contains(m.keyword()))) {
				counted.add(m.keyword());
				sum += m.delta();
			}
		}
		return Math.clamp(sum, -PADDED_CAP, PADDED_CAP);
	}

	private Stream<Modifier> found(String field, String text, List<String> scopes, String baseKeyword) {
		if (text == null || text.isBlank()) {
			return Stream.empty();
		}
		String t = text.toLowerCase(Locale.ROOT);
		String base = baseKeyword == null ? "" : baseKeyword;
		return modifiers.stream()
			.filter(m -> m.field().equals(field))
			.filter(m -> m.scope() == null || scopes.contains(m.scope()))
			.filter(m -> !base.contains(m.keyword()))
			.filter(m -> t.contains(m.keyword()));
	}

	/** T6 denim wash level D: raw 5 … bleach 1, 0 for the black/grey track; empty when the text does not say. */
	public Optional<Integer> washLevel(String text) {
		return modifier("wash", text, List.of(), null).map(m -> (int) m.delta());
	}

}
