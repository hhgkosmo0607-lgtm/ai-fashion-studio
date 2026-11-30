package com.aifashion.styling.application;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StyleTablesTest {

	static final Map<String, List<String>> HEADERS = Map.of(
			"style/color-classes.csv", List.of("kind", "name", "keyword", "lMin", "lMax", "cMin", "cMax", "hMin", "hMax"),
			"style/clo-by-kind.csv", List.of("slot", "keyword", "thin", "medium", "thick", "source"),
			"style/formality.csv", List.of("slot", "keyword", "formality", "evening"),
			"style/formality-modifiers.csv", List.of("field", "keyword", "delta"),
			"style/materials.csv", List.of("keyword", "weight", "texture", "sheen", "season", "cloFactor", "technical"),
			"style/patterns.csv", List.of("keyword", "type", "scale", "loudness", "direction"),
			"style/style-families.csv", List.of("keyword", "family"),
			"style/shape-words.csv", List.of("field", "keyword", "value"),
			"style/clo-garments.csv", List.of("kind", "name", "clo"));

	@Test
	void everyTableReadsWithItsColumns() {
		HEADERS.forEach((path, header) -> {
			StyleTables.Csv csv = StyleTables.readCsv(path);
			assertThat(csv.header()).as(path).isEqualTo(header);
			assertThat(csv.rows()).as(path).isNotEmpty().allSatisfy(r -> assertThat(r).hasSize(header.size()));
		});
	}

	@Test
	void buildsTheDomainTables() {
		var tables = new StyleTables().traitTables();
		assertThat(tables.colorNames().names()).hasSize(949);
		assertThat(tables.materials().entries()).isNotEmpty();
		assertThat(tables.patterns().entries()).isNotEmpty();
		assertThat(tables.styleFamilies().entries()).isNotEmpty();
	}

	@Test
	void quotedCellsKeepTheirCommas() {
		assertThat(StyleTables.readCsv("style/clo-garments.csv").rows())
			.anySatisfy(r -> assertThat(r.get(1)).isEqualTo("Trousers, long-sleeve shirt"));
	}

	@Test
	void missingTableFails() {
		assertThatThrownBy(() -> StyleTables.readCsv("style/nope.csv")).isInstanceOf(IllegalStateException.class);
	}

}
