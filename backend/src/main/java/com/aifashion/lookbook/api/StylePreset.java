package com.aifashion.lookbook.api;

/**
 * Mood of a lookbook: drives palette candidates for styling and backgrounds for image generation (PRD F5.4).
 */
public enum StylePreset {

	CLASSIC_HERITAGE("클래식 헤리티지", "old money, British heritage tailoring",
			"stone arcades, wood-panelled library, quiet cobblestone lanes; soft overcast light",
			"burgundy, forest green, navy, mustard, camel, ivory"),
	CITY_MINIMAL("시티 미니멀", "clean modern minimalism, tonal layering",
			"concrete gallery, glass lobby, empty crosswalk at dusk; cool daylight",
			"black, charcoal, stone grey, ecru, steel blue, olive"),
	WEEKEND_CASUAL("위켄드 캐주얼", "relaxed weekend casual, workwear and denim",
			"sunlit cafe terrace, bookshop corner, autumn park path; warm afternoon light",
			"indigo, rust, oatmeal, khaki, cream, brick red");

	private final String labelKo;
	private final String mood;
	private final String scenes;
	private final String paletteHints;

	StylePreset(String labelKo, String mood, String scenes, String paletteHints) {
		this.labelKo = labelKo;
		this.mood = mood;
		this.scenes = scenes;
		this.paletteHints = paletteHints;
	}

	public String labelKo() {
		return labelKo;
	}

	public String mood() {
		return mood;
	}

	public String scenes() {
		return scenes;
	}

	public String paletteHints() {
		return paletteHints;
	}

}
