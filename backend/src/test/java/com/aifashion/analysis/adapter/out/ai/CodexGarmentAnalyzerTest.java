package com.aifashion.analysis.adapter.out.ai;

import com.aifashion.analysis.api.GarmentShape;
import com.aifashion.analysis.application.port.GarmentAnalyzer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** Parses fixed answers; never calls Codex (the CLI is null). */
class CodexGarmentAnalyzerTest {

	private final CodexGarmentAnalyzer analyzer = new CodexGarmentAnalyzer(null, JsonMapper.builder().build(), "gpt-6-sol");

	@Test
	void readsShape() {
		var result = parse("""
				{"fit":"RELAXED","length_level":12,"leg_shape":"WIDE","skirt_shape":null,"rise":"HIGH","warmth":"MEDIUM",
				 "neckline":null,"open_front":null,"waterproof":null,"pattern_scale":"NONE","shoe_bulk":null,
				 "distressed":false,"big_logo":false,"metal":"SILVER","heel":null,"shaft":null,"deep_neck":null,
				 "sheen":"MATTE","texture":"BRUSHED"}""");
		assertThat(result.promptVersion()).isEqualTo("garment-analysis-v3");
		// fit does not apply to BOTTOM, nor does metal, so the attributes drop them
		assertThat(result.attributes().shape()).isEqualTo(new GarmentShape(null, 12, GarmentShape.LegShape.WIDE, null,
				GarmentShape.Rise.HIGH, GarmentShape.Warmth.MEDIUM, null, null, null, GarmentShape.PatternScale.NONE, null,
				false, false, null, null, null, null, GarmentShape.Sheen.MATTE, GarmentShape.Texture.BRUSHED));
		assertThat(result.attributes().subtype()).isEqualTo("wide trousers");
	}

	@Test
	void missingShapeIsUnknown() {
		var result = analyzer.parse(answer(""), null);
		assertThat(result.attributes().shape()).isEqualTo(GarmentShape.UNKNOWN);
		assertThat(result.attributes().colors()).hasSize(1);
	}

	@Test
	void badValuesDropOnlyThatField() {
		var result = parse("""
				{"fit":null,"length_level":"long","leg_shape":"PALAZZO","skirt_shape":null,"rise":3,"warmth":"THICK",
				 "neckline":null,"open_front":null,"waterproof":null,"pattern_scale":"small","shoe_bulk":null,
				 "distressed":"yes","big_logo":true,"sheen":"GLOSSY","texture":"KNIT"}""");
		assertThat(result.attributes().shape()).isEqualTo(new GarmentShape(null, null, null, null, null,
				GarmentShape.Warmth.THICK, null, null, null, null, null, null, true, null, null, null, null, null,
				GarmentShape.Texture.KNIT));
		assertThat(result.detection().confidence()).isEqualTo(0.9);
	}

	@Test
	void v2AnswerWithoutNewFieldsLeavesThemUnknown() {
		var result = parse("""
				{"fit":null,"length_level":11,"leg_shape":"STRAIGHT","skirt_shape":null,"rise":null,"warmth":null,
				 "neckline":null,"open_front":null,"waterproof":null,"pattern_scale":null,"shoe_bulk":null,
				 "distressed":null,"big_logo":null}""");
		var shape = result.attributes().shape();
		assertThat(shape.legShape()).isEqualTo(GarmentShape.LegShape.STRAIGHT);
		assertThat(shape.sheen()).isNull();
		assertThat(shape.texture()).isNull();
	}

	private GarmentAnalyzer.Result parse(String shape) {
		return analyzer.parse(answer(",\"shape\":" + shape), null);
	}

	private static String answer(String shapeField) {
		return """
				{"garments_detected":[{"label":"trousers","bbox":[0.1,0.1,0.9,0.9],"is_primary":true}],"faces_detected":[],
				 "attributes":{"category":"BOTTOM","subtype":"wide trousers",
				  "colors":[{"name_en":"navy","name_ko":"네이비","hex":"#1F2A44","role":"PRIMARY"}],
				  "material":{"guess":"wool","confidence":0.7},"pattern":"solid","fit":"relaxed","length":"full",
				  "details":["belt loops"],"season":["autumn"],"style_keywords":["classic"],"visible_text":""%s},
				 "confidence":0.9}""".formatted(shapeField);
	}

}
