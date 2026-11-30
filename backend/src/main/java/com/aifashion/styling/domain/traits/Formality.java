package com.aifashion.styling.domain.traits;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.wardrobe.api.GarmentCategory;

/**
 * A garment's formality, 1 athletic … 5 formal (FRM-01): the sub-type's base from T1 plus one T2 modifier per field
 * (and, on a padded outer, the K1 words added up to ±1), clamped to 1–5 and rounded to 0.25.
 *
 * @param source INFERRED when a T1 keyword matched the sub-type, DEFAULT when the slot's fallback was used
 * @param keyword the matched T1 keyword, null for the fallback
 */
public record Formality(double value, boolean evening, Provenance source, String keyword) {

	public static Formality of(GarmentCategory category, GarmentAttributes a, boolean denim, boolean tailored,
			boolean padded, FormalityTable table) {
		Optional<Keywords.Entry<FormalityTable.Base>> match = table.bases().find(category, a.subtype());
		FormalityTable.Base base = match.map(Keywords.Entry::value)
			.or(() -> table.bases().fallback(category))
			.orElse(new FormalityTable.Base(2.5, false));
		String keyword = match.map(Keywords.Entry::keyword).orElse(null);

		List<String> scopes = new ArrayList<>();
		scopes.add(category.name());
		if (tailored) {
			scopes.add("TAILORED");
		}
		if (padded) {
			scopes.add(FormalityTable.PADDED);
		}
		List<String> details = new ArrayList<>(a.details());
		details.add(a.subtype());
		// A shape flag counts like the words in details (FRM-10, T2 big logo).
		if (Boolean.TRUE.equals(a.shape().distressed())) {
			details.add("distressed");
		}
		if (Boolean.TRUE.equals(a.shape().bigLogo())) {
			details.add("big logo");
		}
		List<String> colorNames = new ArrayList<>();
		for (ColorSpec c : a.colors()) {
			colorNames.add(c.nameEn());
			colorNames.add(c.nameKo());
		}

		double value = base.formality();
		value += delta(table, "material", a.material(), scopes, keyword);
		value += delta(table, "pattern", a.pattern(), scopes, keyword);
		value += delta(table, "details", Keywords.text(details), scopes, keyword);
		value += delta(table, "color", Keywords.text(colorNames), scopes, keyword);
		if (denim) {
			List<String> denimText = new ArrayList<>(details);
			denimText.add(a.material());
			denimText.addAll(colorNames);
			value += delta(table, "denim", Keywords.text(denimText), scopes, keyword);
		}
		boolean evening = base.evening();
		return new Formality(round(value), evening, match.isPresent() ? Provenance.INFERRED : Provenance.DEFAULT,
				keyword);
	}

	private static double delta(FormalityTable table, String field, String text, List<String> scopes, String keyword) {
		return table.modifier(field, text, scopes, keyword).map(FormalityTable.Modifier::delta).orElse(0.0)
				+ table.padded(field, text, scopes, keyword);
	}

	private static double round(double v) {
		return Math.round(Math.clamp(v, 1.0, 5.0) * 4.0) / 4.0;
	}

}
