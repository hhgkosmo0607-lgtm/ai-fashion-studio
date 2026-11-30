package com.aifashion.styling.domain.traits;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.api.GarmentShape;
import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.PatternScale;
import com.aifashion.analysis.api.GarmentShape.ShoeBulk;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.traits.MaterialTraits.Season;
import com.aifashion.styling.domain.traits.color.Neutral;

import static com.aifashion.wardrobe.api.GarmentCategory.BOTTOM;
import static com.aifashion.wardrobe.api.GarmentCategory.OUTER;
import static com.aifashion.wardrobe.api.GarmentCategory.SHOES;
import static com.aifashion.wardrobe.api.GarmentCategory.TOP;
import static org.assertj.core.api.Assertions.assertThat;

class GarmentTraitsTest {

	static GarmentShape shape(Fit fit, Integer length, Warmth warmth, PatternScale scale) {
		return new GarmentShape(fit, length, null, null, null, warmth, null, null, null, scale, null, null, null);
	}

	static GarmentTraits traits(GarmentAttributes a) {
		return GarmentTraits.of(a.category(), a, TestTables.TABLES);
	}

	@Test
	void shapeValueIsReadTextIsInferredNothingIsDefault() {
		GarmentAttributes read = TestTables.garment(TOP, "t-shirt", null, null, "oversized", "cropped", List.of(),
				List.of(), shape(Fit.SLIM, 4, null, null));
		assertThat(traits(read).fit()).isEqualTo(Traced.read(Fit.SLIM));
		assertThat(traits(read).lengthLevel()).isEqualTo(Traced.read(4));

		GarmentAttributes guessed = TestTables.garment(TOP, "t-shirt", null, null, "Oversized fit", "cropped",
				List.of(), List.of(), null);
		assertThat(traits(guessed).fit()).isEqualTo(new Traced<>(Fit.OVERSIZED, Provenance.INFERRED));
		assertThat(traits(guessed).lengthLevel()).isEqualTo(new Traced<>(2, Provenance.INFERRED));

		GarmentAttributes nothing = TestTables.garment(TOP, null);
		assertThat(traits(nothing).fit()).isEqualTo(Traced.unknown());
		assertThat(traits(nothing).lengthLevel()).isEqualTo(Traced.unknown());
		assertThat(traits(nothing).rise()).isEqualTo(Traced.unknown());
		assertThat(traits(nothing).warmth()).isEqualTo(new Traced<>(Warmth.MEDIUM, Provenance.DEFAULT));
		assertThat(traits(nothing).slot()).isEqualTo(Slot.TOP);
	}

	@Test
	void fitWordsFromSilhouetteTable() {
		assertThat(traits(TestTables.garment(TOP, "shirt", null, null, "세미오버", null, List.of(), List.of(), null))
			.fit().value()).isEqualTo(Fit.RELAXED);
		assertThat(traits(TestTables.garment(TOP, "shirt", null, null, "regular", null, List.of(), List.of(), null))
			.fit().value()).isEqualTo(Fit.REGULAR);
		// Trousers have no fit in the shape model; their width is the leg shape.
		assertThat(traits(TestTables.garment(BOTTOM, "slim jeans", null, null, "slim", null, List.of(), List.of(),
				null)).fit()).isEqualTo(Traced.unknown());
	}

	@Test
	void legAndSkirtShapesFromTheSubtype() {
		GarmentTraits wide = traits(TestTables.garment(BOTTOM, "wide-leg trousers"));
		assertThat(wide.legShape()).isEqualTo(new Traced<>(LegShape.WIDE, Provenance.INFERRED));
		assertThat(wide.skirtShape()).isEqualTo(Traced.unknown());
		assertThat(traits(TestTables.garment(BOTTOM, "cargo pants")).legShape().value()).isEqualTo(LegShape.WIDE);
		assertThat(traits(TestTables.garment(BOTTOM, "일자 슬랙스")).legShape().value()).isEqualTo(LegShape.STRAIGHT);

		GarmentTraits pleated = traits(TestTables.garment(BOTTOM, "pleated midi skirt"));
		assertThat(pleated.skirtShape()).isEqualTo(new Traced<>(SkirtShape.PLEATED, Provenance.INFERRED));
		assertThat(pleated.legShape()).isEqualTo(Traced.unknown());
		GarmentTraits flare = traits(TestTables.garment(BOTTOM, "flare skirt"));
		assertThat(flare.skirtShape().value()).isEqualTo(SkirtShape.FLARE);
		assertThat(flare.legShape()).isEqualTo(Traced.unknown());
	}

