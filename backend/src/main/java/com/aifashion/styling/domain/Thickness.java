package com.aifashion.styling.domain;

import java.util.Locale;

/** How bulky an inner layer is: decides how much ease the outer layer needs (SIZE-CHART.md §8). */
public enum Thickness {
	THIN, MEDIUM, THICK;

	public static Thickness of(Slot slot, String... texts) {
		if (slot == Slot.OUTER) {
			return THICK;
		}
		StringBuilder words = new StringBuilder();
		for (String value : texts) {
			if (value != null) {
				words.append(' ').append(value);
			}
		}
		String text = words.toString().toLowerCase(Locale.ROOT);
		if (has(text, "hoodie", "hood", "후드", "fleece", "플리스", "padded", "puffer", "down jacket", "down-filled", "down parka", "패딩",
				"cable", "케이블", "두꺼운")
				|| (has(text, "재킷", "자켓", "jacket")
					&& !has(text, "shirt jacket", "셔츠 재킷", "셔츠 자켓"))) {
			return THICK;
		}
		if (has(text, "knit", "니트", "sweater", "스웨터", "sweatshirt", "맨투맨", "cardigan", "가디건",
				"shirt jacket", "셔츠 재킷", "셔츠 자켓")) {
			return MEDIUM;
		}
		if (has(text, "shirt", "셔츠", "tee", "t-shirt", "티셔츠", "블라우스", "blouse", "polo", "폴로",
				"얇은 터틀넥", "thin turtleneck")) {
			return THIN;
		}
		return MEDIUM;
	}

	private static boolean has(String text, String... words) {
		for (String word : words) {
			if (text.contains(word)) {
				return true;
			}
		}
		return false;
	}
}
