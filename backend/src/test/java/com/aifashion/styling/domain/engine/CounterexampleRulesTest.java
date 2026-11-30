package com.aifashion.styling.domain.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.PatternScale;
import com.aifashion.analysis.api.GarmentShape.ShoeBulk;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.wardrobe.api.GarmentCategory;

import static com.aifashion.styling.domain.engine.EngineFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

/** STYLE-RULES §3 B (B1–B10, H13–H15) and K (K1–K4), SR-3b. */
class CounterexampleRulesTest {

	private static Context at(Occasion o) {
		return new Context(DAY, 1L, null, o, List.of(), 0);
	}

	private static Candidate trousers() {
		return bottom("trousers").color(GREY).leg(LegShape.STRAIGHT).len(12).build();
	}

	private static Candidate derby() {
		return shoes("derby").color(BLACK).material("leather").build();
	}

	@Test
	void b1VividNeighboursOfLikeLightnessLoseTheAnalogousBonus() {
		// red and red-orange, both strongly coloured, lightness a few points apart
		Candidate top = top("t-shirt").color(new String[] { "#E00000", "red" }).build();
		Candidate bottom = bottom("trousers").color(new String[] { "#F03C00", "red orange" })
			.leg(LegShape.STRAIGHT).len(12).build();
		List<String> h = hits(top, bottom, sneakers());
		assertThat(h).contains("B1").doesNotContain("C3.near", "C3.far");
	}

	@Test
	void b2AnUntuckedTopOverShortsCostsAndACropDoesNot() {
		Candidate shorts = bottom("denim shorts").color(DENIM).material("denim").len(5).build();
		Candidate longTee = top("oversized t-shirt").color(WHITE).fit(Fit.OVERSIZED).len(6).untuckable().build();
		Candidate crop = top("crop top").color(WHITE).len(2).build();
		assertThat(hits(longTee, shorts, sneakers())).contains("B2");
		assertThat(hits(crop, shorts, sneakers())).doesNotContain("B2");
	}

	@Test
	void b3TwoLargePatternsOfDifferentKinds() {
		Candidate stripes = top("t-shirt").color(WHITE).pattern("stripe").scale(PatternScale.LARGE).build();
		Candidate checks = bottom("trousers").color(GREY).pattern("check").scale(PatternScale.LARGE)
			.leg(LegShape.STRAIGHT).len(12).build();
		Candidate smallChecks = bottom("trousers").color(GREY).pattern("check").scale(PatternScale.SMALL)
			.leg(LegShape.STRAIGHT).len(12).build();
		assertThat(hits(stripes, checks, sneakers())).contains("B3");
		assertThat(hits(stripes, smallChecks, sneakers())).doesNotContain("B3");
	}

	@Test
	void b4TwoBigLogosBagIncluded() {
		Candidate logoTee = top("big logo t-shirt").color(WHITE).build();
		Candidate logoBag = g(GarmentCategory.BAG, "big logo tote").color(BLACK).build();
		assertThat(hits(logoTee, jeans(), sneakers(), logoBag)).contains("B4");
		assertThat(hits(logoTee, jeans(), sneakers())).doesNotContain("B4");
	}

	@Test
	void b5AndK4ShortVolumeOuterWantsWideTrousersNotAFullSkirt() {
		Candidate shortPuffer = outer("short puffer").color(BLACK).fit(Fit.OVERSIZED).len(3).warmth(Warmth.THICK)
			.build();
		Candidate knit = top("knit").color(GREY).build();
		Candidate flare = bottom("flared skirt").color(NAVY).skirt(SkirtShape.FLARE).len(10).build();
		Candidate wide = bottom("wide trousers").color(NAVY).leg(LegShape.WIDE).len(12).build();
		Candidate boots = shoes("ankle boots").color(BLACK).build();
		assertThat(hits(shortPuffer, knit, flare, boots)).contains("B5").doesNotContain("N4");
		assertThat(hits(shortPuffer, knit, wide, boots)).contains("N4").doesNotContain("B5");

		// K4: a long padding over slim trousers
		Candidate longPadding = outer("long padding").color(BLACK).len(10).warmth(Warmth.THICK).build();
		Candidate slim = bottom("slim trousers").color(BLACK).leg(LegShape.SLIM).len(12).build();
		assertThat(hits(longPadding, knit, slim, boots)).contains("N4");
	}

	@Test
	void b6AndH13OpenShoes() {
		Candidate sandals = shoes("sandals").color(BLACK).build();
		Candidate knit = top("knit").color(GREY).build();
		Candidate coat = outer("wool coat").color(CAMEL).warmth(Warmth.MEDIUM).build();
		assertThat(ban(ctx(weather(8, 12, 4, 0)), coat, knit, trousers(), sandals)).contains("H13");
		assertThat(hits(ctx(weather(13, 18, 4, 0)), coat, knit, trousers(), sandals)).contains("B6");
		assertThat(hits(ctx(weather(20, 26, 4, 0)), tee(), trousers(), sandals)).doesNotContain("B6");
	}

