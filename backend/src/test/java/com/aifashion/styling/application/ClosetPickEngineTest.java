package com.aifashion.styling.application;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.imageio.ImageIO;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.analysis.api.AnalysisView;
import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.application.AnalysisService;
import com.aifashion.analysis.application.port.GarmentAnalyzer;
import com.aifashion.analysis.domain.Detection;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.jobs.application.JobWorker;
import com.aifashion.styling.api.ClosetSetView;
import com.aifashion.styling.application.port.ClosetSuggester;
import com.aifashion.styling.application.port.WeatherForecast;
import com.aifashion.styling.domain.ClosetLook;
import com.aifashion.styling.domain.ClosetSet;
import com.aifashion.styling.domain.OutfitItem;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.SuggestedItem;
import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.OwnershipStatus;
import com.aifashion.wardrobe.application.WardrobeService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SR-6: the midday pick is made by the rule engine without the AI: a wishlist garment first, else a template garment,
 * when it adds three good outfits; the AI steps in only when none does or the setting asks for it. Each nested class
 * sets properties of its own, so it gets its own context and database: the wardrobes of the cases do not mix.
 */
@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-test-storage",
		"app.work-dir=${java.io.tmpdir}/aifs-test-work" })
@Import({ TestcontainersConfiguration.class, ClosetPickEngineTest.Fakes.class })
class ClosetPickEngineTest {

	@Autowired
	WardrobeService wardrobe;

	@Autowired
	AnalysisService analysis;

	@Autowired
	ClosetService closet;

	@Autowired
	JobWorker worker;

	@Autowired
	Jobs jobs;

	@Autowired
	Deque<GarmentAttributes> analyses;

	@Autowired
	List<ClosetSuggester.Request> calls;

	@Test
	void aTemplateGarmentIsPickedByTheRulesWithoutTheAi() throws Exception {
		Set<UUID> mine = topHeavy();
		ClosetSetView pick = make(LocalDate.of(2031, 4, 10));

		assertThat(calls).isEmpty();
		assertThat(pick.status()).isEqualTo("READY");
		assertThat(pick.looks()).hasSize(2);
		assertThat(pick.looks()).extracting(ClosetSetView.ClosetLookView::position).containsExactly(1, 2);
		assertThat(pick.picks()).hasSize(1);
		ClosetSetView.ClosetItemView item = pick.picks().getFirst().item();
		assertThat(item.garmentId()).isNull();
		assertThat(item.descriptionKo()).isNotBlank();
		assertThat(item.hex()).matches("#[0-9A-F]{6}");
		assertThat(pick.picks().getFirst().looks()).containsExactly(1, 2);
		for (var look : pick.looks()) {
			assertThat(look.group()).isEqualTo("BUY");
			assertThat(look.why()).isNotBlank();
			assertThat(look.withThis()).matches("이게 있으면 좋은 코디 \\d+개가 새로 생겨요");
			assertThat(look.titleKo()).contains(item.descriptionKo());
			assertThat(look.items()).filteredOn(i -> i.garmentId() == null).containsExactly(item);
			assertThat(look.items()).filteredOn(i -> i.garmentId() != null).allSatisfy(i -> {
				assertThat(i.owned()).isTrue();
				assertThat(mine).contains(i.garmentId());
			});
		}

		// [사고 싶은 옷에 넣기] works on the template pick as on the AI's
		var kept = closet.keepPick(pick.id(), 0);
		assertThat(kept.ownership()).isEqualTo(OwnershipStatus.WISHLIST);
		assertThat(kept.category()).isEqualTo(ClosetService.category(Slot.valueOf(item.slot())));
		assertThat(kept.displayName()).isEqualTo(item.descriptionKo());
	}

	@Nested
	@TestPropertySource(properties = "app.closet.pick-engine=RULES")
	class WithAWishlistGarment {

