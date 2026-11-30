package com.aifashion.styling.application;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.styling.application.port.StylePrefs.ColdSensitivity;
import com.aifashion.styling.application.port.StylePrefs.Prefs;
import com.aifashion.styling.domain.engine.Candidate;
import com.aifashion.styling.domain.engine.Context;
import com.aifashion.styling.domain.engine.Occasion;
import com.aifashion.styling.domain.engine.PairStats;
import com.aifashion.styling.domain.engine.ScoredOutfit;
import com.aifashion.styling.domain.engine.StyleEngine;
import com.aifashion.styling.domain.engine.Wardrobe;
import com.aifashion.styling.domain.engine.Weather;
import com.aifashion.styling.domain.traits.GarmentTraits;
import com.aifashion.wardrobe.api.GarmentCategory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** SR-11: the settings reach the engine as the cold offset, and a cold-sensitive user is dressed warmer. */
class EngineWardrobePrefsTest {

	static final StyleTables STYLE = new StyleTables();
	static final StyleEngine ENGINE = new StyleEngine(STYLE.engineTables());
	static final LocalDate DAY = LocalDate.of(2026, 12, 1);

	static Weather weather(double design) {
		return new Weather(design, design + 6, 6, 0, 0);
	}

	@Test
	void sensitivityShiftsEveryDay() {
		assertThat(EngineWardrobe.coldOffsetC(new Prefs(ColdSensitivity.COLD, false), weather(15))).isEqualTo(-3.0);
		assertThat(EngineWardrobe.coldOffsetC(new Prefs(ColdSensitivity.NORMAL, false), weather(15))).isEqualTo(0.0);
		assertThat(EngineWardrobe.coldOffsetC(new Prefs(ColdSensitivity.HEAT, false), weather(15))).isEqualTo(3.0);
		assertThat(EngineWardrobe.coldOffsetC(Prefs.DEFAULT, null)).isEqualTo(0.0);
	}

	@Test
	void thermalUnderwearCountsOnlyInWinter() {
		Prefs underwear = new Prefs(ColdSensitivity.NORMAL, true);
		assertThat(EngineWardrobe.coldOffsetC(underwear, weather(-5))).isEqualTo(2.4);
		assertThat(EngineWardrobe.coldOffsetC(underwear, weather(4))).isEqualTo(2.4);
		assertThat(EngineWardrobe.coldOffsetC(underwear, weather(4.5))).isEqualTo(0.0);
		assertThat(EngineWardrobe.coldOffsetC(underwear, weather(15))).isEqualTo(0.0);
		assertThat(EngineWardrobe.coldOffsetC(underwear, null)).isEqualTo(0.0);
		// both together: a cold-sensitive user in thermal underwear on a winter day
		assertThat(EngineWardrobe.coldOffsetC(new Prefs(ColdSensitivity.COLD, true), weather(0)))
			.isCloseTo(-0.6, within(1e-9));
	}

	@Test
	void aColdSensitiveUserIsDressedWarmerOnTheSameDay() {
		// 17 °C: a knit over the tee as it is, the coat once the day reads 3 °C colder
		Weather mild = weather(17);
		ScoredOutfit normal = best(wardrobe(), mild, Prefs.DEFAULT);
		ScoredOutfit cold = best(wardrobe(), mild, new Prefs(ColdSensitivity.COLD, false));
		assertThat(clo(cold)).isGreaterThan(clo(normal));
		assertThat(names(cold)).anyMatch(n -> n.contains("wool coat"));
		assertThat(names(normal)).noneMatch(n -> n.contains("wool coat"));
		// thermal underwear changes nothing on a day that is not winter
		assertThat(names(best(wardrobe(), mild, new Prefs(ColdSensitivity.NORMAL, true)))).isEqualTo(names(normal));
	}

	static ScoredOutfit best(Wardrobe w, Weather wx, Prefs p) {
		Context c = new Context(DAY, 1L, wx, Occasion.DAILY, List.of(), EngineWardrobe.coldOffsetC(p, wx));
		return ENGINE.best(w, c, 1).getFirst();
	}

	static List<String> names(ScoredOutfit o) {
		return o.items().stream().map(Candidate::nameKo).toList();
	}

	static double clo(ScoredOutfit o) {
		return o.items().stream().mapToDouble(i -> i.traits().clo()).sum();
	}

	static Wardrobe wardrobe() {
		return new Wardrobe(List.of(g(GarmentCategory.TOP, "흰 티셔츠", "crew neck t-shirt", "#F5F5F5", "white", "cotton"),
				g(GarmentCategory.TOP, "회색 니트", "crew-neck sweater", "#808080", "grey", "wool"),
				g(GarmentCategory.OUTER, "데님 재킷", "denim jacket", "#3B5B85", "denim blue", "denim"),
				g(GarmentCategory.OUTER, "카멜 코트", "wool coat", "#C19A6B", "camel", "wool"),
				g(GarmentCategory.BOTTOM, "청바지", "straight jeans", "#3B5B85", "denim blue", "denim"),
				g(GarmentCategory.BOTTOM, "베이지 치노", "chinos", "#D8C3A5", "beige", "cotton twill"),
				g(GarmentCategory.SHOES, "흰 스니커즈", "leather sneakers", "#F5F5F5", "white", "leather")),
				PairStats.EMPTY, Set.of());
	}

	/** A garment as EngineWardrobe builds it: the name joined with the analysed sub-type and material. */
	static Candidate g(GarmentCategory category, String nameKo, String subtype, String hex, String colorEn,
			String material) {
		GarmentAttributes a = new GarmentAttributes(category, subtype,
				List.of(new ColorSpec(colorEn, colorEn, hex, "PRIMARY")), material, "solid", null, null, List.of(),
				List.of(), List.of());
		GarmentTraits traits = GarmentTraits.of(category, a, STYLE.traitTables());
		String name = nameKo + " " + subtype + " " + material;
		return new Candidate(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), traits, name, null);
	}

}
