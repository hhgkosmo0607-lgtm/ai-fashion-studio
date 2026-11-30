package com.aifashion.styling.domain.engine;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;

import static com.aifashion.styling.domain.engine.EngineFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

/** H1–H12: an outfit that must be rejected and one that must not, per rule. */
class BansTest {

	@Test
	void h1TopBottomOrDressAndShoes() {
		assertThat(ban(ctx(), tee(), jeans())).contains("H1");
		assertThat(ban(ctx(), dress("midi dress").color(BLACK).build(), jeans(), sneakers())).contains("H1");
		assertThat(ban(ctx(), tee(), jeans(), sneakers())).isEmpty();
		assertThat(ban(ctx(), dress("midi dress").color(BLACK).build(), sneakers())).isEmpty();
	}

	@Test
	void h2OuterInTheCold() {
		Context cold = ctx(weather(4, 8, 4, 0));
		assertThat(ban(cold, tee(), jeans(), sneakers())).contains("H2");
		Candidate puffer = outer("puffer jacket").color(BLACK).warmth(Warmth.THICK).build();
		assertThat(ban(cold, puffer, tee(), jeans(), sneakers())).isEmpty();
		// 9–11 °C: a THICK fleece does the outer's job (FORMULAS §3); a known-thin tee does not
		Context cool = ctx(weather(10, 14, 4, 0));
		Candidate fleece = top("fleece pullover").color(GREY).warmth(Warmth.THICK).build();
		assertThat(ban(cool, fleece, jeans(), sneakers())).isEmpty();
		Candidate thinTee = top("t-shirt").color(WHITE).warmth(Warmth.THIN).build();
		assertThat(ban(cool, thinTee, jeans(), sneakers())).contains("H2");
	}

	@Test
	void h3NoThickOuterWhenWarm() {
		Context warm = ctx(weather(18, 23, 5, 0));
		Candidate coat = outer("wool coat").color(CAMEL).warmth(Warmth.THICK).build();
		assertThat(ban(warm, coat, tee(), jeans(), sneakers())).contains("H3");
		Candidate jacket = outer("denim jacket").color(DENIM).warmth(Warmth.MEDIUM).build();
		assertThat(ban(warm, jacket, tee(), jeans(), sneakers())).isEmpty();
		Context hot = ctx(weather(22, 27, 5, 0));
		Candidate knit = top("cable knit sweater").color(BEIGE).warmth(Warmth.THICK).build();
		assertThat(ban(hot, knit, jeans(), sneakers())).contains("H3");
	}

	@Test
	void h4ShortsShortSleevesAndLinenWhenCool() {
		Context cool = ctx(weather(10, 15, 5, 0));
		Candidate shorts = bottom("denim shorts").color(DENIM).len(6).build();
		Candidate knit = top("knit sweater").color(GREY).warmth(Warmth.THICK).build();
		assertThat(ban(cool, knit, shorts, sneakers())).contains("H4");
		// knee boots cover the legs down to 9 °C (FORMULAS §3)
		Candidate kneeBoots = shoes("knee-high boots").color(BLACK).material("leather").build();
		assertThat(ban(cool, knit, shorts, kneeBoots)).isEmpty();
		assertThat(ban(ctx(weather(5, 8, 3, 0)), outer("wool coat").color(CAMEL).build(), knit, shorts, kneeBoots))
			.contains("H4");

		Context mild = ctx(weather(14, 19, 5, 0));
		Candidate shortSleeve = top("반팔 티셔츠").color(WHITE).build();
		assertThat(ban(mild, shortSleeve, jeans(), sneakers())).contains("H4");
		assertThat(ban(mild, outer("denim jacket").color(DENIM).build(), shortSleeve, jeans(), sneakers())).isEmpty();

		Candidate linen = top("linen shirt").color(WHITE).material("linen").build();
		assertThat(ban(ctx(weather(9, 13, 4, 0)), outer("trench coat").color(BEIGE).build(), linen, jeans(), sneakers()))
			.contains("H4");
		assertThat(ban(ctx(weather(20, 26, 6, 0)), linen, jeans(), sneakers())).isEmpty();
	}

	@Test
	void h5NoSuedeInRain() {
		Candidate suede = shoes("suede loafers").color(CAMEL).material("suede").build();
		assertThat(ban(ctx(weather(18, 22, 5, 70)), tee(), jeans(), suede)).contains("H5");
		assertThat(ban(ctx(weather(18, 22, 5, 20)), tee(), jeans(), suede)).isEmpty();
	}

	@Test
	void h6SomethingToTakeOffOnABigSwing() {
		Context swing = ctx(weather(14, 25, 11, 0));
		Look bare = Look.of(List.of(tee(), jeans(), sneakers()), TABLES.midWords()).orElseThrow();
		assertThat(Bans.look(bare, swing, TABLES, true, Set.of())).isEqualTo("H6");
		// no alternative in the wardrobe: not banned
		assertThat(Bans.look(bare, swing, TABLES, false, Set.of())).isNull();
		Look layered = Look.of(List.of(outer("denim jacket").color(DENIM).build(), tee(), jeans(), sneakers()),
				TABLES.midWords()).orElseThrow();
		assertThat(Bans.look(layered, swing, TABLES, true, Set.of())).isNull();
	}

