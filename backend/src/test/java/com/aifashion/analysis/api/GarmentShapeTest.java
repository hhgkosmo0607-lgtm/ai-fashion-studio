package com.aifashion.analysis.api;

import java.util.List;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.Heel;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.Metal;
import com.aifashion.analysis.api.GarmentShape.Neckline;
import com.aifashion.analysis.api.GarmentShape.PatternScale;
import com.aifashion.analysis.api.GarmentShape.Rise;
import com.aifashion.analysis.api.GarmentShape.Shaft;
import com.aifashion.analysis.api.GarmentShape.Sheen;
import com.aifashion.analysis.api.GarmentShape.ShoeBulk;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Texture;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.analysis.api.GarmentShape.Waterproof;
import com.aifashion.wardrobe.api.GarmentCategory;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class GarmentShapeTest {

	static final GarmentShape FULL = new GarmentShape(Fit.OVERSIZED, 5, LegShape.WIDE, SkirtShape.A_LINE, Rise.HIGH,
			Warmth.THICK, Neckline.HOODED, true, Waterproof.WATERPROOF, PatternScale.LARGE, ShoeBulk.CHUNKY, true, true,
			Metal.GOLD, Heel.LOW, Shaft.ANKLE, true, Sheen.HIGH, Texture.QUILTED);

	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void dropsFieldsThatDoNotApply() {
		assertThat(FULL.forCategory(GarmentCategory.OUTER)).isEqualTo(new GarmentShape(Fit.OVERSIZED, 5, null, null, null,
				Warmth.THICK, null, true, Waterproof.WATERPROOF, PatternScale.LARGE, null, true, true, Metal.GOLD, null,
				null, null, Sheen.HIGH, Texture.QUILTED));
		assertThat(FULL.forCategory(GarmentCategory.TOP)).isEqualTo(new GarmentShape(Fit.OVERSIZED, 5, null, null, null,
				Warmth.THICK, Neckline.HOODED, true, null, PatternScale.LARGE, null, true, true, null, null, null, true,
				Sheen.HIGH, Texture.QUILTED));
		assertThat(FULL.forCategory(GarmentCategory.DRESS)).isEqualTo(new GarmentShape(Fit.OVERSIZED, 5, null,
				SkirtShape.A_LINE, null, Warmth.THICK, Neckline.HOODED, null, null, PatternScale.LARGE, null, true, true,
				null, null, null, true, Sheen.HIGH, Texture.QUILTED));
		assertThat(FULL.forCategory(GarmentCategory.SHOES)).isEqualTo(new GarmentShape(null, null, null, null, null, null,
				null, null, Waterproof.WATERPROOF, null, ShoeBulk.CHUNKY, null, true, Metal.GOLD, Heel.LOW, Shaft.ANKLE,
				null, Sheen.HIGH, null));
		assertThat(FULL.forCategory(GarmentCategory.BAG)).isEqualTo(new GarmentShape(null, null, null, null, null, null,
				null, null, null, null, null, null, true, Metal.GOLD, null, null, null, Sheen.HIGH, null));
		assertThat(FULL.forCategory(GarmentCategory.ACCESSORY)).isEqualTo(new GarmentShape(null, null, null, null, null,
				null, null, null, null, PatternScale.LARGE, null, null, true, Metal.GOLD, null, null, null, Sheen.HIGH,
				null));
	}

	@Test
	void bottomKeepsTrousersOverSkirt() {
		assertThat(FULL.forCategory(GarmentCategory.BOTTOM)).isEqualTo(new GarmentShape(null, 5, LegShape.WIDE, null,
				Rise.HIGH, Warmth.THICK, null, null, null, PatternScale.LARGE, null, true, true, null, null, null, null,
				Sheen.HIGH, Texture.QUILTED));
		var skirt = new GarmentShape(null, 10, null, SkirtShape.PLEATED, Rise.MID, null, null, null, null, null, null,
				null, null);
		assertThat(skirt.forCategory(GarmentCategory.BOTTOM).skirtShape()).isEqualTo(SkirtShape.PLEATED);
	}

	@Test
	void lengthOutOfRangeIsUnknown() {
		assertThat(lengthOnly(0).forCategory(GarmentCategory.TOP).lengthLevel()).isNull();
		assertThat(lengthOnly(13).forCategory(GarmentCategory.TOP).lengthLevel()).isNull();
		assertThat(lengthOnly(1).forCategory(GarmentCategory.TOP).lengthLevel()).isEqualTo(1);
		assertThat(lengthOnly(12).forCategory(GarmentCategory.BOTTOM).lengthLevel()).isEqualTo(12);
	}

	@Test
	void attributesApplyCategoryAndDefaultToUnknown() {
		assertThat(attributes(GarmentCategory.TOP, null).shape()).isEqualTo(GarmentShape.UNKNOWN);
		assertThat(new GarmentAttributes(GarmentCategory.TOP, "tee", List.of(), null, null, null, null, null, null, null)
			.shape()).isEqualTo(GarmentShape.UNKNOWN);
		assertThat(attributes(GarmentCategory.SHOES, FULL).shape()).isEqualTo(FULL.forCategory(GarmentCategory.SHOES));
	}

	@Test
	void oldJsonWithoutShapeReadsAsUnknown() {
		String old = """
				{"category":"TOP","subtype":"tee","colors":[{"nameKo":"검정","nameEn":"black","hex":"#000000","role":"PRIMARY"}],
				 "material":"cotton","pattern":"solid","fit":"regular","length":"hip","details":[],"season":["summer"],
				 "styleKeywords":["casual"]}""";
		GarmentAttributes read = json.readValue(old, GarmentAttributes.class);
		assertThat(read.shape()).isEqualTo(GarmentShape.UNKNOWN);
		assertThat(read.subtype()).isEqualTo("tee");
		assertThat(json.readValue(json.writeValueAsString(read), GarmentAttributes.class)).isEqualTo(read);
	}

	@Test
	void newJsonKeepsShape() {
		GarmentAttributes attrs = attributes(GarmentCategory.OUTER, FULL);
		GarmentAttributes read = json.readValue(json.writeValueAsString(attrs), GarmentAttributes.class);
		assertThat(read).isEqualTo(attrs);
		assertThat(read.shape().fit()).isEqualTo(Fit.OVERSIZED);
		assertThat(read.shape().waterproof()).isEqualTo(Waterproof.WATERPROOF);
		assertThat(read.shape().metal()).isEqualTo(Metal.GOLD);
		assertThat(read.shape().texture()).isEqualTo(Texture.QUILTED);
	}

	@Test
	void sr1JsonReadsNewFieldsAsUnknown() {
		String sr1 = """
				{"category":"SHOES","subtype":"loafer","colors":[],"material":"leather","pattern":"solid","fit":"",
				 "length":"","details":[],"season":[],"styleKeywords":[],
				 "shape":{"waterproof":"NONE","shoeBulk":"SLEEK","bigLogo":false}}""";
		GarmentShape read = json.readValue(sr1, GarmentAttributes.class).shape();
		assertThat(read).isEqualTo(new GarmentShape(null, null, null, null, null, null, null, null, Waterproof.NONE, null,
				ShoeBulk.SLEEK, null, false));
		assertThat(read.metal()).isNull();
		assertThat(read.heel()).isNull();
	}

	private static GarmentShape lengthOnly(int level) {
		return new GarmentShape(null, level, null, null, null, null, null, null, null, null, null, null, null);
	}

	private static GarmentAttributes attributes(GarmentCategory category, GarmentShape shape) {
		return new GarmentAttributes(category, "x", List.of(new ColorSpec("검정", "black", "#000000", "PRIMARY")),
				"wool", "solid", "regular", "hip", List.of(), List.of("winter"), List.of("classic"), shape);
	}

}
