package com.aifashion.analysis.domain;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.aifashion.analysis.domain.SizeChartReading.Basis;
import com.aifashion.analysis.domain.SizeChartReading.Column;
import com.aifashion.analysis.domain.SizeChartReading.Row;
import com.aifashion.analysis.domain.SizeChartReading.Unit;
import com.aifashion.platform.DomainException;
import com.aifashion.wardrobe.api.GarmentCategory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** docs/SIZE-CHART.md §3: normalization, the checks that stop silent misreads, and the chart's life cycle. */
class SizeChartTest {

	static final Instant NOW = Instant.parse("2026-11-09T03:00:00Z");

	static final List<Column> TEE = List.of(new Column("총장", Measurement.LENGTH, Basis.NOT_WIDTH),
			new Column("어깨", Measurement.SHOULDER, Basis.NOT_WIDTH), new Column("가슴단면", Measurement.CHEST, Basis.HALF));

	static SizeChartReading reading(Unit unit, List<Column> columns, List<Row> rows) {
		return new SizeChartReading(true, unit, columns, rows, List.of(), 1);
	}

	static List<Row> teeRows() {
		return List.of(new Row("S", List.of(68.0, 46.0, 52.0)), new Row("M", List.of(70.0, 48.0, 54.5)),
				new Row("L", List.of(72.0, 50.0, 57.0)));
	}

	@Test
	void inchesAndCircumferenceBecomeFlatCentimetres() {
		var pants = reading(Unit.INCH, List.of(new Column("Waist", Measurement.WAIST, Basis.FULL),
				new Column("Rise", Measurement.RISE, Basis.NOT_WIDTH), new Column("Height", null, Basis.NOT_WIDTH)),
				List.of(new Row("M", java.util.Arrays.asList(30.5, 11.5, null))));
		SizeRow m = pants.normalize().get(0);
		assertThat(m.cm()).containsExactly(Map.entry(Measurement.WAIST, 38.7), Map.entry(Measurement.RISE, 29.2));
	}

	@Test
	void cleanReadingHasNoWarnings() {
		var rows = reading(Unit.CM, TEE, teeRows()).normalize();
		assertThat(SizeChartCheck.warnings(rows, "M", GarmentCategory.TOP, List.of())).isEmpty();
	}

	@Test
	void circumferenceReadAsFlatIsCaught() {
		// a coat chest printed as 둘레 112 but read as 단면: 112 cm across one side is impossible
		var coat = reading(Unit.CM, List.of(new Column("가슴둘레", Measurement.CHEST, Basis.HALF),
				new Column("총장", Measurement.LENGTH, Basis.NOT_WIDTH)), List.of(new Row("M", List.of(112.0, 112.0))));
		assertThat(SizeChartCheck.warnings(coat.normalize(), "M", GarmentCategory.OUTER, List.of()))
			.anyMatch(w -> w.startsWith("S1:RANGE:M/CHEST"));
	}

	@Test
	void flatReadAsCircumferenceIsCaught() {
		var tee = reading(Unit.CM, List.of(new Column("가슴", Measurement.CHEST, Basis.FULL),
				new Column("총장", Measurement.LENGTH, Basis.NOT_WIDTH)), List.of(new Row("M", List.of(54.0, 70.0))));
		assertThat(SizeChartCheck.warnings(tee.normalize(), "M", GarmentCategory.TOP, List.of()))
			.anyMatch(w -> w.startsWith("S1:RANGE:M/CHEST=27.0"));
	}

	@Test
	void inchesReadAsCentimetresAreCaught() {
		var pants = reading(Unit.CM, List.of(new Column("Waist", Measurement.WAIST, Basis.FULL),
				new Column("Inseam", Measurement.INSEAM, Basis.NOT_WIDTH)), List.of(new Row("M", List.of(30.5, 30.0))));
		assertThat(SizeChartCheck.warnings(pants.normalize(), "M", GarmentCategory.BOTTOM, List.of()))
			.anyMatch(w -> w.startsWith("S1:RANGE:M/WAIST"))
			.anyMatch(w -> w.startsWith("S1:RANGE:M/INSEAM"));
	}

