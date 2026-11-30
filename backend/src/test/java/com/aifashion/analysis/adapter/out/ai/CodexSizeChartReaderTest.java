package com.aifashion.analysis.adapter.out.ai;

import com.aifashion.analysis.domain.Measurement;
import com.aifashion.analysis.domain.SizeChartReading;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** Parses a real answer from experiment E10 (case 03: inches, waist and hip around). */
class CodexSizeChartReaderTest {

	static final String ANSWER = """
			{"is_size_chart":true,"unit":"INCH","columns":[
			 {"header":"Waist","measurement":"WAIST","basis":"FULL"},{"header":"Hip","measurement":"HIP","basis":"FULL"},
			 {"header":"Rise","measurement":"RISE","basis":"NOT_WIDTH"},{"header":"Inseam","measurement":"INSEAM","basis":"NOT_WIDTH"},
			 {"header":"권장 키","measurement":"IGNORE","basis":"NOT_WIDTH"}],
			"rows":[{"label":"S","values":[28.5,38,11,30,null]},{"label":"M","values":[30.5,40,11.5,30,null]}],
			"unreadable":[],"confidence":1}""";

	@Test
	void parsesAndNormalizes() {
		var reader = new CodexSizeChartReader(null, JsonMapper.builder().build(), "gpt-6-sol");
		SizeChartReading reading = reader.parse(ANSWER);
		assertThat(reading.unit()).isEqualTo(SizeChartReading.Unit.INCH);
		assertThat(reading.columns().get(4).measurement()).isNull();
		var m = reading.normalize().get(1);
		assertThat(m.label()).isEqualTo("M");
		assertThat(m.cm()).containsEntry(Measurement.WAIST, 38.7)
			.containsEntry(Measurement.HIP, 50.8)
			.containsEntry(Measurement.RISE, 29.2)
			.containsEntry(Measurement.INSEAM, 76.2)
			.hasSize(4);
	}

}