	@Test
	void h7OuterNotNarrowerThanInside() {
		Candidate hoodie = top("hoodie").color(GREY).fit(Fit.OVERSIZED).build();
		Candidate slimBlazer = outer("blazer").color(NAVY).fit(Fit.SLIM).build();
		assertThat(ban(ctx(), slimBlazer, hoodie, jeans(), sneakers())).contains("H7");
		Candidate regular = top("hoodie").color(GREY).fit(Fit.REGULAR).build();
		assertThat(ban(ctx(), outer("blazer").color(NAVY).fit(Fit.REGULAR).build(), regular, jeans(), sneakers()))
			.isEmpty();
	}

	@Test
	void h8ShirtHangingUnderABlazer() {
		Candidate blazer = outer("blazer").color(NAVY).len(5).build();
		Candidate longShirt = top("shirt").color(WHITE).len(7).untuckable().build();
		assertThat(ban(ctx(), blazer, longShirt, jeans(), sneakers())).contains("H8");
		// a tuckable shirt is worn tucked instead
		Candidate shirt = top("shirt").color(WHITE).len(7).build();
		assertThat(ban(ctx(), blazer, shirt, jeans(), sneakers())).isEmpty();
	}

	@Test
	void h9FormalityGapUnlessHighLow() {
		Candidate tank = top("tank top").color(WHITE).build();
		Candidate slacks = bottom("slacks").color(GREY).build();
		Candidate derby = shoes("derby").color(BLACK).material("leather").build();
		assertThat(ban(ctx(), tank, slacks, derby)).contains("H9");
		// tuxedo with clean white sneakers: the sneakers are the one high-low piece
		Candidate tux = outer("tuxedo").color(BLACK).build();
		Candidate tuxShirt = top("tuxedo shirt").color(WHITE).build();
		Candidate cleanSneakers = shoes("sneakers").color(WHITE).build();
		assertThat(ban(ctx(), tux, tuxShirt, slacks, cleanSneakers)).isEmpty();
		assertThat(FormalityRules.spread(Look.of(List.of(tux, tuxShirt, slacks, cleanSneakers), TABLES.midWords())
			.orElseThrow()).all()).isGreaterThanOrEqualTo(3);
	}

	@Test
	void h10FourPatterns() {
		Candidate stripes = top("shirt").color(WHITE).color(NAVY).pattern("stripe").build();
		Candidate check = bottom("trousers").color(GREY).color(BLACK).pattern("check").build();
		Candidate dots = shoes("sneakers").color(WHITE).color(RED).pattern("dot").build();
		Candidate floral = outer("jacket").color(BEIGE).color(GREEN).pattern("floral").build();
		assertThat(ban(ctx(), floral, stripes, check, dots)).contains("H10");
		assertThat(ban(ctx(), stripes, check, dots)).isEmpty();
	}

	@Test
	void h11NotTheSameOutfitWithinTwoWeeks() {
		Candidate tee = tee();
		Candidate jeans = jeans();
		Candidate sneakers = sneakers();
		Set<java.util.UUID> ids = Set.of(tee.id(), jeans.id(), sneakers.id());
		Context recent = new Context(DAY, 1, null, Occasion.DAILY, List.of(new PastOutfit(DAY.minusDays(3), ids)), 0);
		assertThat(ban(recent, tee, jeans, sneakers)).contains("H11");
		Context old = new Context(DAY, 1, null, Occasion.DAILY, List.of(new PastOutfit(DAY.minusDays(20), ids)), 0);
		assertThat(ban(old, tee, jeans, sneakers)).isEmpty();
	}

	@Test
	void h12Vetoed() {
		Candidate tee = tee();
		Candidate jeans = jeans();
		Candidate sneakers = sneakers();
		Look look = Look.of(List.of(tee, jeans, sneakers), TABLES.midWords()).orElseThrow();
		assertThat(Bans.look(look, ctx(), TABLES, false, Set.of(Set.of(tee.id(), jeans.id())))).isEqualTo("H12");
		assertThat(Bans.look(look, ctx(), TABLES, false, Set.of(Set.of(tee.id(), java.util.UUID.randomUUID()))))
			.isNull();
	}

	@Test
	void unknownValuesNeverBan() {
		// shorts whose length is only DEFAULT (unknown) are not banned in the cold
		Candidate shorts = bottom("bottoms").color(DENIM).leg(LegShape.STRAIGHT).build();
		Candidate knit = top("knit sweater").color(GREY).build();
		Candidate coat = outer("coat").color(CAMEL).build();
		assertThat(ban(ctx(weather(5, 9, 4, 0)), coat, knit, shorts, sneakers())).isEmpty();
	}

}
