package com.aifashion.export.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Composes the sixteen carousel pages (RENDERING-PIPELINE §2.0); the reel plays the same pages. Only text and picture choices are
 * decided here; layout belongs to the templates.
 */
public final class SlideComposer {

	public static final String TEMPLATE_VERSION = "v1";
	public static final int CAROUSEL_SLIDES = 16;

	public record Color(String nameKo, String nameEn, String hex) {
	}

	public record Item(String slot, String nameKo) {
	}

	public record Look(UUID outfitId, int position, String titleKo, String titleEn, String concept, List<Color> palette,
			List<Item> items, UUID assetId, String rationale) {
	}

	/**
	 * @param anchorTitleEn short English name of the hero piece for the cover, e.g. "Suede Coat"
	 * @param anchorNameKo e.g. "스웨이드 코트"
	 */
	public record Deck(UUID lookbookId, String anchorTitleEn, String anchorNameKo, Color anchorColor, UUID coverAssetId,
			List<Look> looks, boolean aiDisclosure, String theme) {

		public Deck(UUID lookbookId, String anchorTitleEn, String anchorNameKo, Color anchorColor, UUID coverAssetId,
				List<Look> looks, boolean aiDisclosure) {
			this(lookbookId, anchorTitleEn, anchorNameKo, anchorColor, coverAssetId, looks, aiDisclosure, "heritage");
		}

		public Deck {
			theme = theme == null ? "heritage" : theme;
			looks = List.copyOf(looks);
			if (looks.size() != 6) {
				throw new IllegalArgumentException("a lookbook has six looks, got " + looks.size());
			}
		}

	}

	public List<Slide> compose(Deck deck, Supplier<UUID> ids, Instant now) {
		List<Slide> slides = new ArrayList<>();
		SlideFormat format = SlideFormat.CAROUSEL_4x5;
		slides.add(slide(ids, deck, format, 1, SlideType.COVER, null, deck.coverAssetId(), cover(deck), 50, 22, now));
		for (Look look : deck.looks()) {
			int position = look.position() * 2;
			slides.add(slide(ids, deck, format, position, SlideType.OUTFIT, look.outfitId(), look.assetId(),
					outfit(look, deck), 50, 50, now));
			slides.add(slide(ids, deck, format, position + 1, SlideType.OUTFIT_DETAIL, look.outfitId(), look.assetId(),
					outfitDetail(look), 50, 32, now));
		}
		slides.add(slide(ids, deck, format, 14, SlideType.COLOR_GUIDE, null, null, colorGuide(deck), 50, 50, now));
		slides.add(slide(ids, deck, format, 15, SlideType.LAYERING_GUIDE, null, null, layering(deck), 50, 50, now));
		slides.add(slide(ids, deck, format, 16, SlideType.CLOSING, null, null, closing(deck), 50, 50, now));
		return slides;
	}

	private static Slide slide(Supplier<UUID> ids, Deck deck, SlideFormat format, int position, SlideType type,
			UUID outfitId, UUID assetId, Map<String, Object> content, double cropX, double cropY, Instant now) {
		Map<String, Object> c = new LinkedHashMap<>(content);
		c.put("aiDisclosure", deck.aiDisclosure());
		c.put("anchorHex", deck.anchorColor().hex());
		c.put("series", deck.anchorTitleEn());
		// the page design follows the lookbook's mood (docs/CLOSET-ARCHIVE.md §8)
		c.put("theme", deck.theme());
		return new Slide(ids.get(), deck.lookbookId(), format, position, type,
				type.name().toLowerCase(Locale.ROOT).replace('_', '-') + "." + TEMPLATE_VERSION, outfitId, assetId, cropX, cropY,
				c, 1, now, now);
	}

	private static Map<String, Object> cover(Deck deck) {
		Map<String, Object> c = new LinkedHashMap<>();
		c.put("titleEn", deck.anchorTitleEn());
		c.put("subtitleEn", "Color Styling Guide");
		c.put("titleKo", deck.anchorNameKo() + " 컬러 스타일링");
		c.put("kicker", "6 Looks · " + deck.anchorColor().nameEn());
		return c;
	}

	private static Map<String, Object> outfit(Look look, Deck deck) {
		Map<String, Object> c = new LinkedHashMap<>();
		c.put("number", String.format("%02d", look.position()));
		c.put("titleKo", look.titleKo());
		c.put("titleEn", look.titleEn());
		c.put("concept", look.concept());
		c.put("colors", colors(look.palette()));
		c.put("items", look.items().stream().map(i -> Map.of("slot", i.slot(), "name", i.nameKo())).toList());
		c.put("anchorNameKo", deck.anchorNameKo());
		c.put("variant", variant(look.position()));
		c.put("density", look.concept() != null && look.concept().length() <= 32 ? "roomy" : "dense");
		return c;
	}

	/**
	 * Looks alternate between three 4:5 layouts so six outfit pages do not feel stamped out (user 2026-11-11):
	 * text left / text right / photo centered like a gallery print.
	 */
	static String variant(int position) {
		return switch ((position - 1) % 3) {
			case 0 -> "split-left";
			case 1 -> "split-right";
			default -> "gallery";
		};
	}

	private static Map<String, Object> outfitDetail(Look look) {
		Map<String, Object> c = new LinkedHashMap<>();
		c.put("number", String.format("%02d", look.position()));
		c.put("titleKo", look.titleKo());
		c.put("items", look.items().stream().map(i -> Map.of("slot", i.slot(), "slotKo", slotKo(i.slot()), "name", short_(i.nameKo()))).toList());
		c.put("rationale", shortRationale(look.rationale()));
		// short text is set large for phones; a long reason falls back to the smaller setting
		c.put("density", shortRationale(look.rationale()).length() <= 34 && look.items().size() <= 5 ? "roomy" : "dense");
		c.put("colors", colors(look.palette()));
		c.put("zoom", 1.8);
		return c;
	}

