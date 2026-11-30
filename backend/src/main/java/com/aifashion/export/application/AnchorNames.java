package com.aifashion.export.application;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.aifashion.analysis.api.GarmentAttributes;

/**
 * Cover titles from the confirmed analysis, e.g. "Suede Coat" / "스웨이드 코트". No brand names (D-06); the user can
 * edit both on the slide.
 */
final class AnchorNames {

	private static final Map<String, String> MATERIAL_KO = new LinkedHashMap<>();
	private static final Map<String, String> PIECE_KO = new LinkedHashMap<>();

	static {
		MATERIAL_KO.put("suede", "스웨이드");
		MATERIAL_KO.put("leather", "레더");
		MATERIAL_KO.put("cashmere", "캐시미어");
		MATERIAL_KO.put("herringbone", "헤링본");
		MATERIAL_KO.put("tweed", "트위드");
		MATERIAL_KO.put("denim", "데님");
		MATERIAL_KO.put("corduroy", "코듀로이");
		MATERIAL_KO.put("linen", "리넨");
		MATERIAL_KO.put("wool", "울");
		MATERIAL_KO.put("cotton", "코튼");
		MATERIAL_KO.put("knit", "니트");
		PIECE_KO.put("trench", "트렌치코트");
		PIECE_KO.put("coat", "코트");
		PIECE_KO.put("blazer", "블레이저");
		PIECE_KO.put("jacket", "재킷");
		PIECE_KO.put("cardigan", "카디건");
		PIECE_KO.put("sweater", "스웨터");
		PIECE_KO.put("shirt", "셔츠");
		PIECE_KO.put("trousers", "팬츠");
		PIECE_KO.put("pants", "팬츠");
		PIECE_KO.put("skirt", "스커트");
		PIECE_KO.put("dress", "원피스");
		PIECE_KO.put("boots", "부츠");
		PIECE_KO.put("bag", "백");
	}

	private AnchorNames() {
	}

	static String titleEn(GarmentAttributes a) {
		String material = find(a.material() + " " + a.pattern() + " " + a.subtype(), MATERIAL_KO);
		String piece = find(a.subtype(), PIECE_KO);
		String text = ((material == null ? "" : material + " ") + (piece == null ? a.category().name().toLowerCase(Locale.ROOT) : piece)).strip();
		return capitalize(text);
	}

	static String nameKo(GarmentAttributes a) {
		String material = find(a.material() + " " + a.pattern() + " " + a.subtype(), MATERIAL_KO);
		String piece = find(a.subtype(), PIECE_KO);
		return ((material == null ? "" : MATERIAL_KO.get(material) + " ") + (piece == null ? "아이템" : PIECE_KO.get(piece))).strip();
	}

	private static String find(String text, Map<String, String> words) {
		String lower = text == null ? "" : text.toLowerCase(Locale.ROOT);
		return words.keySet().stream().filter(lower::contains).findFirst().orElse(null);
	}

	private static String capitalize(String text) {
		StringBuilder out = new StringBuilder();
		for (String word : text.split(" ")) {
			if (!word.isEmpty()) {
				out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' ');
			}
		}
		return out.toString().strip();
	}

}
