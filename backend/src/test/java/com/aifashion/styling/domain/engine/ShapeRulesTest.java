package com.aifashion.styling.domain.engine;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.Rise;
import com.aifashion.analysis.api.GarmentShape.ShoeBulk;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;

import static com.aifashion.styling.domain.engine.EngineFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

/** S1–S11, N4, N5, N10: a case that must score the rule and one that must not. */
class ShapeRulesTest {

	static Candidate sweater(Fit fit, int len) {
		return top("knit sweater").color(GREY).fit(fit).len(len).build();
	}

	static Candidate trousers(LegShape leg, int len) {
		return bottom("trousers").color(BLACK).leg(leg).len(len).build();
	}

	static Candidate loafers() {
		return shoes("loafers").color(BLACK).material("leather").bulk(ShoeBulk.SLEEK).build();
	}

	static Candidate cropTop() {
		return top("crop top").color(WHITE).len(2).build();
	}

	@Test
	void s1VolumeContrast() {
		assertThat(hits(sweater(Fit.OVERSIZED, 4), trousers(LegShape.SKINNY, 12), loafers())).contains("S1");
		assertThat(hits(sweater(Fit.REGULAR, 4), trousers(LegShape.STRAIGHT, 12), loafers())).doesNotContain("S1");
	}

	@Test
	void s2OversizedBothNeedsAReason() {
		assertThat(hits(sweater(Fit.OVERSIZED, 4), trousers(LegShape.WIDE, 12), loafers())).contains("S2.bad");
		Candidate street = top("knit sweater").color(GREY).fit(Fit.OVERSIZED).len(4).style("street").build();
		assertThat(hits(street, trousers(LegShape.WIDE, 12), loafers())).contains("S2.ok").doesNotContain("S2.bad");
	}

	@Test
	void s3WideBottomsWantAShortTop() {
		assertThat(hits(cropTop(), trousers(LegShape.WIDE, 12), loafers())).contains("S3.good");
		Candidate longSweater = top("long sweater").color(GREY).fit(Fit.OVERSIZED).len(6).build();
		assertThat(hits(longSweater, trousers(LegShape.WIDE, 12), loafers())).contains("S3.bad")
			.doesNotContain("S3.good");
	}

	@Test
	void s4Thirds() {
		assertThat(hits(cropTop(), trousers(LegShape.STRAIGHT, 12), loafers())).contains("S4.good");
		assertThat(hits(sweater(Fit.REGULAR, 5), trousers(LegShape.STRAIGHT, 12), loafers())).contains("S4.bad")
			.doesNotContain("S4.good");
		// a hip-length tee halves the body untucked; tucked at the front it lands on a third
		Candidate tee = top("t-shirt").color(WHITE).len(4).build();
		assertThat(hits(tee, trousers(LegShape.STRAIGHT, 12), loafers())).contains("S4.tuck").doesNotContain("S4.bad");
	}

	@Test
	void s4OpenFrontLayerDoesNotSplit() {
		// lead correction 4: a hip-length blazer is open, so the crop top inside sets the split (a third)
		Candidate blazer = outer("blazer").color(NAVY).len(5).build();
		assertThat(hits(blazer, cropTop(), trousers(LegShape.STRAIGHT, 12), loafers())).contains("S4.good")
			.doesNotContain("S4.bad");
		// a closed coat of the same length halves the body at its own hem
		Candidate coat = outer("wool coat").color(CAMEL).len(5).build();
		assertThat(hits(coat, cropTop(), trousers(LegShape.STRAIGHT, 12), loafers())).contains("S4.bad");
		// a cardigan is open too
		Candidate cardigan = top("cardigan").color(GREY).len(5).build();
		assertThat(hits(cardigan, cropTop(), trousers(LegShape.STRAIGHT, 12), loafers())).contains("S4.good")
			.doesNotContain("S4.bad");
		// under an open layer, a top whose hem is not known gives no split: S4 scores 0
		Candidate tee = top("t-shirt").color(WHITE).untuckable().build();
		assertThat(hits(blazer, tee, trousers(LegShape.STRAIGHT, 12), loafers())).doesNotContain("S4.good", "S4.bad",
				"S4.tuck");
	}

	@Test
	void s5ShortTopLongBottom() {
		assertThat(hits(cropTop(), trousers(LegShape.STRAIGHT, 12), loafers())).contains("S5");
		assertThat(hits(sweater(Fit.REGULAR, 5), trousers(LegShape.STRAIGHT, 12), loafers())).doesNotContain("S5");
	}

	@Test
	void s6InnerNotBelowOuter() {
		Candidate bomber = outer("bomber jacket").color(BLACK).len(4).build();
		Candidate longSweater = top("long sweater").color(GREY).len(6).build();
		assertThat(hits(bomber, longSweater, trousers(LegShape.STRAIGHT, 12), loafers())).contains("S6");
		Candidate coat = outer("coat").color(CAMEL).len(8).build();
		assertThat(hits(coat, sweater(Fit.REGULAR, 4), trousers(LegShape.STRAIGHT, 12), loafers()))
			.doesNotContain("S6");
	}

