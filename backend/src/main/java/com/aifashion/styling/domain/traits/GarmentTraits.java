package com.aifashion.styling.domain.traits;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.api.GarmentShape;
import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.Heel;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.Metal;
import com.aifashion.analysis.api.GarmentShape.Neckline;
import com.aifashion.analysis.api.GarmentShape.Rise;
import com.aifashion.analysis.api.GarmentShape.Shaft;
import com.aifashion.analysis.api.GarmentShape.ShoeBulk;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.analysis.api.GarmentShape.Waterproof;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.Thickness;
import com.aifashion.styling.domain.traits.color.ColorTraits;
import com.aifashion.wardrobe.api.GarmentCategory;

import static com.aifashion.wardrobe.api.GarmentCategory.BOTTOM;
import static com.aifashion.wardrobe.api.GarmentCategory.DRESS;
import static com.aifashion.wardrobe.api.GarmentCategory.OUTER;
import static com.aifashion.wardrobe.api.GarmentCategory.SHOES;
import static com.aifashion.wardrobe.api.GarmentCategory.TOP;

/**
 * One garment as numbers the style rules compute with (STYLE-RULES §2.2). Shape values the analysis or the user set
 * are READ; the ones it left empty are guessed from the free text (INFERRED) so garments analysed before the shape
 * existed still work, and otherwise unknown (DEFAULT).
 *
 * @param formality 1–5 in 0.25 steps (Formality)
 * @param evening a ★ evening-formal piece (T1)
 * @param warmth thickness; DEFAULT MEDIUM when nothing says
 * @param clo insulation of this garment: kind × thickness × material factor
 * @param styleFamilies family → score (style keyword 1.0, sub-type 0.6 per family), only families found
 * @param denimWash T6 wash level (raw 5 … bleach 1, 0 black/grey); null when not denim or the text does not say
 * @param metal hardware colour as read (SR-9), null when unknown; no text guess, LTH-04 needs what the photo shows
 * @param heel shoes only: READ, else from the sub-type (flats are FLAT), else unknown
 * @param shaft boots only, as read; the engine falls back on the boot words it already knows (Kinds)
 * @param deepNeck tops and dresses: a deep V or scoop, read or from the sub-type and details
 */
