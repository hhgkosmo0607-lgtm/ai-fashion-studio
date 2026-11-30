package com.aifashion.jobs.api;

public enum JobType {

	ANALYZE_GARMENT(3), SUGGEST_OUTFITS(3), GENERATE_MODEL_REF(3), GENERATE_OUTFIT_IMAGE(3), GENERATE_COVER(3),
	GENERATE_FLATLAY(3), EVALUATE_ASSET(2), RENDER_CAROUSEL(2), RENDER_REEL(2), READ_SIZE_CHART(2), WRITE_EXPLAINER(2), VERIFY_EXPLAINER(2), GENERATE_EXPLAINER_IMAGE(2),
	TRANSLATE_EXPLAINER(2), CHECK_EXPLAINER_IMAGES(2), SUGGEST_TOPICS(2),
	/** closet looks: on request, the morning outfit and the midday pick (docs/PLAN-CLOSET.md) */
	SUGGEST_CLOSET_LOOKS(2),
	/** one attempt: a failed post is asked for again by a person, never retried behind their back */
	PUBLISH_INSTAGRAM(1);

	private final int defaultMaxAttempts;

	JobType(int defaultMaxAttempts) {
		this.defaultMaxAttempts = defaultMaxAttempts;
	}

	public int defaultMaxAttempts() {
		return defaultMaxAttempts;
	}

}