	@Test
	void seasonOfTheFabric() {
		assertThat(traits(TestTables.garment(TOP, "린넨 셔츠", "린넨", null, null, null, List.of(), List.of(), null))
			.material().season()).isEqualTo(Season.SS_ONLY);
		assertThat(traits(TestTables.garment(OUTER, "트위드 재킷", "트위드", null, null, null, List.of(), List.of(), null))
			.material().season()).isEqualTo(Season.AW_ONLY);
		assertThat(traits(TestTables.garment(TOP, "shirt", "linen blend", null, null, null, List.of(), List.of(), null))
			.material().season()).isEqualTo(Season.ALL);
		assertThat(traits(TestTables.garment(TOP, "셔츠", "혼방 린넨", null, null, null, List.of(), List.of(), null))
			.material().season()).isEqualTo(Season.ALL);
		assertThat(traits(TestTables.garment(TOP, "shirt")).material()).isEqualTo(MaterialTraits.UNKNOWN);
		// STYLE-RULES T1 counts flannel as winter-only (SR-3c).
		assertThat(traits(TestTables.garment(BOTTOM, "flannel trousers", "flannel", null, null, null, List.of(),
				List.of(), null)).material().season()).isEqualTo(Season.AW_ONLY);
	}

	@Test
	void sheenAndTextureSeenInThePhotoBeatTheFabricTable() {
		MaterialTraits table = traits(TestTables.garment(OUTER, "트위드 재킷", "트위드", null, null, null, List.of(),
				List.of(), null)).material();
		assertThat(table.texture()).isEqualTo(MaterialTraits.Texture.ROUGH);
		assertThat(table.sheen()).isZero();

		MaterialTraits read = traits(TestTables.garment(OUTER, "트위드 재킷", "트위드", null, null, null, List.of(),
				List.of(), sheenTexture(GarmentShape.Sheen.HIGH, GarmentShape.Texture.QUILTED))).material();
		assertThat(read.texture()).isEqualTo(MaterialTraits.Texture.QUILTED);
		assertThat(read.sheen()).isEqualTo(3);
		assertThat(read.season()).isEqualTo(Season.AW_ONLY);

		// KNIT is a texture of its own since SR-10 (T3, C10 count it apart from smooth wool); an unknown fabric gets the
		// photo's values alone.
		MaterialTraits knit = traits(TestTables.garment(TOP, "sweater", "wool", null, null, null, List.of(), List.of(),
				sheenTexture(GarmentShape.Sheen.SOFT, GarmentShape.Texture.KNIT))).material();
		assertThat(knit.texture()).isEqualTo(MaterialTraits.Texture.KNIT);
		assertThat(knit.sheen()).isEqualTo(1);
		assertThat(traits(TestTables.garment(TOP, "shirt", null, null, null, null, List.of(), List.of(),
				sheenTexture(GarmentShape.Sheen.MATTE, GarmentShape.Texture.RIBBED))).material())
			.isEqualTo(new MaterialTraits(null, MaterialTraits.Texture.RIBBED, 0, null, 1.0, false));
	}

	private static GarmentShape sheenTexture(GarmentShape.Sheen sheen, GarmentShape.Texture texture) {
		return new GarmentShape(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
				null, null, sheen, texture);
	}

	@Test
	void shoeBulkFromTheSubtypeWhenTheShapeDoesNotSay() {
		assertThat(traits(TestTables.garment(SHOES, "chunky sneaker")).shoeBulk())
			.isEqualTo(new Traced<>(ShoeBulk.CHUNKY, Provenance.INFERRED));
		assertThat(traits(TestTables.garment(SHOES, "플랫폼 샌들")).shoeBulk().value()).isEqualTo(ShoeBulk.CHUNKY);
		assertThat(traits(TestTables.garment(SHOES, "ballet flats")).shoeBulk().value()).isEqualTo(ShoeBulk.SLEEK);
		assertThat(traits(TestTables.garment(SHOES, "로퍼")).shoeBulk().value()).isEqualTo(ShoeBulk.SLEEK);
		assertThat(traits(TestTables.garment(SHOES, "canvas sneakers")).shoeBulk()).isEqualTo(Traced.unknown());
		// Only shoes; and a shape value wins over the name.
		assertThat(traits(TestTables.garment(TOP, "chunky knit")).shoeBulk()).isEqualTo(Traced.unknown());
		GarmentAttributes read = TestTables.garment(SHOES, "chunky loafer", null, null, null, null, List.of(),
				List.of(), new GarmentShape(null, null, null, null, null, null, null, null, null, null, ShoeBulk.MEDIUM,
						null, null));
		assertThat(traits(read).shoeBulk()).isEqualTo(Traced.read(ShoeBulk.MEDIUM));
	}

