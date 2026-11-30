package com.aifashion.styling.domain.engine;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.aifashion.analysis.api.GarmentShape.LegShape;
import com.aifashion.analysis.api.GarmentShape.SkirtShape;
import com.aifashion.analysis.api.GarmentShape.Warmth;
import com.aifashion.analysis.api.GarmentShape.Waterproof;
import com.aifashion.analysis.api.GarmentShape.Fit;
import com.aifashion.wardrobe.api.GarmentCategory;

import static com.aifashion.styling.domain.engine.EngineFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

/** W2–W6, N9, N11 and P1–P5: a case that must score the rule and one that must not. */
class WeatherHistoryRulesTest {

	static Context w(double design, double max, double swing, int rain) {
		return ctx(weather(design, max, swing, rain));
	}

	@Test
	void w2CloAgainstTarget() {
		// 20 °C wants 0.65 clo; a tee and jeans are about 0.5
		assertThat(hits(w(20, 24, 4, 0), tee(), jeans(), sneakers())).contains("W2");
		assertThat(hits(w(25, 29, 4, 0), tee(), jeans(), sneakers())).doesNotContain("W2");
		assertThat(score(w(20, 24, 4, 0), tee(), jeans(), sneakers()).orElseThrow().dimensions())
			.containsKey(Dimension.WEATHER);
		assertThat(score(ctx(), tee(), jeans(), sneakers()).orElseThrow().dimensions())
			.doesNotContainKey(Dimension.WEATHER);
	}

	@Test
	void w3LightOuterWhenCool() {
		assertThat(hits(w(14, 19, 4, 0), tee(), jeans(), sneakers())).contains("W3");
		Candidate jacket = outer("denim jacket").color(DENIM).build();
		assertThat(hits(w(14, 19, 4, 0), jacket, tee(), jeans(), sneakers())).doesNotContain("W3");
	}

	@Test
	void w4LayersOnSwingingDays() {
		Candidate jacket = outer("denim jacket").color(DENIM).build();
		assertThat(hits(w(18, 26, 8, 0), jacket, tee(), jeans(), sneakers())).contains("W4.swing");
		assertThat(hits(w(18, 26, 8, 0), tee(), jeans(), sneakers())).doesNotContain("W4.swing");
		Candidate shirt = top("shirt").color(WHITE).warmth(Warmth.THIN).build();
		Candidate cardigan = top("cardigan").color(GREY).warmth(Warmth.MEDIUM).build();
		assertThat(hits(w(10, 19, 9, 0), jacket, cardigan, shirt, jeans(), sneakers())).contains("W4.layers");
		assertThat(hits(w(10, 19, 9, 0), jacket, shirt, jeans(), sneakers())).doesNotContain("W4.layers");
	}

	@Test
	void w5Rain() {
		Candidate canvas = shoes("canvas sneakers").color(WHITE).material("canvas").build();
		assertThat(hits(w(18, 22, 5, 70), tee(), jeans(), canvas)).contains("W5.canvas");
		assertThat(hits(w(18, 22, 5, 10), tee(), jeans(), canvas)).doesNotContain("W5.canvas");
		Candidate suede = shoes("suede loafers").color(CAMEL).material("suede").build();
		assertThat(hits(w(18, 22, 5, 40), tee(), jeans(), suede)).contains("W5.suede");
		Candidate velvet = shoes("slippers").color(WHITE).material("velvet").build();
		assertThat(hits(w(18, 22, 5, 70), tee(), jeans(), velvet)).contains("W5.light");
		assertThat(hits(w(18, 22, 5, 70), tee(), jeans(), sneakers())).doesNotContain("W5.light", "W5.canvas");

		Candidate wide = bottom("wide trousers").color(BLACK).leg(LegShape.WIDE).len(12).build();
		Candidate tapered = bottom("trousers").color(BLACK).leg(LegShape.TAPERED).len(11).build();
		assertThat(hits(w(18, 22, 5, 70), tee(), wide, sneakers())).contains("W5.long");
		assertThat(hits(w(18, 22, 5, 70), tee(), tapered, sneakers())).contains("W5.crop").doesNotContain("W5.long");

		Candidate silk = top("blouse").color(WHITE).material("silk").build();
		assertThat(hits(w(18, 22, 5, 70), silk, jeans(), sneakers())).contains("W5.fabric");
		assertThat(hits(w(18, 22, 5, 70), tee(), jeans(), sneakers())).doesNotContain("W5.fabric");

		Candidate shell = outer("rain jacket").color(NAVY).waterproof(Waterproof.WATERPROOF).build();
		assertThat(hits(w(15, 19, 5, 70), shell, tee(), jeans(), sneakers())).contains("W5.shell");
		assertThat(hits(w(15, 19, 5, 70), outer("wool coat").color(CAMEL).build(), tee(), jeans(), sneakers()))
			.doesNotContain("W5.shell");
		// 30–59% counts half
		double likely = points(w(18, 22, 5, 70), "W5.long", wide);
		double possible = points(w(18, 22, 5, 40), "W5.long", wide);
		assertThat(possible).isEqualTo(likely * 0.5);
	}

	private static double points(Context c, String rule, Candidate bottom) {
		return score(c, tee(), bottom, sneakers()).orElseThrow().hits().stream().filter(h -> h.ruleId().equals(rule))
			.findFirst().orElseThrow().points();
	}