		@Test
		void theWishlistGarmentComesBeforeTheTemplates() throws Exception {
			topHeavy();
			UUID wish = garment("그레이 와이드 팬츠", OwnershipStatus.WISHLIST,
					attrs(GarmentCategory.BOTTOM, "wide trousers", "그레이", "grey", "#7A7A7A", "wool"));
			ClosetSetView pick = make(LocalDate.of(2031, 4, 11));

			assertThat(calls).isEmpty();
			assertThat(pick.looks()).hasSize(2);
			assertThat(pick.picks()).hasSize(1);
			assertThat(pick.picks().getFirst().item().garmentId()).isEqualTo(wish);
			assertThat(pick.picks().getFirst().item().owned()).isFalse();
			for (var look : pick.looks()) {
				assertThat(look.group()).isEqualTo("BUY");
				assertThat(look.items()).anyMatch(i -> wish.equals(i.garmentId()));
				assertThat(look.items()).noneMatch(i -> i.garmentId() == null);
			}
		}

	}

	@Nested
	// the default spelled out, and a key of its own, only so this case gets a database without the others' clothes
	@TestPropertySource(properties = { "app.closet.pick-engine=RULES", "test.case=too-few" })
	class WithTooFewClothes {

		@Test
		void theAiStepsInWhenNoCandidateAddsThreeOutfits() throws Exception {
			// one of each for the engine: no single new garment makes three new outfits
			garment("화이트 셔츠", OwnershipStatus.OWNED,
					attrs(GarmentCategory.TOP, "oxford shirt", "화이트", "white", "#F4F4F0", "cotton"));
			garment("베이지 치노", OwnershipStatus.OWNED,
					attrs(GarmentCategory.BOTTOM, "chinos", "베이지", "beige", "#C8B58E", "cotton twill"));
			garment("화이트 스니커즈", OwnershipStatus.OWNED,
					attrs(GarmentCategory.SHOES, "leather sneakers", "화이트", "white", "#F5F5F5", "leather"));
			unanalysed("그레이 티셔츠", GarmentCategory.TOP, "#8C8C8C");
			unanalysed("인디고 청바지", GarmentCategory.BOTTOM, "#2E3B55");
			ClosetSetView pick = make(LocalDate.of(2031, 4, 12));
			assertThat(calls).hasSize(1);
			assertThat(calls.getFirst().kind()).isEqualTo(ClosetSet.Kind.PICK);
			assertThat(pick.looks()).extracting(ClosetSetView.ClosetLookView::titleKo).containsExactly("AI 룩");
		}

	}

	@Nested
	@TestPropertySource(properties = "app.closet.pick-engine=AI")
	class WithTheAiSetting {

		@Test
		void theAiPicksAsBefore() throws Exception {
			topHeavy();
			ClosetSetView pick = make(LocalDate.of(2031, 4, 13));
			assertThat(calls).hasSize(1);
			assertThat(calls.getFirst().kind()).isEqualTo(ClosetSet.Kind.PICK);
			assertThat(pick.looks()).extracting(ClosetSetView.ClosetLookView::titleKo).containsExactly("AI 룩");
		}

	}

