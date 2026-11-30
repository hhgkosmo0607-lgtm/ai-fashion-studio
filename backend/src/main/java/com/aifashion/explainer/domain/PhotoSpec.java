package com.aifashion.explainer.domain;

import java.util.Objects;

/**
 * What a slide's photo should show (look and feel only, never evidence of structure). The brief is English because it goes
 * straight into the image prompt; the slide's sentences are the Korean caption the reader sees and the verifier checks.
 */
public record PhotoSpec(Purpose purpose, String briefEn) {

	public enum Purpose {
		/** macro close-up of the fabric or leather surface */
		TEXTURE,
		/** the garment shown flat or on a hanger, no people */
		STYLING,
		/** a model wearing the garment, full length, plain studio or wall */
		MODEL,
		/** a close crop of one construction detail (pocket, cuff, zip, collar) */
		DETAIL,
		/** the garment folded or laid flat, seen from above */
		FLAT,
		/** one or two people wearing it outdoors in daylight */
		STREET
	}

	public PhotoSpec {
		Objects.requireNonNull(purpose);
		if (briefEn == null || briefEn.isBlank()) {
			throw new IllegalArgumentException("a photo needs a brief");
		}
	}

}
