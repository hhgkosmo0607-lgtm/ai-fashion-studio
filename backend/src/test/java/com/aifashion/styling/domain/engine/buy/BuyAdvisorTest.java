package com.aifashion.styling.domain.engine.buy;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.styling.application.StyleTables;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.engine.Candidate;
import com.aifashion.styling.domain.engine.Context;
import com.aifashion.styling.domain.engine.Occasion;
import com.aifashion.styling.domain.engine.PairStats;
import com.aifashion.styling.domain.engine.ScoredOutfit;
import com.aifashion.styling.domain.engine.StyleEngine;
import com.aifashion.styling.domain.engine.Wardrobe;
import com.aifashion.styling.domain.traits.GarmentTraits;
import com.aifashion.wardrobe.api.GarmentCategory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** SR-6: the buy pick by ΔN, the good outfits a candidate adds, with the real tables and templates. */
class BuyAdvisorTest {

	static final StyleTables STYLE = new StyleTables();
	static final BuyAdvisor ADVISOR = new BuyAdvisor(new StyleEngine(STYLE.engineTables()), STYLE.engineTables());
	static final Context CTX = new Context(LocalDate.of(2026, 12, 1), 1L, null, Occasion.DAILY, List.of(), 0);

	static List<BuyCandidate> templates() {
		return STYLE.buyTemplates().stream().map(t -> t.candidate(STYLE.traitTables())).toList();
	}

	/** Four tops, one bottom, one pair of shoes: the bottoms are what is missing. */
	static List<Candidate> topHeavy() {
		return List.of(g(GarmentCategory.TOP, "흰 티셔츠", "crew neck t-shirt", "#F5F5F5", "white", "cotton"),
				g(GarmentCategory.TOP, "회색 니트", "crew-neck sweater", "#808080", "grey", "wool"),
				g(GarmentCategory.TOP, "네이비 셔츠", "oxford shirt", "#1F2A44", "navy", "cotton"),
				g(GarmentCategory.TOP, "하늘색 셔츠", "button-down shirt", "#A6C8F4", "light blue", "cotton"),
				g(GarmentCategory.BOTTOM, "베이지 치노", "chinos", "#D8C3A5", "beige", "cotton twill"),
				g(GarmentCategory.SHOES, "흰 스니커즈", "leather sneakers", "#F5F5F5", "white", "leather"));
	}

	@Test
	void aBottomAddsMoreToATopHeavyWardrobeThanATop() {
		Wardrobe w = wardrobe(topHeavy());
		List<BuyAdvisor.Value> values = ADVISOR.values(ADVISOR.notOwned(templates(), w), w, CTX);
		double bottoms = best(values, Slot.BOTTOM);
		double tops = best(values, Slot.TOP);
		assertThat(bottoms).isGreaterThanOrEqualTo(3.0);
		assertThat(bottoms).isGreaterThan(tops);
	}

	@Test
	void aTemplateIsLeftOutWhenIOwnOneLikeIt() {
		List<Candidate> items = new ArrayList<>(topHeavy());
		items.add(g(GarmentCategory.BOTTOM, "블랙 슬랙스", "slacks", "#1A1A1A", "black", "wool"));
		Wardrobe w = wardrobe(items);
		List<String> names = ADVISOR.notOwned(templates(), w).stream().map(c -> c.garment().nameKo()).toList();
		assertThat(names).noneMatch(n -> n.startsWith("블랙 슬랙스"));
		assertThat(names).anyMatch(n -> n.startsWith("중청 일자 청바지"));
		// the beige chinos of the wardrobe rule out the beige chino template, not the navy one
		assertThat(names).noneMatch(n -> n.startsWith("베이지 치노"));
		assertThat(names).anyMatch(n -> n.startsWith("네이비 치노"));
	}

	@Test
	void aWishlistGarmentThatPassesComesBeforeTheTemplates() {
		Wardrobe w = wardrobe(topHeavy());
		BuyCandidate wish = wish(g(GarmentCategory.BOTTOM, "그레이 와이드 팬츠", "wide trousers", "#7A7A7A", "grey", "wool"),
				"wide trousers");
		List<BuyCandidate> candidates = new ArrayList<>(List.of(wish));
		candidates.addAll(ADVISOR.notOwned(templates(), w));
		BuyAdvisor.Value wishValue = ADVISOR.value(wish, w, CTX);
		assertThat(wishValue.gain()).isGreaterThanOrEqualTo(3.0);

		BuyAdvisor.Pick pick = ADVISOR.pick(candidates, w, CTX).orElseThrow();
		assertThat(pick.candidate()).isEqualTo(wish);
	}

	@Test
	void withoutAWishlistTheTemplateThatAddsMostIsPicked() {
		Wardrobe w = wardrobe(topHeavy());
		List<BuyCandidate> candidates = ADVISOR.notOwned(templates(), w);
		BuyAdvisor.Pick pick = ADVISOR.pick(candidates, w, CTX).orElseThrow();
		double most = ADVISOR.values(candidates, w, CTX).stream().mapToDouble(BuyAdvisor.Value::gain).max().orElseThrow();
		assertThat(pick.candidate().wishlist()).isFalse();
		assertThat(pick.gain()).isEqualTo(most);

		// two different good outfits, both holding the pick, the rest the user's own clothes
		assertThat(pick.looks()).hasSize(2);
		assertThat(pick.looks().get(0).items()).isNotEqualTo(pick.looks().get(1).items());
		for (ScoredOutfit look : pick.looks()) {
			assertThat(look.items()).contains(pick.candidate().garment());
			assertThat(look.items()).filteredOn(c -> c != pick.candidate().garment())
				.allSatisfy(c -> assertThat(w.items()).contains(c));
			assertThat(look.score()).isGreaterThanOrEqualTo(STYLE.engineTables().w("theta"));
		}
	}

