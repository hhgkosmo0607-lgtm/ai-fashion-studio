package com.aifashion.styling.domain.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.styling.domain.traits.color.ColorTraits;

import static com.aifashion.styling.domain.engine.EngineFixtures.TABLES;
import static org.assertj.core.api.Assertions.assertThat;

/** engine-weights.csv, engine-rules.csv and occasions.csv hold every number the rule code reads. */
class EngineTablesTest {

	static final Path ENGINE_SRC = Path.of("src/main/java/com/aifashion/styling/domain/engine");

	@Test
	void weightsSumToOneAndEveryDimensionHasACap() {
		double sum = 0;
		for (Dimension d : Dimension.values()) {
			sum += TABLES.w("weight." + d.name());
			if (d != Dimension.PREFERENCE) {
				assertThat(TABLES.w("cap." + d.name())).isPositive();
			}
		}
		assertThat(sum).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-9));
		assertThat(TABLES.w("theta")).isEqualTo(0.50);
		assertThat(TABLES.w("floor")).isEqualTo(0.3);
	}

	@Test
	void occasionRangesFromTheWorkUnit() {
		assertThat(TABLES.range(Occasion.DAILY)).isEqualTo(new EngineTables.Range(1.5, 3.5));
		assertThat(TABLES.range(Occasion.OFFICE_BUSINESS)).isEqualTo(new EngineTables.Range(4, 5));
		for (Occasion o : Occasion.values()) {
			assertThat(TABLES.range(o).min()).isLessThan(TABLES.range(o).max());
		}
	}

	@Test
	void midWordsComeFromTheCloTable() {
		assertThat(TABLES.midWords()).contains("cardigan", "니트", "knit", "fleece");
	}

	@Test
	void everyKeyTheCodeReadsIsInTheTables() throws IOException {
		Pattern rule = Pattern.compile("(?:add|points|rule)\\(\"([^\"]+)\"");
		Pattern weight = Pattern.compile("\\bw\\(\"([^\"]+)\"\\)");
		TreeSet<String> rules = new TreeSet<>();
		TreeSet<String> weights = new TreeSet<>();
		// walk, not list: the buy/ subpackage (SR-6) reads keys too
		try (Stream<Path> files = Files.walk(ENGINE_SRC)) {
			for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
				String src = Files.readString(f);
				Matcher m = rule.matcher(src);
				while (m.find()) {
					rules.add(m.group(1));
				}
				m = weight.matcher(src);
				while (m.find()) {
					weights.add(m.group(1));
				}
			}
		}
		assertThat(rules).hasSizeGreaterThan(80);
		assertThat(weights).hasSizeGreaterThan(80);
		List<String> missing = new ArrayList<>();
		rules.stream().filter(r -> !TABLES.rules().containsKey(r)).forEach(r -> missing.add("rule " + r));
		weights.stream().filter(k -> !TABLES.weights().containsKey(k)).forEach(k -> missing.add("weight " + k));
		// keys the code builds from enums
		for (int i = 1; i <= 12; i++) {
			check(missing, "level." + i);
		}
		for (LegShape l : LegShape.values()) {
			check(missing, "leg." + l.name());
		}
		for (SkirtShape s : SkirtShape.values()) {
			check(missing, "skirt." + s.name());
		}
		for (ColorTraits.Role r : ColorTraits.Role.values()) {
			check(missing, "role." + r.name());
		}
		for (String a : List.of("OUTER", "MID", "TOP", "TOP.covered", "BOTTOM", "DRESS", "SHOES", "SCARF")) {
			check(missing, "area." + a);
		}
		assertThat(missing).isEmpty();
	}

	@Test
	void everyRuleInTheTableHasANote() {
		assertThat(TABLES.rules().values()).allSatisfy(r -> assertThat(r.noteKo()).isNotBlank());
		// STYLE-RULES §3 groups and FORMULAS §4 N rules that score (N3 is a generation strategy, see the engine)
		for (String id : List.of("C1.3", "C2", "C3.near", "C4", "C5.high", "C6", "C7", "C8", "C9.low", "C10.flat",
				"C11", "C12.echo", "S1", "S2.bad", "S3.good", "S4.good", "S5", "S6", "S7", "S8.good", "S9.good",
				"S10.good", "S11.good", "F1.2", "F2", "F3.1", "F4", "F5", "T1", "T2", "T3", "T4", "T5.same", "T6",
				"T7.near", "T8", "W2", "W3", "W4.swing", "W5.canvas", "W6", "P3.decay", "P4", "P5", "N1", "N2", "N4",
				"N5", "N6", "N7", "N8.match", "N9", "N10", "N11.denim")) {
			assertThat(TABLES.rules()).containsKey(id);
		}
	}

	private static void check(List<String> missing, String key) {
		if (!TABLES.weights().containsKey(key)) {
			missing.add("weight " + key);
		}
	}

}
