package com.aifashion.styling.domain.engine;

import org.junit.jupiter.api.Test;

import static com.aifashion.styling.domain.engine.EngineFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

/** C1–C12, N1, N6, N7, N8: a case that must score the rule and one that must not. */
class ColorRulesTest {

	static final String[] NAVY_DARK = { "#1C2333", "navy" };
	static final String[] BLACK_SOFT = { "#1B1B1B", "black" };

	static Candidate tee(String[] c) {
		return top("t-shirt").color(c).material("cotton").build();
	}

	static Candidate trousers(String[] c) {
		return bottom("trousers").color(c).material("cotton").build();
	}

	static Candidate shoe(String[] c) {
		return shoes("loafers").color(c).material("leather").build();
	}

	@Test
	void c1CountsChromaticFamilies() {
		assertThat(hits(tee(RED), trousers(BLUE), shoe(GREEN))).contains("C1.3");
		assertThat(hits(EngineFixtures.tee(), jeans(), sneakers())).doesNotContain("C1.3", "C1.4", "C1.5");
	}

	@Test
	void c2ToneOnToneWithALightnessStep() {
		// beige and camel are one family; L* 80 against 66
		assertThat(hits(tee(BEIGE), trousers(CAMEL), shoe(BLACK))).contains("C2");
		assertThat(hits(tee(BEIGE), trousers(NAVY), shoe(BLACK))).doesNotContain("C2");
	}

	@Test
	void c3Analogous() {
		assertThat(hits(tee(ORANGE), trousers(YELLOW), shoe(BLACK))).contains("C3.near");
		assertThat(hits(tee(RED), trousers(ORANGE), shoe(BLACK))).contains("C3.far");
		assertThat(hits(tee(RED), trousers(GREEN), shoe(BLACK))).doesNotContain("C3.near", "C3.far");
	}

	@Test
	void c4ToneInTone() {
		assertThat(hits(tee(PINK), trousers(SKY), shoe(WHITE))).contains("C4");
		assertThat(hits(tee(RED), trousers(SKY), shoe(WHITE))).doesNotContain("C4");
	}

	@Test
	void c5TopBottomLightness() {
		assertThat(hits(tee(WHITE), trousers(BLACK), shoe(BLACK))).contains("C5.high");
		assertThat(hits(tee(GREY), jeans(), shoe(BLACK))).contains("C5.mid");
		assertThat(hits(tee(NAVY_DARK), trousers(BLACK_SOFT), shoe(WHITE))).contains("C5.low");
		assertThat(hits(tee(WHITE), trousers(BLACK), shoe(BLACK))).doesNotContain("C5.low");
	}

	@Test
	void c6NearlyTheSameColourUnlessTexturesDiffer() {
		// navy and black ΔE00 9.7, ΔL* 4, both cotton
		assertThat(hits(tee(NAVY_DARK), trousers(BLACK_SOFT), shoe(WHITE))).contains("C6");
		// a cable knit against wool trousers reads as intended (FORMULAS §3)
		Candidate knit = top("cable knit sweater").color(NAVY_DARK).material("cable knit").build();
		Candidate wool = bottom("trousers").color(BLACK_SOFT).material("wool").build();
		assertThat(hits(knit, wool, shoe(WHITE))).doesNotContain("C6");
	}

	@Test
	void c7StrongColoursFarApart() {
		assertThat(hits(tee(RED), trousers(BLUE), shoe(BLACK))).contains("C7");
		assertThat(hits(tee(RED), trousers(WHITE), shoe(BLACK))).doesNotContain("C7");
	}

	@Test
	void c8VividComplementsOnlyWhenOneIsSmall() {
		assertThat(hits(tee(RED), trousers(GREEN), shoe(BLACK))).contains("C8");
		assertThat(hits(tee(RED), trousers(BLACK), shoe(GREEN))).doesNotContain("C8");
	}