	@Test
	void w6ScarfInTheCold() {
		Candidate puffer = outer("puffer jacket").color(BLACK).warmth(Warmth.THICK).build();
		Candidate knit = top("knit sweater").color(GREY).build();
		Candidate scarf = g(GarmentCategory.ACCESSORY, "wool scarf").color(CAMEL).build();
		assertThat(hits(w(2, 6, 4, 0), puffer, knit, jeans(), sneakers(), scarf)).contains("W6");
		assertThat(hits(w(2, 6, 4, 0), puffer, knit, jeans(), sneakers())).doesNotContain("W6");
	}

	@Test
	void n9BootsAndHemsInRain() {
		Candidate trench = outer("trench coat").color(BEIGE).build();
		Candidate knit = top("knit sweater").color(GREY).build();
		Candidate mini = bottom("mini skirt").color(BLACK).skirt(SkirtShape.A_LINE).len(6).build();
		Candidate kneeBoots = shoes("knee-high boots").color(BLACK).material("leather").build();
		assertThat(hits(w(12, 15, 4, 70), trench, knit, mini, kneeBoots)).contains("N9");
		Candidate ankle = shoes("ankle boots").color(BLACK).material("leather").build();
		Candidate cropped = bottom("trousers").color(BLACK).leg(LegShape.STRAIGHT).len(11).build();
		assertThat(hits(w(12, 15, 4, 70), trench, knit, cropped, ankle)).contains("N9");
		assertThat(hits(w(12, 15, 4, 70), trench, knit, cropped, sneakers())).doesNotContain("N9");
	}

	@Test
	void n11Heat() {
		Candidate loose = top("t-shirt").color(WHITE).fit(Fit.RELAXED).build();
		assertThat(hits(w(26, 31, 5, 0), loose, jeans(), sneakers())).contains("N11.denim", "N11.loose");
		Candidate shorts = bottom("cotton shorts").color(BEIGE).material("cotton").len(6).build();
		assertThat(hits(w(26, 31, 5, 0), tee(), shorts, sneakers())).doesNotContain("N11.denim", "N11.loose");
		assertThat(hits(w(20, 25, 5, 0), loose, jeans(), sneakers())).doesNotContain("N11.denim", "N11.loose");
	}

	@Test
	void p1p2LikesAndWears() {
		Candidate liked = top("t-shirt").color(WHITE).history(new History(null, 0, 5, 0)).build();
		Candidate disliked = top("t-shirt").color(WHITE).history(new History(null, 0, 0, 5)).build();
		Candidate worn = top("t-shirt").color(WHITE).history(new History(null, 6, 0, 0)).build();
		double l = pref(liked);
		double d = pref(disliked);
		assertThat(l).isGreaterThan(pref(tee()));
		assertThat(d).isLessThan(pref(tee()));
		assertThat(pref(worn)).isGreaterThan(pref(tee())).isLessThan(l);
	}

	private static double pref(Candidate top) {
		return score(ctx(), top, jeans(), sneakers()).orElseThrow().dimensions().get(Dimension.PREFERENCE);
	}

	@Test
	void p3RecentlyWorn() {
		Candidate yesterday = top("t-shirt").color(WHITE).history(new History(DAY.minusDays(1), 3, 0, 0)).build();
		assertThat(hits(yesterday, jeans(), sneakers())).contains("P3.recent");
		Candidate weekAgo = top("t-shirt").color(WHITE).history(new History(DAY.minusDays(5), 3, 0, 0)).build();
		assertThat(hits(weekAgo, jeans(), sneakers())).contains("P3.decay").doesNotContain("P3.recent");
		assertThat(hits(tee(), jeans(), sneakers())).doesNotContain("P3.recent", "P3.decay");
	}

	@Test
	void p4LongUnworn() {
		Candidate forgotten = top("t-shirt").color(WHITE).history(new History(DAY.minusDays(40), 3, 0, 0)).build();
		assertThat(hits(forgotten, jeans(), sneakers())).contains("P4");
		Candidate recent = top("t-shirt").color(WHITE).history(new History(DAY.minusDays(4), 3, 0, 0)).build();
		ScoredOutfit s = score(ctx(), recent, jeans(), sneakers()).orElseThrow();
		ScoredOutfit f = score(ctx(), forgotten, jeans(), sneakers()).orElseThrow();
		assertThat(f.score()).isGreaterThan(s.score());
	}

	@Test
	void p5SameTopAndBottomThisWeek() {
		Candidate tee = tee();
		Candidate jeans = jeans();
		Candidate other = shoes("loafers").color(BLACK).build();
		Context week = new Context(DAY, 1, null, Occasion.DAILY,
				List.of(new PastOutfit(DAY.minusDays(4), Set.of(tee.id(), jeans.id(), other.id()))), 0);
		assertThat(hits(week, tee, jeans, sneakers())).contains("P5");
		Context older = new Context(DAY, 1, null, Occasion.DAILY,
				List.of(new PastOutfit(DAY.minusDays(9), Set.of(tee.id(), jeans.id(), other.id()))), 0);
		assertThat(hits(older, tee, jeans, sneakers())).doesNotContain("P5");
	}

}
