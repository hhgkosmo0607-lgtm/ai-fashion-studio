package com.aifashion.styling.domain.engine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.PatternScale;

import static com.aifashion.styling.domain.engine.EngineFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

/** F1–F5, N2 and T1–T8: a case that must score the rule and one that must not. */
class FormalityTextileRulesTest {

	static Candidate slacks() {
		return bottom("slacks").color(GREY).build();
	}

	static Candidate plainSneakers() {
		return shoes("sneakers").color(WHITE).build();
	}

	@Test
	void f1FormalitySpread() {
		// lead correction 2: a spread up to 1.5 costs nothing (white tee + tailored trousers + sneakers is a HIGH formula)
		Candidate trousers = bottom("trousers").color(GREY).build();
		assertThat(hits(tee(), trousers, sneakers())).doesNotContain("F1.1_5", "F1.2", "F1.2_5");
		assertThat(points(tee(), slacks(), sneakers())).containsEntry("F1.2", -4.0);
		assertThat(points(top("hoodie").color(GREY).build(), slacks(), sneakers())).containsEntry("F1.2_5", -8.0);
		assertThat(hits(tee(), jeans(), sneakers())).doesNotContain("F1.1_5", "F1.2", "F1.2_5", "F1.highlow");
	}

	@Test
	void fleeceLiningKeepsFormality() {
		// lead correction 3: a fleece lining only warms; fleece lowers formality as the fabric of a top or outer
		double plain = bottom("slacks").material("wool").build().traits().formality();
		assertThat(bottom("slacks").material("fleece-lined wool").build().traits().formality()).isEqualTo(plain);
		assertThat(bottom("slacks").material("brushed-lined (fleece)").build().traits().formality()).isEqualTo(plain);
		double tee = top("pullover").material("cotton").build().traits().formality();
		assertThat(top("pullover").material("fleece").build().traits().formality()).isEqualTo(tee - 1);
	}

	private static Map<String, Double> points(Candidate... items) {
		Map<String, Double> m = new HashMap<>();
		score(ctx(), items).orElseThrow().hits().forEach(h -> m.put(h.ruleId(), h.points()));
		return m;
	}

	@Test
	void f1HighLowPiece() {
		// suit and shirt with clean white sneakers: the sneakers are the one exception (+2)
		Candidate blazer = outer("blazer").color(NAVY).build();
		Candidate shirt = top("shirt").color(WHITE).build();
		assertThat(hits(blazer, shirt, slacks(), plainSneakers())).contains("F1.highlow")
			.doesNotContain("F1.2", "F1.2_5");
		// Chunky dad sneakers are not the clean piece (H9a, F-BAD-19), even when only the name says chunky: they are
		// not left out, so the spread costs.
		Candidate dad = shoes("chunky dad sneakers").color(WHITE).build();
		assertThat(hits(blazer, shirt, slacks(), dad)).contains("F1.2_5");
	}

	@Test
	void f2OccasionRange() {
		Context office = new Context(DAY, 1, null, Occasion.OFFICE_BUSINESS, List.of(), 0);
		assertThat(hits(office, tee(), jeans(), sneakers())).contains("F2");
		assertThat(hits(tee(), jeans(), sneakers())).doesNotContain("F2");
		// over-dressing for lounging costs 0.6 of under-dressing by the same gap
		ScoredOutfit under = score(office, tee(), jeans(), sneakers()).orElseThrow();
		double underPoints = under.hits().stream().filter(h -> h.ruleId().equals("F2")).findFirst().orElseThrow()
			.points();
		assertThat(underPoints).isNegative();
	}

	@Test
	void f3JacketAndTrousers() {
		Candidate blazer = outer("blazer").color(NAVY).build();
		Candidate shirt = top("shirt").color(WHITE).build();
		assertThat(hits(blazer, shirt, jeans(), sneakers())).contains("F3.1");
		Candidate tweed = outer("tweed blazer").color(BROWNISH).material("tweed").build();
		assertThat(hits(tweed, shirt, jeans(), sneakers())).doesNotContain("F3.1", "F3.2");
		Candidate shorts = bottom("track pants").color(BLACK).build();
		assertThat(hits(blazer, shirt, shorts, plainSneakers())).containsAnyOf("F3.1", "F3.2");
	}

	static final String[] BROWNISH = { "#6B4F3A", "brown" };

	@Test
	void f4HoodieUnderAJacket() {
		Candidate blazer = outer("blazer").color(NAVY).build();
		Candidate loud = top("hoodie").color(RED).fit(Fit.OVERSIZED).pattern("graphic").build();
		assertThat(hits(blazer, loud, jeans(), sneakers())).contains("F4");
		Candidate plain = top("hoodie").color(GREY).fit(Fit.SLIM).build();
		assertThat(hits(blazer, plain, jeans(), sneakers())).doesNotContain("F4");
	}

	@Test
	void f5StylesMixed() {
		Candidate classic = top("shirt").color(WHITE).style("classic").build();
		Candidate sporty = bottom("track pants").color(BLACK).style("sporty").build();
		assertThat(hits(classic, sporty, sneakers())).contains("F5");
		Candidate minimal = top("t-shirt").color(WHITE).style("minimal").build();
		assertThat(hits(minimal, jeans(), sneakers())).doesNotContain("F5");
	}