	@Test
	void s7ThinOverThick() {
		Candidate shell = outer("windbreaker").color(BLACK).warmth(Warmth.THIN).build();
		Candidate knit = top("cable knit sweater").color(GREY).warmth(Warmth.THICK).build();
		assertThat(hits(shell, knit, trousers(LegShape.STRAIGHT, 12), loafers())).contains("S7");
		Candidate coat = outer("coat").color(CAMEL).warmth(Warmth.THICK).build();
		Candidate shirt = top("shirt").color(WHITE).warmth(Warmth.THIN).build();
		assertThat(hits(coat, shirt, trousers(LegShape.STRAIGHT, 12), loafers())).doesNotContain("S7");
	}

	@Test
	void s8TrouserWidthAndShoes() {
		Candidate chunky = shoes("trainers").color(WHITE).bulk(ShoeBulk.CHUNKY).build();
		assertThat(hits(tee(), trousers(LegShape.WIDE, 12), chunky)).contains("S8.good");
		assertThat(hits(tee(), trousers(LegShape.SKINNY, 12), chunky)).contains("S8.bad").doesNotContain("S8.good");
		assertThat(hits(tee(), trousers(LegShape.SKINNY, 12), loafers())).doesNotContain("S8.bad");
	}

	@Test
	void s9CropAndRise() {
		Candidate high = bottom("trousers").color(BLACK).leg(LegShape.STRAIGHT).len(12).rise(Rise.HIGH).build();
		Candidate low = bottom("trousers").color(BLACK).leg(LegShape.STRAIGHT).len(12).rise(Rise.LOW).build();
		assertThat(hits(cropTop(), high, loafers())).contains("S9.good");
		assertThat(hits(cropTop(), low, loafers())).contains("S9.bad");
		Candidate y2k = top("crop top").name("y2k crop top").color(WHITE).len(2).build();
		assertThat(hits(y2k, low, loafers())).doesNotContain("S9.bad");
	}

	@Test
	void s10CoatOverASkirt() {
		Candidate skirt = bottom("midi skirt").color(BLACK).skirt(SkirtShape.A_LINE).len(10).build();
		assertThat(hits(outer("coat").color(CAMEL).len(11).build(), tee(), skirt, loafers())).contains("S10.good");
		assertThat(hits(outer("coat").color(CAMEL).len(9).build(), tee(), skirt, loafers())).contains("S10.bad")
			.doesNotContain("S10.good");
	}

	@Test
	void s11SilhouetteLetter() {
		Candidate slimTee = top("t-shirt").color(WHITE).fit(Fit.SLIM).style("minimal").build();
		assertThat(hits(slimTee, trousers(LegShape.SLIM, 12), loafers())).contains("S11.good");
		// open relaxed outer over a slim tee, skinny legs: upper 1.5, lower 0 is no letter
		Candidate open = outer("jacket").color(BLACK).fit(Fit.RELAXED).open(true).build();
		Candidate tee = top("t-shirt").color(WHITE).fit(Fit.SLIM).build();
		assertThat(hits(open, tee, trousers(LegShape.SKINNY, 12), loafers())).contains("S11.bad");
		assertThat(hits(slimTee, trousers(LegShape.SLIM, 12), loafers())).doesNotContain("S11.bad");
	}

	@Test
	void n4OuterLengthAgainstTrouserWidth() {
		Candidate shortPuffer = outer("bomber jacket").color(BLACK).fit(Fit.OVERSIZED).len(3).build();
		assertThat(hits(shortPuffer, tee(), trousers(LegShape.WIDE, 12), loafers())).contains("N4");
		Candidate longCoat = outer("coat").color(CAMEL).fit(Fit.RELAXED).len(9).build();
		assertThat(hits(longCoat, tee(), trousers(LegShape.SLIM, 12), loafers())).contains("N4");
		assertThat(hits(longCoat, tee(), trousers(LegShape.WIDE, 12), loafers())).doesNotContain("N4");
	}

	@Test
	void n5ThickUnderThick() {
		Candidate puffer = outer("puffer jacket").color(BLACK).warmth(Warmth.THICK).build();
		Candidate knit = top("cable knit sweater").color(GREY).warmth(Warmth.THICK).build();
		assertThat(hits(puffer, knit, trousers(LegShape.STRAIGHT, 12), loafers())).contains("N5");
		Candidate thin = top("t-shirt").color(WHITE).warmth(Warmth.THIN).build();
		assertThat(hits(puffer, thin, trousers(LegShape.STRAIGHT, 12), loafers())).doesNotContain("N5");
	}

	@Test
	void n10ShirtUnderAKnit() {
		Candidate knit = top("knit sweater").color(GREY).build();
		Candidate shirt = top("oxford shirt").color(WHITE).build();
		// sneakers: loafers alone would make the outfit classic, where a peeking shirt earns nothing
		assertThat(hits(knit, shirt, trousers(LegShape.STRAIGHT, 12), sneakers())).contains("N10");
		Candidate classic = top("oxford shirt").color(WHITE).style("classic").build();
		assertThat(hits(knit, classic, trousers(LegShape.STRAIGHT, 12), sneakers())).doesNotContain("N10");
	}

}