	@Test
	void b7TieWithShortSleeves() {
		Candidate shirt = top("short-sleeve dress shirt").color(WHITE).build();
		Candidate tie = g(GarmentCategory.ACCESSORY, "necktie").color(NAVY).build();
		assertThat(hits(shirt, trousers(), derby(), tie)).contains("B7");
		assertThat(hits(shirt, trousers(), derby())).doesNotContain("B7");
		Candidate longShirt = top("dress shirt").color(WHITE).build();
		assertThat(hits(longShirt, trousers(), derby(), tie)).doesNotContain("B7");
	}

	@Test
	void b8FlareOrSuitTrousersWithChunkySneakers() {
		Candidate chunky = shoes("sneakers").color(WHITE).bulk(ShoeBulk.CHUNKY).build();
		Candidate flare = bottom("flare jeans").color(DENIM).material("denim").leg(LegShape.FLARE).len(11).build();
		Candidate suit = bottom("suit trousers").color(NAVY).leg(LegShape.SLIM).len(11).build();
		Candidate chinos = bottom("chinos").color(BEIGE).leg(LegShape.SLIM).len(11).build();
		assertThat(hits(tee(), flare, chunky)).contains("B8.flare");
		assertThat(hits(tee(), suit, chunky)).contains("B8.suit");
		assertThat(hits(tee(), chinos, chunky)).doesNotContain("B8.suit", "B8.flare");
		// The shoe's name says chunky when the shape does not (SR-3c): a guess still costs, as these are not bans.
		Candidate named = shoes("chunky dad sneakers").color(WHITE).build();
		assertThat(hits(tee(), suit, named)).contains("B8.suit");
		Candidate skinny = bottom("skinny jeans").color(DENIM).material("denim").leg(LegShape.SKINNY).len(11).build();
		assertThat(hits(tee(), skinny, named)).contains("S8.bad");
		assertThat(hits(tee(), skinny, shoes("loafers").color(BLACK).build())).doesNotContain("S8.bad");
	}

	@Test
	void b9ABackpackWidensTheFormalitySpreadAtHalfWeight() {
		Candidate jacket = outer("suit jacket").color(NAVY).build();
		Candidate shirt = top("dress shirt").color(WHITE).build();
		Candidate suit = bottom("suit trousers").color(GREY).leg(LegShape.SLIM).len(12).build();
		Candidate oxford = shoes("oxford").color(BLACK).material("leather").build();
		Candidate backpack = g(GarmentCategory.BAG, "nylon tech backpack").color(BLACK).material("nylon").build();
		List<String> without = hits(jacket, shirt, suit, oxford);
		List<String> with = hits(jacket, shirt, suit, oxford, backpack);
		assertThat(without).doesNotContain("F1.2", "F1.2_5");
		// navy jacket 4.25, the rest 4, backpack 1 → counted as 2.5: spread 1.75
		assertThat(with).containsAnyOf("F1.2", "F1.2_5");
		// the bag widens F1 only: it is no ban (H9 looks at the core pieces)
		assertThat(ban(ctx(), jacket, shirt, suit, oxford, backpack)).isEmpty();
	}

	@Test
	void b10BigLogoInABusinessSetting() {
		Candidate logoShirt = top("big logo shirt").color(WHITE).build();
		Candidate blazer = outer("blazer").color(NAVY).build();
		Candidate slacks = bottom("slacks").color(GREY).leg(LegShape.STRAIGHT).len(12).build();
		assertThat(hits(at(Occasion.OFFICE_BUSINESS), blazer, logoShirt, slacks, derby())).contains("B10");
		assertThat(hits(at(Occasion.DAILY), blazer, logoShirt, slacks, derby())).doesNotContain("B10");
	}

	@Test
	void h14WhiteForAWeddingGuest() {
		Candidate heels = shoes("heels").color(BEIGE).build();
		Candidate white = dress("midi dress").color(WHITE).len(10).build();
		Candidate ivory = dress("midi dress").color(new String[] { "#FFFFCB", "ivory" }).len(10).build();
		Candidate navy = dress("midi dress").color(NAVY).len(10).build();
		assertThat(ban(at(Occasion.WEDDING_GUEST), white, heels)).contains("H14");
		assertThat(ban(at(Occasion.WEDDING_GUEST), ivory, heels)).contains("H14");
		assertThat(ban(at(Occasion.WEDDING_GUEST), navy, heels)).isNotEqualTo(Optional.of("H14"));
		assertThat(ban(at(Occasion.DAILY), white, heels)).isEmpty();
	}

