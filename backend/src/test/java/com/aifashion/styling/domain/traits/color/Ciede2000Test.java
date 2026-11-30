package com.aifashion.styling.domain.traits.color;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Sharma, Wu, Dalal (2005) CIEDE2000 test data, 34 pairs (src/test/resources/style/ciede2000-sharma.tsv). */
class Ciede2000Test {

	@Test
	void matchesAllSharmaPairs() throws IOException {
		List<String> lines;
		try (InputStream in = getClass().getClassLoader().getResourceAsStream("style/ciede2000-sharma.tsv");
				BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			lines = r.lines().filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
		}
		assertThat(lines).hasSize(34);
		for (String line : lines) {
			double[] v = java.util.Arrays.stream(line.trim().split("\t")).mapToDouble(Double::parseDouble).toArray();
			double d = Ciede2000.deltaE(new Lab(v[0], v[1], v[2]), new Lab(v[3], v[4], v[5]));
			assertThat(d).as(line).isCloseTo(v[6], within(1e-4));
		}
	}

	@Test
	void isSymmetricAndZeroForTheSameColour() {
		Lab x = Lab.fromHex("#1F2A44");
		Lab y = Lab.fromHex("#C19A6B");
		assertThat(Ciede2000.deltaE(x, x)).isZero();
		assertThat(Ciede2000.deltaE(x, y)).isCloseTo(Ciede2000.deltaE(y, x), within(1e-9));
	}

}
