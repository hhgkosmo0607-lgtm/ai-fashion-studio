package com.aifashion.quality.domain;

import java.util.List;

import com.aifashion.platform.image.NormalizedBox;

/**
 * What the vision judge said about one image, before any rule is applied.
 *
 * @param anchorBox where the anchor garment is, fractions [x0, y0, x1, y1], or null if not found
 * @param personBox the whole figure, for the crop check
 * @param detailChecks one entry per confirmed detail, in order
 * @param bodyErrors "none", "ambiguous" or "clear" (M2)
 * @param textInImage letters, logos or watermark-like marks seen (T0)
 */
public record JudgeReading(NormalizedBox anchorBox, NormalizedBox personBox, List<Boolean> detailChecks,
		double texture, double identity, String bodyErrors, double naturalness, double background, double aesthetic,
		boolean textInImage, String summaryKo, List<String> fixHints) {

	public JudgeReading {
		detailChecks = List.copyOf(detailChecks);
		fixHints = List.copyOf(fixHints == null ? List.of() : fixHints);
	}

}