	@Test
	void c9VividColoursNeedNeutralSupport() {
		assertThat(hits(tee(RED), trousers(BLUE), shoe(WHITE))).contains("C9.low");
		Candidate coat = outer("coat").color(BLACK).build();
		Candidate scarf = g(com.aifashion.wardrobe.api.GarmentCategory.ACCESSORY, "scarf").color(BLUE).build();
		assertThat(hits(coat, tee(BLACK), trousers(BLACK), shoe(RED), scarf)).contains("C9.high")
			.doesNotContain("C9.low");
	}

	@Test
	void c10OneColourNeedsTextureOrLightness() {
		assertThat(hits(tee(BLACK), trousers(BLACK), shoe(BLACK))).contains("C10.flat");
		Candidate knit = top("cable knit sweater").color(BLACK).material("cable knit").build();
		Candidate wool = bottom("trousers").color(BLACK).material("wool").build();
		assertThat(hits(knit, wool, shoe(BLACK))).contains("C10.vary").doesNotContain("C10.flat");
	}

	@Test
	void c11SameColourInTwoPlacesApart() {
		Candidate scarf = g(com.aifashion.wardrobe.api.GarmentCategory.ACCESSORY, "scarf").color(RED).build();
		assertThat(hits(tee(BLACK), trousers(BLACK), shoe(RED), scarf)).contains("C11");
		assertThat(hits(tee(RED), trousers(RED), shoe(BLACK))).doesNotContain("C11");
	}

	@Test
	void c12PatternColours() {
		Candidate stripes = top("shirt").color(NAVY).color(WHITE).pattern("stripe").build();
		assertThat(hits(stripes, trousers(WHITE), shoe(BLACK))).contains("C12.echo");
		assertThat(hits(stripes, trousers(CAMEL), shoe(CAMEL))).doesNotContain("C12.echo", "C12.clash");
		Candidate redStripes = top("shirt").color(RED).color(WHITE).pattern("stripe").build();
		Candidate check = bottom("trousers").color(GREEN).color(YELLOW).pattern("check").build();
		assertThat(hits(redStripes, check, shoe(BLACK))).contains("C12.clash");
	}

	@Test
	void n1ExactlyOneAccent() {
		assertThat(hits(tee(RED), trousers(BLACK), shoe(BLACK))).contains("N1");
		assertThat(hits(tee(RED), trousers(BLUE), shoe(BLACK))).doesNotContain("N1");
	}

	@Test
	void n6CoolNeutralWithWarmNeutral() {
		assertThat(hits(tee(NAVY), trousers(CAMEL), shoe(BLACK))).contains("N6");
		assertThat(hits(tee(NAVY), trousers(BLACK), shoe(BLACK))).doesNotContain("N6");
	}

	@Test
	void n7BaseColourWithSmallPoints() {
		Candidate dress = dress("slip dress").color(BLACK).build();
		Candidate coat = outer("trench coat").color(BEIGE).build();
		assertThat(hits(coat, dress, shoe(BLACK))).contains("N7");
		assertThat(hits(tee(WHITE), trousers(BLACK), shoe(BLACK))).doesNotContain("N7");
	}

	@Test
	void n8ShoesInTheOuterOrTrouserFamily() {
		Candidate coat = outer("coat").color(BLACK).build();
		assertThat(hits(coat, tee(WHITE), trousers(GREY), shoe(BLACK))).contains("N8.match");
		assertThat(hits(tee(WHITE), jeans(), shoe(RED))).doesNotContain("N8.match");
		Candidate shirt = top("shirt").color(WHITE).build();
		Candidate slacks = bottom("slacks").color(GREY).build();
		Candidate derby = shoes("derby").color(BLACK).material("leather").build();
		assertThat(hits(shirt, slacks, derby)).contains("N8.dark");
		assertThat(hits(EngineFixtures.tee(), jeans(), sneakers())).doesNotContain("N8.dark");
	}

}