	/** Four tops, one bottom, one pair of shoes, all owned and analysed: the bottoms are what is missing. */
	private Set<UUID> topHeavy() throws Exception {
		Set<UUID> ids = new HashSet<>();
		ids.add(garment("화이트 티셔츠", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "crew neck t-shirt", "화이트", "white", "#F5F5F5", "cotton jersey")));
		ids.add(garment("그레이 니트", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "crew-neck sweater", "그레이", "grey", "#808080", "wool")));
		ids.add(garment("네이비 셔츠", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "oxford shirt", "네이비", "navy", "#1F2A44", "cotton")));
		ids.add(garment("하늘색 셔츠", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "button-down shirt", "라이트 블루", "light blue", "#A6C8F4", "cotton")));
		ids.add(garment("베이지 치노", OwnershipStatus.OWNED,
				attrs(GarmentCategory.BOTTOM, "chinos", "베이지", "beige", "#D8C3A5", "cotton twill")));
		ids.add(garment("화이트 스니커즈", OwnershipStatus.OWNED,
				attrs(GarmentCategory.SHOES, "leather sneakers", "화이트", "white", "#F5F5F5", "leather")));
		unanalysed("차콜 슬랙스", GarmentCategory.BOTTOM, "#3A3A3A");
		return ids;
	}

	private ClosetSetView make(LocalDate day) {
		calls.clear();
		var started = closet.ensureDaily(ClosetSet.Kind.PICK, day).orElseThrow();
		run(started.jobId());
		return closet.find(started.id());
	}

	static GarmentAttributes attrs(GarmentCategory category, String subtype, String colorKo, String colorEn, String hex,
			String material) {
		return new GarmentAttributes(category, subtype, List.of(new ColorSpec(colorKo, colorEn, hex, "PRIMARY")), material,
				"solid", "regular", "regular", List.of(), List.of(), List.of());
	}

	/**
	 * An owned garment with a category but no analysis: the daily set counts it (it needs two tops and two bottoms
	 * to start), the engine leaves it out.
	 */
	private void unanalysed(String name, GarmentCategory category, String hex) {
		var g = wardrobe.addDescribed(name, category, hex, null);
		wardrobe.update(g.id(), null, OwnershipStatus.OWNED, null);
	}

	private UUID garment(String name, OwnershipStatus ownership, GarmentAttributes attributes) throws Exception {
		analyses.add(attributes);
		var upload = (WardrobeService.UploadResult.Created) wardrobe.upload(jpeg(), name, ownership, null);
		UUID id = upload.garment().id();
		AnalysisView pending = null;
		for (int i = 0; i < 100 && pending == null; i++) {
			pending = analysis.latest(id).orElse(null);
			Thread.sleep(50);
		}
		run(pending.jobId());
		analysis.confirm(analysis.latest(id).orElseThrow().id(), null);
		return id;
	}

	private void run(UUID jobId) {
		for (int i = 0; i < 40 && jobs.find(jobId).orElseThrow().status() == JobStatus.QUEUED; i++) {
			worker.runOnce();
		}
	}

	private static byte[] jpeg() throws Exception {
		var img = new BufferedImage(200, 300, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setColor(new Color((int) (Math.random() * 0xFFFFFF)));
		g.fillRect(0, 0, 200, 300);
		g.dispose();
		var out = new ByteArrayOutputStream();
		ImageIO.write(img, "jpg", out);
		return out.toByteArray();
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Fakes {

		@Bean
		Deque<GarmentAttributes> analyses() {
			return new ConcurrentLinkedDeque<>();
		}

		@Bean
		List<ClosetSuggester.Request> calls() {
			return new CopyOnWriteArrayList<>();
		}

		/** Each upload is analysed as the attributes the test queued for it. */
		@Bean
		@Primary
		GarmentAnalyzer fakeAnalyzer(Deque<GarmentAttributes> analyses) {
			return image -> new GarmentAnalyzer.Result(analyses.poll(), new Detection(null, List.of(), "", 0.9, null), "{}",
					"fake", "fake", "t", null);
		}

		/** No forecast: the engine then judges without its weather rules. */
		@Bean
		@Primary
		WeatherForecast fakeWeather() {
			return day -> java.util.Optional.empty();
		}

		/** The AI answers one buy look: the first owned top with a described bottom. */
		@Bean
		@Primary
		ClosetSuggester fakeClosetSuggester(List<ClosetSuggester.Request> calls) {
			return request -> {
				calls.add(request);
				UUID top = request.wardrobe().entries().stream().filter(e -> e.slot() == Slot.TOP && e.owned())
					.findFirst().orElseThrow().id();
				var bottom = new SuggestedItem("블랙 슬랙스", "black slacks", "블랙", "#1C1C1C", null);
				return new ClosetSuggester.Result(new ArrayList<>(List.of(new ClosetLook(ClosetLook.Group.BUY, 1, "AI 룩",
						"이유", "", List.of(), List.of(OutfitItem.wardrobe(Slot.TOP, top, false),
								OutfitItem.suggested(Slot.BOTTOM, bottom)), null))), null);
			};
		}

	}

}