	@Test
	void n2SoftWithRough() {
		Candidate silk = top("blouse").color(WHITE).material("silk").build();
		assertThat(hits(silk, jeans(), sneakers())).contains("N2");
		Candidate chinos = bottom("chinos").color(BEIGE).material("cotton").build();
		Candidate loafers = shoes("loafers").color(BLACK).build();
		assertThat(hits(tee(), chinos, loafers)).doesNotContain("N2");
	}

	@Test
	void t1SummerWithWinterFabric() {
		Candidate linen = top("shirt").color(WHITE).material("linen").build();
		Candidate tweed = bottom("trousers").color(GREY).material("tweed").build();
		assertThat(hits(linen, tweed, sneakers())).contains("T1");
		Candidate blend = top("linen blend shirt").color(WHITE).material("linen blend").build();
		assertThat(hits(blend, tweed, sneakers())).contains("T1.blend").doesNotContain("T1");
		Candidate wool = bottom("trousers").color(GREY).material("wool").build();
		assertThat(hits(tee(), wool, sneakers())).doesNotContain("T1", "T1.blend");
		// Flannel is winter-only (SR-3c), so a linen shirt over flannel trousers is T1 as well.
		Candidate flannel = bottom("flannel trousers").color(GREY).material("flannel").build();
		assertThat(hits(linen, flannel, sneakers())).contains("T1");
	}

	@Test
	void t2FabricWeightGap() {
		Candidate chiffon = top("blouse").color(WHITE).material("chiffon").build();
		Candidate flannel = bottom("trousers").color(GREY).material("flannel").build();
		assertThat(hits(chiffon, flannel, sneakers())).contains("T2");
		assertThat(hits(tee(), jeans(), sneakers())).doesNotContain("T2");
	}

	@Test
	void t3Textures() {
		Candidate cable = top("cable knit sweater").color(GREY).material("cable knit").build();
		assertThat(hits(cable, jeans(), sneakers())).contains("T3");
		Candidate blackCable = top("cable knit sweater").color(BLACK).material("cable knit").build();
		Candidate blackWool = bottom("trousers").color(BLACK).material("wool").build();
		assertThat(hits(blackCable, blackWool, sneakers())).contains("T3.tone");
		Candidate blackTee = top("t-shirt").color(BLACK).material("cotton").build();
		Candidate blackCotton = bottom("trousers").color(BLACK).material("cotton").build();
		assertThat(hits(blackTee, blackCotton, sneakers())).contains("T3.flat").doesNotContain("T3", "T3.tone");
	}

	@Test
	void t4ThreePatterns() {
		Candidate stripes = top("shirt").color(WHITE).color(NAVY).pattern("stripe").build();
		Candidate check = bottom("trousers").color(GREY).color(NAVY).pattern("check").build();
		Candidate dots = shoes("sneakers").color(WHITE).color(NAVY).pattern("dot").build();
		assertThat(hits(stripes, check, dots)).contains("T4");
		assertThat(hits(stripes, check, sneakers())).doesNotContain("T4");
	}

	@Test
	void t5SamePatternNeedsDifferentScale() {
		Candidate a = top("shirt").color(WHITE).color(NAVY).pattern("stripe").scale(PatternScale.MEDIUM).build();
		Candidate same = bottom("trousers").color(NAVY).color(WHITE).pattern("stripe").scale(PatternScale.MEDIUM)
			.build();
		Candidate near = bottom("trousers").color(NAVY).color(WHITE).pattern("stripe").scale(PatternScale.SMALL)
			.build();
		Candidate far = bottom("trousers").color(NAVY).color(WHITE).pattern("stripe").scale(PatternScale.MICRO)
			.build();
		assertThat(hits(a, same, sneakers())).contains("T5.same");
		assertThat(hits(a, near, sneakers())).contains("T5.near");
		assertThat(hits(a, far, sneakers())).contains("T5.far").doesNotContain("T5.same", "T5.near");
	}

	@Test
	void t6OneLoudPattern() {
		Candidate graphic = top("t-shirt").color(WHITE).color(BLACK).pattern("graphic").build();
		Candidate camo = bottom("cargo pants").color(OLIVE).color(BLACK).pattern("camo").build();
		assertThat(hits(graphic, camo, sneakers())).contains("T6");
		assertThat(hits(graphic, jeans(), sneakers())).doesNotContain("T6");
	}

	static final String[] OLIVE = { "#556B2F", "olive" };

	@Test
	void t7DenimOnDenim() {
		Candidate light = outer("light wash denim jacket").color(SKY).material("denim").build();
		Candidate mid = bottom("mid wash jeans").color(DENIM).material("denim").build();
		Candidate dark = bottom("dark wash jeans").color(NAVY).material("denim").build();
		assertThat(hits(light, tee(), mid, sneakers())).contains("T7.near");
		assertThat(hits(light, tee(), dark, sneakers())).contains("T7.light").doesNotContain("T7.near");
	}

	@Test
	void t8OneShinyPiece() {
		Candidate satin = top("blouse").color(WHITE).material("satin").build();
		Candidate metallic = bottom("skirt").color(GREY).material("metallic").build();
		assertThat(hits(satin, metallic, sneakers())).contains("T8");
		assertThat(hits(satin, jeans(), sneakers())).doesNotContain("T8");
	}

}