	@Test
	void patterns() {
		PatternTraits glen = traits(TestTables.garment(OUTER, "blazer", null, "글렌 체크", null, null, List.of(),
				List.of(), null)).pattern();
		assertThat(glen.type()).isEqualTo(PatternTraits.Type.CHECK);
		assertThat(glen.scale()).isEqualTo(new Traced<>(PatternScale.MEDIUM, Provenance.INFERRED));

		PatternTraits solid = traits(TestTables.garment(TOP, "shirt", null, "solid", null, null, List.of(), List.of(),
				null)).pattern();
		assertThat(solid.type()).isEqualTo(PatternTraits.Type.SOLID);
		assertThat(solid.loudness()).isZero();
		assertThat(traits(TestTables.garment(TOP, "shirt")).pattern().type()).isEqualTo(PatternTraits.Type.SOLID);

		// The shape's scale wins over the table's.
		PatternTraits breton = traits(TestTables.garment(TOP, "tee", null, "breton stripe", null, null, List.of(),
				List.of(), shape(null, null, null, PatternScale.SMALL))).pattern();
		assertThat(breton.type()).isEqualTo(PatternTraits.Type.STRIPE);
		assertThat(breton.scale()).isEqualTo(Traced.read(PatternScale.SMALL));
		assertThat(breton.direction()).isEqualTo(PatternTraits.Direction.H);
	}

	@Test
	void warmthAndClo() {
		GarmentTraits readThick = traits(TestTables.garment(TOP, "knit", "wool", null, null, null, List.of(),
				List.of(), shape(null, null, Warmth.THICK, null)));
		assertThat(readThick.warmth()).isEqualTo(Traced.read(Warmth.THICK));
		assertThat(readThick.clo()).isEqualTo(0.36 * 1.15);
		GarmentTraits hoodie = traits(TestTables.garment(TOP, "hoodie"));
		assertThat(hoodie.warmth()).isEqualTo(new Traced<>(Warmth.THICK, Provenance.INFERRED));
		assertThat(hoodie.clo()).isEqualTo(0.40);
	}

	@Test
	void styleFamiliesTuckingAndFlags() {
		GarmentAttributes hoodie = new GarmentAttributes(TOP, "oversized graphic hoodie", List.of(), null, null, null,
				null, List.of(), List.of(), List.of("스트릿", "minimal"));
		GarmentTraits t = traits(hoodie);
		// 스트릿 1.0 + the sub-type's street words 0.6 (counted once), minimal 1.0.
		assertThat(t.styleFamilies()).containsEntry(StyleFamily.STREET, 1.6)
			.containsEntry(StyleFamily.MINIMAL, 1.0)
			.hasSize(2);
		assertThat(t.tuckable()).isFalse();
		assertThat(traits(TestTables.garment(TOP, "oxford shirt")).tuckable()).isTrue();
		assertThat(traits(TestTables.garment(TOP, "overshirt")).tuckable()).isFalse();
		assertThat(traits(TestTables.garment(TOP, "zzz")).tuckable()).isFalse();

		GarmentTraits ripped = traits(TestTables.garment(BOTTOM, "ripped jeans"));
		assertThat(ripped.distressed()).isTrue();
		assertThat(ripped.bigLogo()).isFalse();
		assertThat(traits(TestTables.garment(BOTTOM, "jeans")).distressed()).isFalse();
	}

	@Test
	void colorsAndDenim() {
		GarmentAttributes jeans = TestTables.garment(BOTTOM, "straight jeans", "denim", null, null, null, List.of(),
				List.of(new ColorSpec("진청", "dark indigo", "#2E4A7A", "PRIMARY")), null);
		GarmentTraits t = traits(jeans);
		assertThat(t.colors()).hasSize(1);
		assertThat(t.colors().getFirst().neutral()).isEqualTo(Neutral.DENIM);
		assertThat(t.denimWash()).isEqualTo(4);
		assertThat(traits(TestTables.garment(BOTTOM, "chinos")).denimWash()).isNull();
		assertThat(traits(TestTables.garment(SHOES, "derby")).colors()).isEmpty();
	}

	/** An outer is read from its own words: the layering check's "every outer is THICK" would give jackets coat clo. */
	@Test
	void outerWarmthComesFromItsOwnWords() {
		assertThat(GarmentTraits.outerWarmth("trucker denim jacket")).isEqualTo(GarmentShape.Warmth.MEDIUM);
		assertThat(GarmentTraits.outerWarmth("short puffer jacket")).isEqualTo(GarmentShape.Warmth.THICK);
		assertThat(GarmentTraits.outerWarmth("nylon windbreaker")).isEqualTo(GarmentShape.Warmth.THIN);
		assertThat(GarmentTraits.outerWarmth("ma-1 flight jacket")).isEqualTo(GarmentShape.Warmth.MEDIUM);
		assertThat(GarmentTraits.outerWarmth("숏 패딩")).isEqualTo(GarmentShape.Warmth.THICK);
	}

}