	@Test
	void h15FuneralColourPatternShortsSlippers() {
		Context funeral = at(Occasion.FUNERAL);
		Candidate blackShirt = top("shirt").color(BLACK).build();
		Candidate blackTrousers = bottom("trousers").color(BLACK).leg(LegShape.STRAIGHT).len(12).build();
		Candidate redBlouse = top("blouse").color(RED).pattern("floral").build();
		Candidate shorts = bottom("shorts").color(BLACK).len(6).build();
		Candidate slippers = shoes("slippers").color(BLACK).build();
		assertThat(ban(funeral, blackShirt, blackTrousers, derby())).isNotEqualTo(Optional.of("H15"));
		assertThat(ban(funeral, redBlouse, blackTrousers, derby())).contains("H15");
		assertThat(ban(funeral, blackShirt, shorts, derby())).contains("H15");
		assertThat(ban(funeral, blackShirt, blackTrousers, slippers)).contains("H15");
	}

	@Test
	void k1PaddingFormality() {
		double plain = outer("padding").color(BLACK).build().traits().formality();
		assertThat(outer("matte padding").color(BLACK).build().traits().formality()).isEqualTo(plain + 0.5);
		assertThat(outer("hoodless padding").color(BLACK).build().traits().formality()).isEqualTo(plain + 0.5);
		assertThat(outer("glossy padding").color(BLACK).build().traits().formality()).isEqualTo(plain - 0.5);
	}

	@Test
	void k2InnerDownIsAMiddleLayer() {
		for (String name : List.of("경량 패딩", "light down vest", "padded vest", "inner down")) {
			Candidate c = top(name).color(BLACK).build();
			assertThat(Kinds.mid(c, TABLES.midWords())).as(name).isTrue();
			assertThat(c.traits().clo()).as(name).isBetween(0.25, 0.35);
		}
		Candidate innerDown = top("inner down").color(BLACK).build();
		Look look = Look.of(List.of(tee(), innerDown, jeans(), sneakers()), TABLES.midWords()).orElseThrow();
		assertThat(look.mid).isSameAs(innerDown);
	}

	@Test
	void k3DeepColdAccessoriesAndGrip() {
		Context cold = ctx(weather(-8, -2, 4, 0));
		Candidate padding = outer("long padding").color(BLACK).len(10).warmth(Warmth.THICK).build();
		Candidate knit = top("knit").color(GREY).warmth(Warmth.THICK).build();
		Candidate slim = bottom("slim trousers").color(BLACK).leg(LegShape.SLIM).len(12).build();
		Candidate lugBoots = shoes("lug sole boots").color(BLACK).build();
		Candidate scarf = g(GarmentCategory.ACCESSORY, "muffler").color(GREY).build();
		Candidate beanie = g(GarmentCategory.ACCESSORY, "beanie").color(GREY).build();
		Candidate gloves = g(GarmentCategory.ACCESSORY, "gloves").color(BLACK).build();

		ScoredOutfit s = score(cold, padding, knit, slim, lugBoots, scarf, beanie, gloves).orElseThrow();
		assertThat(s.hits()).anySatisfy(h -> {
			assertThat(h.ruleId()).isEqualTo("K3.warm");
			assertThat(h.points()).isEqualTo(3.0);
		});
		assertThat(s.hits()).extracting(RuleHit::ruleId).contains("K3.grip");
		assertThat(s.items()).contains(beanie, gloves);

		// not above −5 °C
		assertThat(hits(ctx(weather(0, 5, 4, 0)), padding, knit, slim, lugBoots, scarf, beanie))
			.doesNotContain("K3.warm", "K3.grip");
	}

	@Test
	void k3BestTriesOneBeanieOrGlovesOnlyInTheDeepCold() {
		Candidate padding = outer("long padding").color(BLACK).len(10).warmth(Warmth.THICK).build();
		Candidate knit = top("knit").color(GREY).warmth(Warmth.THICK).build();
		Candidate slim = bottom("slim trousers").color(BLACK).leg(LegShape.SLIM).len(12).build();
		Candidate boots = shoes("boots").color(BLACK).build();
		Candidate beanie = g(GarmentCategory.ACCESSORY, "beanie").color(GREY).build();
		Candidate gloves = g(GarmentCategory.ACCESSORY, "gloves").color(BLACK).build();
		Wardrobe w = new Wardrobe(List.of(padding, knit, slim, boots, beanie, gloves), PairStats.EMPTY, Set.of());

		List<Candidate> cold = new ArrayList<>();
		ENGINE.best(w, ctx(weather(-8, -2, 4, 0)), 3).forEach(o -> cold.addAll(o.items()));
		assertThat(cold).containsAnyOf(beanie, gloves);
		for (ScoredOutfit o : ENGINE.best(w, ctx(weather(-8, -2, 4, 0)), 3)) {
			assertThat(o.items().stream().filter(c -> c == beanie || c == gloves).count()).isLessThanOrEqualTo(1);
		}

		List<Candidate> mild = new ArrayList<>();
		ENGINE.best(w, ctx(weather(0, 5, 4, 0)), 3).forEach(o -> mild.addAll(o.items()));
		assertThat(mild).isNotEmpty().doesNotContain(beanie, gloves);
	}

}