public record GarmentTraits(Slot slot, double formality, boolean evening, Traced<Fit> fit,
		Traced<Integer> lengthLevel, Traced<LegShape> legShape, Traced<SkirtShape> skirtShape, Traced<Rise> rise,
		Traced<Neckline> neckline, Traced<Boolean> openFront, Traced<Waterproof> waterproof,
		Traced<ShoeBulk> shoeBulk, Traced<Warmth> warmth, double clo, MaterialTraits material,
		PatternTraits pattern, Map<StyleFamily, Double> styleFamilies, List<ColorTraits> colors, boolean tuckable,
		boolean distressed, boolean bigLogo, Integer denimWash, Metal metal, Traced<Heel> heel, Traced<Shaft> shaft,
		boolean deepNeck) {

	private static final double STYLE_KEYWORD_WEIGHT = 1.0;
	private static final double SUBTYPE_WEIGHT = 0.6;
	private static final Set<GarmentCategory> FITTED = EnumSet.of(OUTER, TOP, DRESS);
	private static final Set<GarmentCategory> CLOTHES = EnumSet.of(OUTER, TOP, BOTTOM, DRESS);

	public GarmentTraits {
		Map<StyleFamily, Double> copy = new EnumMap<>(StyleFamily.class);
		copy.putAll(styleFamilies);
		styleFamilies = Collections.unmodifiableMap(copy);
		colors = List.copyOf(colors);
	}

	public static GarmentTraits of(GarmentCategory category, GarmentAttributes a, TraitTables tables) {
		ShapeWords words = tables.shapeWords();
		GarmentShape shape = a.shape();
		String subtype = a.subtype();
		String subtypeAndMaterial = Keywords.text(List.of(nz(subtype), nz(a.material())));
		boolean denim = words.says("DENIM", subtypeAndMaterial);
		boolean tailored = words.says("TAILORED", subtype);
		String detailsText = Keywords.text(withSubtype(a));

		Traced<Fit> fit = Traced.of(shape.fit(),
				FITTED.contains(category) ? words.find("FIT", a.fit()).map(Fit::valueOf).orElse(null) : null);
		Traced<Integer> length = Traced.of(shape.lengthLevel(),
				CLOTHES.contains(category) ? words.find("LENGTH", a.length()).map(Integer::valueOf).orElse(null) : null);
		boolean skirt = category == DRESS || (category == BOTTOM && words.says("IS_SKIRT", subtype));
		Traced<LegShape> leg = Traced.of(shape.legShape(), category == BOTTOM && !skirt
				? words.find("LEG", subtype).map(LegShape::valueOf).orElse(null) : null);
		Traced<SkirtShape> skirtShape = Traced.of(shape.skirtShape(),
				skirt ? words.find("SKIRT", subtype).map(SkirtShape::valueOf).orElse(null) : null);

		Traced<Warmth> warmth = warmth(category, a);
		MaterialTraits material = withShape(tables.materials().find(a.material()).orElse(MaterialTraits.UNKNOWN), shape);
		double clo = tables.warmth().clo(category, subtype, warmth.value()) * material.cloFactor();

		boolean padded = category == OUTER && words.says("PADDED", subtype);
		Formality formality = Formality.of(category, a, denim, tailored, padded, tables.formality());
		List<ColorTraits> colors = a.colors().stream()
			.map(c -> ColorTraits.of(c, denim, tables.colorClasses()))
			.toList();
		Integer wash = denim ? tables.formality().washLevel(Keywords.text(washText(a))).orElse(null) : null;

		return new GarmentTraits(Slot.of(category), formality.value(), formality.evening(), fit, length, leg,
				skirtShape, Traced.of(shape.rise(), null), Traced.of(shape.neckline(), null),
				Traced.of(shape.openFront(), null), Traced.of(shape.waterproof(), null),
				Traced.of(shape.shoeBulk(),
						category == SHOES ? words.find("SHOE_BULK", subtype).map(ShoeBulk::valueOf).orElse(null) : null),
				warmth, clo, material, pattern(a, tables),
				styleFamilies(a, tables), colors,
				category == TOP && words.says("TUCKABLE", subtype),
				shape.distressed() != null ? shape.distressed() : words.says("DISTRESSED", detailsText),
				shape.bigLogo() != null ? shape.bigLogo() : words.says("BIG_LOGO", detailsText),
				wash, shape.metal(),
				Traced.of(shape.heel(),
						category == SHOES ? words.find("HEEL", subtype).map(Heel::valueOf).orElse(null) : null),
				Traced.of(shape.shaft(), null),
				shape.deepNeck() != null ? shape.deepNeck()
						: (category == TOP || category == DRESS) && words.says("DEEP_NECK", detailsText));
	}

	/** shape.warmth → else Thickness from the text (the layering check's guess) → else MEDIUM. */
	private static Traced<Warmth> warmth(GarmentCategory category, GarmentAttributes a) {
		if (a.shape().warmth() != null) {
			return Traced.read(a.shape().warmth());
		}
		List<String> texts = new ArrayList<>();
		texts.add(a.subtype());
		texts.add(a.material());
		texts.addAll(a.details());
		if (Keywords.text(texts).isBlank()) {
			return new Traced<>(Warmth.MEDIUM, Provenance.DEFAULT);
		}
		if (category == GarmentCategory.OUTER) {
			return new Traced<>(outerWarmth(Keywords.text(texts).toLowerCase(java.util.Locale.ROOT)), Provenance.INFERRED);
		}
		Thickness t = Thickness.of(Slot.of(category), texts.toArray(String[]::new));
		return new Traced<>(Warmth.valueOf(t.name()), Provenance.INFERRED);
	}

	// Thickness.of calls every outer THICK (it sizes the ease an outer layer needs), which would give every jacket
	// winter-coat clo; for warmth an outer is read from its own words, MEDIUM when they say nothing.
	private static final List<String> THICK_OUTER = List.of("puffer", "padding", "padded", "down jacket", "down coat", "down-filled", "parka", "shearling",
			"mouton", "fleece", "heavy wool", "duffle", "패딩", "다운", "파카", "무스탕", "시어링", "플리스", "후리스", "더플");

	private static final List<String> THIN_OUTER = List.of("windbreaker", "anorak", "shirt jacket", "overshirt",
			"shacket", "linen", "seersucker", "lightweight", "summer", "바람막이", "아노락", "셔켓", "오버셔츠", "린넨", "얇은");

	static Warmth outerWarmth(String text) {
		if (THICK_OUTER.stream().anyMatch(text::contains)) {
			return Warmth.THICK;
		}
		return THIN_OUTER.stream().anyMatch(text::contains) ? Warmth.THIN : Warmth.MEDIUM;
	}

	/**
	 * Sheen and texture seen in the photo beat the fabric table, which only knows the fabric's name (SR-9). HIGH is
	 * sheen 3, the level T8 (TEX-08) counts as a shiny piece.
	 */
	static MaterialTraits withShape(MaterialTraits m, GarmentShape shape) {
		int sheen = shape.sheen() == null ? m.sheen() : switch (shape.sheen()) {
			case MATTE -> 0;
			case SOFT -> 1;
			case HIGH -> 3;
		};
		MaterialTraits.Texture texture = shape.texture() == null ? m.texture()
				: MaterialTraits.Texture.valueOf(shape.texture().name());
		return new MaterialTraits(m.weight(), texture, sheen, m.season(), m.cloFactor(), m.technical());
	}

	private static PatternTraits pattern(GarmentAttributes a, TraitTables tables) {
		PatternTraits.Row row = tables.patterns().find(a.pattern()).orElse(PatternTraits.SOLID);
		GarmentShape.PatternScale read = a.shape().patternScale();
		Traced<GarmentShape.PatternScale> scale = Traced.of(read, row.scale());
		return new PatternTraits(row.type(), scale, row.loudness(), row.direction());
	}

	private static Map<StyleFamily, Double> styleFamilies(GarmentAttributes a, TraitTables tables) {
		Map<StyleFamily, Double> scores = new EnumMap<>(StyleFamily.class);
		for (String keyword : a.styleKeywords()) {
			add(scores, tables.styleFamilies().all(keyword), STYLE_KEYWORD_WEIGHT);
		}
		add(scores, tables.styleFamilies().all(a.subtype()), SUBTYPE_WEIGHT);
		return scores;
	}

	private static void add(Map<StyleFamily, Double> scores, List<Keywords.Entry<StyleFamily>> found, double weight) {
		found.stream().map(Keywords.Entry::value).distinct().forEach(f -> scores.merge(f, weight, Double::sum));
	}

	private static List<String> withSubtype(GarmentAttributes a) {
		List<String> texts = new ArrayList<>(a.details());
		texts.add(a.subtype());
		return texts;
	}

	private static List<String> washText(GarmentAttributes a) {
		List<String> texts = withSubtype(a);
		texts.add(a.material());
		a.colors().forEach(c -> {
			texts.add(c.nameEn());
			texts.add(c.nameKo());
		});
		return texts;
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}

}