	private static String slotKo(String slot) {
		return switch (slot) {
			case "TOP" -> "상의";
			case "BOTTOM" -> "하의";
			case "MID_LAYER" -> "중간 겉옷";
			case "OUTER" -> "겉옷";
			case "SHOES" -> "신발";
			case "BAG" -> "가방";
			case "ACCESSORY" -> "액세서리";
			case "DRESS" -> "원피스";
			case "SCARF" -> "스카프";
			case "EYEWEAR" -> "안경";
			default -> slot;
		};
	}

	private static String shortRationale(String rationale) {
		if (rationale == null || rationale.isBlank()) {
			return "";
		}
		String text = rationale.strip();
		String[] sentences = text.split("(?<=[.!?。！？])\\s+");
		StringBuilder result = new StringBuilder();
		int count = 0;
		for (String sentence : sentences) {
			if (count >= 2 || result.length() > 0 && result.length() + 1 + sentence.length() > 120) {
				break;
			}
			if (sentence.length() > 120) {
				if (result.isEmpty()) {
					return sentence.substring(0, 120).strip();
				}
				break;
			}
			if (!result.isEmpty()) result.append(' ');
			result.append(sentence);
			count++;
		}
		return result.toString();
	}

	private static Map<String, Object> closing(Deck deck) {
		Map<String, Object> c = new LinkedHashMap<>();
		c.put("heading", "6 Looks · " + deck.anchorTitleEn());
		c.put("headingKo", deck.anchorNameKo() + " 6가지 코디");
		c.put("looks", deck.looks().stream().map(look -> Map.of("number", String.format("%02d", look.position()),
				"titleKo", look.titleKo(), "assetId", look.assetId().toString())).toList());
		return c;
	}

	/** One accent per look (the first palette color that is not the anchor's own), as in the reference's color list. */
	private static Map<String, Object> colorGuide(Deck deck) {
		List<Map<String, Object>> accents = new ArrayList<>();
		List<String> recipes = new ArrayList<>();
		for (Look look : deck.looks()) {
			Color accent = look.palette().stream()
				.filter(p -> !p.hex().equalsIgnoreCase(deck.anchorColor().hex()))
				.findFirst()
				.orElse(look.palette().isEmpty() ? deck.anchorColor() : look.palette().getFirst());
			accents.add(color(accent));
			recipes.add(String.join(" + ", look.palette().stream().map(Color::nameKo).toList()));
		}
		Map<String, Object> c = new LinkedHashMap<>();
		c.put("heading", deck.anchorNameKo() + "와 어울리는 포인트 컬러");
		c.put("headingEn", "Point Colors");
		c.put("colors", accents);
		c.put("recipeHeading", "색 조합 레시피");
		c.put("recipes", recipes.subList(0, Math.min(5, recipes.size())));
		return c;
	}

	/** Layer stacks of five looks, inner to outer, ending with the anchor. */
	private static Map<String, Object> layering(Deck deck) {
		List<Map<String, Object>> rows = new ArrayList<>();
		for (Look look : deck.looks().subList(0, 5)) {
			List<String> layers = new ArrayList<>();
			for (String slot : List.of("TOP", "MID_LAYER", "OUTER")) {
				look.items().stream().filter(i -> i.slot().equals(slot)).findFirst().ifPresent(i -> layers.add(short_(i.nameKo())));
			}
			Color accent = look.palette().size() > 1 ? look.palette().get(1) : deck.anchorColor();
			rows.add(Map.of("title", look.titleKo(), "layers", layers, "hex", accent.hex()));
		}
		Map<String, Object> c = new LinkedHashMap<>();
		c.put("heading", "레이어링 예시");
		c.put("headingEn", "Layering Guide");
		c.put("rows", rows);
		return c;
	}

	/** Item descriptions can be a whole sentence; the guide only needs the noun phrase before the first comma. */
	static String short_(String description) {
		String head = description.split("[,，.。]|으로|로,")[0].strip();
		if (head.length() <= 22) {
			return head;
		}
		// cut at a word boundary: a clipped word or an ellipsis reads as a mistake in large type
		int space = head.lastIndexOf(' ', 22);
		return (space > 8 ? head.substring(0, space) : head.substring(0, 22)).strip();
	}

	private static List<Map<String, Object>> colors(List<Color> palette) {
		return palette.stream().map(SlideComposer::color).toList();
	}

	/** ink: text color that stays readable on the swatch (white on dark colors, ink on light ones). */
	private static Map<String, Object> color(Color c) {
		return Map.of("nameKo", c.nameKo(), "nameEn", c.nameEn(), "hex", c.hex(), "ink", luminance(c.hex()) < 0.45 ? "#FFFFFF" : "#2A1F1A");
	}

	/** Relative luminance 0..1 of #RRGGBB (sRGB weights; good enough to pick black or white text). */
	static double luminance(String hex) {
		if (hex == null || !hex.matches("#[0-9A-Fa-f]{6}")) {
			return 1;
		}
		int r = Integer.parseInt(hex.substring(1, 3), 16);
		int g = Integer.parseInt(hex.substring(3, 5), 16);
		int b = Integer.parseInt(hex.substring(5, 7), 16);
		return (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0;
	}

}