	@Test
	void underThreeNewOutfitsNothingIsPicked() {
		// one of each: any one new garment makes at most a single new outfit (two with an outer)
		Wardrobe w = wardrobe(List.of(g(GarmentCategory.TOP, "흰 티셔츠", "crew neck t-shirt", "#F5F5F5", "white", "cotton"),
				g(GarmentCategory.BOTTOM, "베이지 치노", "chinos", "#D8C3A5", "beige", "cotton twill"),
				g(GarmentCategory.SHOES, "흰 스니커즈", "leather sneakers", "#F5F5F5", "white", "leather")));
		List<BuyCandidate> candidates = ADVISOR.notOwned(templates(), w);
		assertThat(ADVISOR.values(candidates, w, CTX)).allSatisfy(v -> assertThat(v.gain()).isLessThan(3.0));
		assertThat(ADVISOR.pick(candidates, w, CTX)).isEmpty();
	}

	@Test
	void anOutfitIAlreadyWearWithANearTwinCountsAFifth() {
		Wardrobe w = wardrobe(topHeavy());
		// beige chinos on the wishlist, a shade off the owned ones: every outfit is one the user can already wear
		BuyCandidate twin = wish(g(GarmentCategory.BOTTOM, "베이지 치노 2", "slim chinos", "#D2BC9C", "beige", "cotton twill"),
				"slim chinos");
		BuyAdvisor.Value v = ADVISOR.value(twin, w, CTX);
		assertThat(v.good()).isNotEmpty();
		assertThat(v.gain()).isLessThan(v.good().size());
		assertThat(ADVISOR.pick(List.of(twin), w, CTX)).isEmpty();
	}

	@Test
	void fiftyGarmentsAndEveryTemplateInUnderThreeSeconds() {
		String[][] colors = { { "#F5F5F5", "white" }, { "#111111", "black" }, { "#808080", "grey" },
				{ "#1F2A44", "navy" }, { "#D8C3A5", "beige" }, { "#3B5B85", "denim blue" }, { "#C19A6B", "camel" } };
		String[] tops = { "crew neck t-shirt", "oxford shirt", "crew-neck sweater", "hoodie", "polo shirt" };
		String[] bottoms = { "straight jeans", "chinos", "trousers", "wide jeans", "pleated skirt" };
		String[] shoes = { "leather sneakers", "penny loafers", "chelsea boots" };
		String[] outers = { "blazer", "trench coat", "wool coat" };
		List<Candidate> items = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			String[] c = colors[i % colors.length];
			items.add(g(GarmentCategory.TOP, "상의 " + i, tops[i % tops.length], c[0], c[1], "cotton"));
		}
		for (int i = 0; i < 16; i++) {
			String[] c = colors[(i + 3) % colors.length];
			items.add(g(GarmentCategory.BOTTOM, "하의 " + i, bottoms[i % bottoms.length], c[0], c[1], "cotton"));
		}
		for (int i = 0; i < 9; i++) {
			String[] c = colors[(i + 1) % colors.length];
			items.add(g(GarmentCategory.SHOES, "신발 " + i, shoes[i % shoes.length], c[0], c[1], "leather"));
		}
		for (int i = 0; i < 9; i++) {
			String[] c = colors[(i + 5) % colors.length];
			items.add(g(GarmentCategory.OUTER, "아우터 " + i, outers[i % outers.length], c[0], c[1], "wool"));
		}
		Wardrobe w = wardrobe(items);
		ADVISOR.pick(templates(), w, CTX); // warm up
		long started = System.nanoTime();
		Optional<BuyAdvisor.Pick> pick = ADVISOR.pick(ADVISOR.notOwned(templates(), w), w, CTX);
		long ms = (System.nanoTime() - started) / 1_000_000;
		assertThat(ms).isLessThan(3000);
		assertThat(pick).isPresent();
	}

	private static double best(List<BuyAdvisor.Value> values, Slot slot) {
		return values.stream()
			.filter(v -> v.candidate().garment().traits().slot() == slot)
			.mapToDouble(BuyAdvisor.Value::gain)
			.max()
			.orElse(0);
	}

	private static Wardrobe wardrobe(List<Candidate> items) {
		return new Wardrobe(items, PairStats.EMPTY, Set.of());
	}

	private static BuyCandidate wish(Candidate c, String subtype) {
		return new BuyCandidate(c, BuyCandidate.kindWord(subtype), true, 0);
	}

	/** A garment as EngineWardrobe builds it: the name joined with the analysed sub-type and material. */
	static Candidate g(GarmentCategory category, String nameKo, String subtype, String hex, String colorEn,
			String material) {
		GarmentAttributes a = new GarmentAttributes(category, subtype, List.of(new ColorSpec(colorEn, colorEn, hex, "PRIMARY")),
				material, "solid", null, null, List.of(), List.of(), List.of());
		GarmentTraits traits = GarmentTraits.of(category, a, STYLE.traitTables());
		String name = nameKo + " " + subtype + " " + material;
		return new Candidate(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), traits, name, null);
	}

}