	/** One number dropped: the rest move a column left and can still look plausible (review of 2026-11-27). */
	@Test
	void aRowWithTooFewNumbersIsFlagged() {
		var rows = List.of(new Row("S", List.of(68.0, 46.0, 52.0)), new Row("M", List.of(70.0, 54.5)));
		assertThat(SizeChartCheck.shape(reading(Unit.CM, TEE, rows))).containsExactly("S7:CELL_COUNT:M=2/3");
		assertThat(SizeChartCheck.shape(reading(Unit.CM, TEE, teeRows()))).isEmpty();
	}

	@Test
	void shiftedRowsAreCaughtByOrder() {
		var rows = List.of(new Row("S", List.of(70.0, 48.0, 54.5)), new Row("M", List.of(68.0, 46.0, 52.0)));
		assertThat(SizeChartCheck.warnings(reading(Unit.CM, TEE, rows).normalize(), "M", null, List.of()))
			.anyMatch(w -> w.startsWith("S2:ORDER:LENGTH:S>M"));
	}

	@Test
	void missingBoughtSizeUnreadableCellsAndWrongCategoryAreFlagged() {
		var rows = reading(Unit.CM, TEE, teeRows()).normalize();
		assertThat(SizeChartCheck.warnings(rows, "XL", null, List.of())).containsExactly("S4:OWNED_SIZE_MISSING:XL");
		assertThat(SizeChartCheck.warnings(rows, "M", null, List.of("M/어깨"))).containsExactly("S5:UNREADABLE:M/어깨");
		assertThat(SizeChartCheck.warnings(rows, "M", GarmentCategory.BOTTOM, List.of())).containsExactly("S6:CATEGORY:BOTTOM");
	}

	@Test
	void cleanReadingWithBoughtSizeSavesItself() {
		var chart = SizeChart.pending(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "M", NOW);
		chart.complete(reading(Unit.CM, TEE, teeRows()).normalize(), List.of(), "{}", "m", "v1", NOW);
		assertThat(chart.status()).isEqualTo(SizeChartStatus.CONFIRMED);
		assertThat(chart.owned().orElseThrow().cm()).containsEntry(Measurement.CHEST, 54.5);
	}

	@Test
	void unknownBoughtSizeAsksThenConfirms() {
		var chart = SizeChart.pending(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, NOW);
		chart.complete(reading(Unit.CM, TEE, teeRows()).normalize(), List.of(), "{}", "m", "v1", NOW);
		assertThat(chart.status()).isEqualTo(SizeChartStatus.READY);
		assertThatThrownBy(() -> chart.chooseSize("XXL", NOW)).isInstanceOf(DomainException.class);
		chart.chooseSize("L", NOW);
		assertThat(chart.status()).isEqualTo(SizeChartStatus.CONFIRMED);
		assertThat(chart.snapshot().ownedSize()).isEqualTo("L");
	}

	@Test
	void singleFreeSizeNeedsNoChoice() {
		var chart = SizeChart.pending(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, NOW);
		chart.complete(List.of(new SizeRow("FREE", Map.of(Measurement.LENGTH, 118.0, Measurement.CHEST, 64.0))), List.of(),
				"{}", "m", "v1", NOW);
		assertThat(chart.status()).isEqualTo(SizeChartStatus.CONFIRMED);
		assertThat(chart.snapshot().ownedSize()).isEqualTo("FREE");
	}

	@Test
	void warningsWaitForTheUserWhoMayFixNumbers() {
		var chart = SizeChart.pending(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "M", NOW);
		chart.complete(reading(Unit.CM, TEE, teeRows()).normalize(), List.of("S5:UNREADABLE:M/어깨"), "{}", "m", "v1", NOW);
		assertThat(chart.status()).isEqualTo(SizeChartStatus.NEEDS_REVIEW);
		assertThatThrownBy(() -> chart.chooseSize("M", NOW)).isInstanceOf(DomainException.class);

		var fixed = List.of(new SizeRow("M", Map.of(Measurement.LENGTH, 70.0, Measurement.SHOULDER, 47.5)));
		chart.confirm(fixed, "M", NOW);
		assertThat(chart.status()).isEqualTo(SizeChartStatus.CONFIRMED);
		assertThat(chart.snapshot().userEdited()).isTrue();
		assertThat(chart.snapshot().warnings()).isEmpty();
		assertThat(chart.owned().orElseThrow().cm()).containsEntry(Measurement.SHOULDER, 47.5);
	}

}
