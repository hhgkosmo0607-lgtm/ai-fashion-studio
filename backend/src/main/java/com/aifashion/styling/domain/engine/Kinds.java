package com.aifashion.styling.domain.engine;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.aifashion.styling.domain.Slot;

/**
 * Kinds of garment a few rules name (blazer, hoodie, knee boots …). GarmentTraits keeps numbers, not the sub-type, so
 * these are read from the candidate's name: Korean and English words, lower-case substrings, like SR-2's keyword
 * lists. Words, not scores, so they live here rather than in the tables.
 */
final class Kinds {

	enum Kind {
		SHIRT("셔츠", "shirt", "블라우스", "blouse", "남방"),
		NOT_SHIRT("t-shirt", "tshirt", "티셔츠", "sweatshirt", "맨투맨", "overshirt", "오버셔츠", "셔츠 재킷", "셔츠재킷",
				"shirt jacket", "셔켓", "shacket", "셔츠 원피스", "shirt dress"),
		HOODIE_SWEAT("후드", "hoodie", "hooded", "맨투맨", "sweatshirt", "스웨트셔츠", "crewneck sweat"),
		TAILORED("블레이저", "blazer", "수트", "suit", "정장", "sport coat", "sports coat", "테일러드", "tailored", "턱시도",
				"tuxedo"),
		/** S4: an open-front layer like a jacket; it does not set where the body splits. */
		CARDIGAN("가디건", "cardigan"),
		/** F3: jackets that sit with jeans (FRM-08). */
		SOFT_JACKET("언컨", "unstructured", "unconstructed", "트위드", "tweed", "니트 블레이저", "knit blazer", "저지 블레이저",
				"jersey blazer"),
		SCARF("스카프", "scarf", "머플러", "muffler", "목도리", "숄", "shawl", "넥워머"),
		TIGHTS("타이츠", "스타킹", "tights", "stocking"),
		KNEE_BOOTS("롱부츠", "롱 부츠", "니하이", "knee-high", "knee high", "tall boot", "over-the-knee", "하이부츠", "니부츠"),
		ANKLE_BOOTS("앵클부츠", "앵클 부츠", "ankle boot", "첼시", "chelsea", "부티", "bootie"),
		BOOTS("부츠", "boot", "워커", "combat"),
		CANVAS("캔버스", "canvas", "컨버스", "메시", "mesh", "매쉬"),
		SHORT_SLEEVE("반팔", "반소매", "short sleeve", "short-sleeve", "민소매", "나시", "sleeveless", "tank", "슬리브리스",
				"캐미솔", "camisole"),
		/** N2 soft pieces: slip, pleats, ruffles, silk. */
		SOFT("슬립", "slip", "러플", "ruffle", "실크", "silk", "새틴", "satin", "시폰", "chiffon", "플리츠", "pleat"),
		/** N2 rough pieces: chunky knit, leather, denim, work boots, sneakers. */
		ROUGH("청키", "chunky", "가죽", "leather", "레더", "데님", "denim", "jean", "청바지", "워커", "combat", "스니커즈",
				"sneaker"),
		JEANS("jean", "청바지", "데님", "denim"),
		Y2K("y2k"),
		LINEN("린넨", "리넨", "linen"),
		BLEND("혼방", "blend"),
		/** B6, H13: shoes that leave the foot open. */
		OPEN_SHOES("샌들", "sandal", "쪼리", "flip-flop", "flip flop", "뮬", "mule", "슬라이드", "slide", "슬리퍼",
				"slipper"),
		/** H15: shoes no one wears to a funeral (OCC-04 슬리퍼). */
		SLIPPERS("쪼리", "flip-flop", "flip flop", "슬라이드", "slide", "슬리퍼", "slipper"),
		/** B7 (the bare word "tie" is matched whole in {@link #tie}: tie-dye is not a tie). */
		TIE("넥타이", "necktie", "bow tie", "보타이"),
		/** K2: puffer vests and inner down worn under a coat (clo table TOP rows). */
		INNER_DOWN("down vest", "padded vest", "패딩 조끼", "패딩조끼", "inner down", "light down", "경량 패딩",
				"경량패딩"),
		/** K3: cold-weather accessories. */
		COLD_ACCESSORY("beanie", "gloves", "비니", "장갑"),
		/** K3: grip soles. */
		GRIP("lug", "non-slip", "미끄럼"),
		/** L1, L3: belts and socks are accessories the analysis names. */
		BELT("벨트", "belt"),
		SOCKS("양말", "sock"),
		/** L3: sports socks (a crew sock is the white sports one). */
		ATHLETIC("athletic", "sport", "스포츠", "운동", "gym", "crew sock", "크루 양말", "크루삭스"),
		SANDALS("샌들", "sandal"),
		/** L1, L3: leather dress shoes. */
		DRESS_SHOES("구두", "dress shoe", "oxford", "옥스퍼드", "derby", "더비", "loafer", "로퍼", "brogue", "브로그",
				"monk", "몽크"),
		LEATHER("가죽", "leather", "레더"),
		SNEAKERS("sneaker", "스니커", "운동화", "trainer"),
		/** L1: belts LTH-01 leaves out (with CANVAS). */
		WEBBING("webbing", "웨빙", "nylon", "나일론", "braided", "엮은", "fabric belt", "패브릭"),
		/** L9: accessories that draw the eye (bags by their slot, scarves by {@link #scarf}). */
		STATEMENT("모자", "hat", "cap", "캡", "beret", "베레", "목걸이", "necklace", "chain", "체인", "pendant", "펜던트",
				"시계", "watch", "ring", "반지", "bracelet", "팔찌", "bangle", "뱅글", "귀걸이", "earring", "brooch",
				"브로치");

		final List<String> words;

		Kind(String... words) {
			this.words = List.of(words);
		}

	}

	// Short names the rules use: Kinds.is(look.outer, Kinds.TAILORED)
	static final Kind TAILORED = Kind.TAILORED;
	static final Kind CARDIGAN = Kind.CARDIGAN;
	static final Kind SOFT_JACKET = Kind.SOFT_JACKET;
	static final Kind HOODIE_SWEAT = Kind.HOODIE_SWEAT;
	static final Kind TIGHTS = Kind.TIGHTS;
	static final Kind KNEE_BOOTS = Kind.KNEE_BOOTS;
	static final Kind ANKLE_BOOTS = Kind.ANKLE_BOOTS;
	static final Kind BOOTS = Kind.BOOTS;
	static final Kind CANVAS = Kind.CANVAS;
	static final Kind SHORT_SLEEVE = Kind.SHORT_SLEEVE;
	static final Kind SOFT = Kind.SOFT;
	static final Kind ROUGH = Kind.ROUGH;
	static final Kind JEANS = Kind.JEANS;
	static final Kind Y2K = Kind.Y2K;
	static final Kind LINEN = Kind.LINEN;
	static final Kind BLEND = Kind.BLEND;
	static final Kind OPEN_SHOES = Kind.OPEN_SHOES;
	static final Kind SLIPPERS = Kind.SLIPPERS;
	static final Kind GRIP = Kind.GRIP;
	static final Kind BELT = Kind.BELT;
	static final Kind SOCKS = Kind.SOCKS;
	static final Kind ATHLETIC = Kind.ATHLETIC;
	static final Kind SANDALS = Kind.SANDALS;
	static final Kind DRESS_SHOES = Kind.DRESS_SHOES;
	static final Kind LEATHER = Kind.LEATHER;
	static final Kind SNEAKERS = Kind.SNEAKERS;
	static final Kind WEBBING = Kind.WEBBING;
	static final Kind STATEMENT = Kind.STATEMENT;

	// Names → kind bits, worked out once per name: the rules ask about kinds for every outfit best() looks at.
	// A long: there are more than 32 kinds.
	private static final int CACHE_LIMIT = 50_000;
	private static final Map<String, Long> MASKS = new ConcurrentHashMap<>();

	private Kinds() {
	}

	static boolean is(Candidate c, Kind kind) {
		return c != null && (mask(c.nameKo()) & (1L << kind.ordinal())) != 0;
	}

	/** Any of the words (lower-case) in the candidate's name. */
	static boolean is(Candidate c, List<String> words) {
		if (c == null) {
			return false;
		}
		String text = c.nameKo().toLowerCase(Locale.ROOT);
		for (String w : words) {
			if (text.contains(w)) {
				return true;
			}
		}
		return false;
	}

	private static long mask(String name) {
		Long m = MASKS.get(name);
		if (m != null) {
			return m;
		}
		String text = name.toLowerCase(Locale.ROOT);
		long bits = 0;
		for (Kind k : Kind.values()) {
			for (String w : k.words) {
				if (text.contains(w)) {
					bits |= 1L << k.ordinal();
					break;
				}
			}
		}
		if (MASKS.size() >= CACHE_LIMIT) {
			MASKS.clear();
		}
		MASKS.put(name, bits);
		return bits;
	}

	static boolean shirt(Candidate c) {
		return is(c, Kind.SHIRT) && !is(c, Kind.NOT_SHIRT);
	}

	static boolean scarf(Candidate c) {
		Slot s = c.traits().slot();
		return s == Slot.SCARF || (s == Slot.ACCESSORY && is(c, Kind.SCARF));
	}

	static boolean mid(Candidate c, List<String> midWords) {
		return c.traits().slot() == Slot.MID_LAYER
				|| (c.traits().slot() == Slot.TOP && (is(c, midWords) || is(c, Kind.INNER_DOWN)));
	}

	static boolean tie(Candidate c) {
		return c != null && (is(c, Kind.TIE) || c.nameKo().trim().equalsIgnoreCase("tie"));
	}

	/** K3: a beanie or gloves (an accessory, not a scarf). */
	static boolean coldAccessory(Candidate c) {
		return c.traits().slot() == Slot.ACCESSORY && !scarf(c) && is(c, Kind.COLD_ACCESSORY);
	}

}
