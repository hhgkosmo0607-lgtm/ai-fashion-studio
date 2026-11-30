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
 * SR-4: the morning look is made by the rule engine without the AI, and the AI steps in only when the engine has
 * nothing or the setting asks for it. Each nested class sets a property of its own, so it gets its own context and
 * database: the wardrobes of the cases do not mix.
 */
@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-test-storage",
		"app.work-dir=${java.io.tmpdir}/aifs-test-work" })
@Import({ TestcontainersConfiguration.class, ClosetTodayEngineTest.Fakes.class })
class ClosetTodayEngineTest {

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

	@Autowired
	Fakes.Forecast forecast;

	@Test
	void theMorningLookIsMadeByTheRulesFromMyOwnClothes() throws Exception {
		Set<UUID> mine = fullWardrobe();
		UUID wish = garment("카멜 니트", OwnershipStatus.WISHLIST,
				attrs(GarmentCategory.TOP, "crewneck sweater", "카멜", "camel", "#B5835A", "wool"));
		// a warm day: shirts and trousers without a jacket (the test wardrobe has none)
		forecast.weather = new WeatherForecast.DayWeather(21.0, 28.0, 21.0, 29.0, 10, 0, 1);
		LocalDate day = LocalDate.of(2031, 6, 10);

		ClosetSetView today = make(day);
		assertThat(calls).isEmpty();
		assertThat(today.status()).isEqualTo("READY");
		assertThat(today.looks()).hasSize(3);
		assertThat(today.looks()).extracting(ClosetSetView.ClosetLookView::position).containsExactly(1, 2, 3);
		assertThat(today.notice()).isNull();
		for (var look : today.looks()) {
			assertThat(look.group()).isEqualTo("OWNED");
			assertThat(look.why()).isNotBlank();
			assertThat(look.titleKo()).contains(" · ");
			assertThat(look.items()).allSatisfy(i -> {
				assertThat(i.owned()).isTrue();
				assertThat(mine).contains(i.garmentId());
			});
			assertThat(look.items()).noneMatch(i -> wish.equals(i.garmentId()));
		}

		// "이거 입음" on look 2: tomorrow's looks do not repeat it, and the AI is still not asked
		closet.worn(today.id(), 2);
		Set<UUID> worn = ids(today.looks().get(1));
		ClosetSetView tomorrow = make(day.plusDays(1));
		assertThat(calls).isEmpty();
		assertThat(tomorrow.looks()).isNotEmpty();
		assertThat(tomorrow.looks()).extracting(ClosetTodayEngineTest::ids).doesNotContain(worn);
	}

	@Nested
	@TestPropertySource(properties = "app.closet.today-engine=AI")
	class WithTheAiSetting {

		@Test
		void theAiMakesTheMorningAsBefore() throws Exception {
			fullWardrobe();
			ClosetSetView today = make(LocalDate.of(2031, 6, 3));
			assertThat(calls).hasSize(1);
			assertThat(calls.getFirst().kind()).isEqualTo(ClosetSet.Kind.TODAY);
			assertThat(today.looks()).extracting(ClosetSetView.ClosetLookView::titleKo).containsExactly("AI 룩");
		}

	}

	@Nested
	// the default spelled out: only so this case gets a database of its own, without the clothes of the others
	@TestPropertySource(properties = "app.closet.today-engine=RULES")
	class WithTooFewClothes {

		@Test
		void theAiStepsInWhenTheEngineHasNothing() throws Exception {
			// enough for the AI (two tops, two bottoms) but no shoes: the engine cannot make a single outfit
			garment("화이트 셔츠", OwnershipStatus.OWNED,
					attrs(GarmentCategory.TOP, "oxford shirt", "화이트", "white", "#F4F4F0", "cotton"));
			garment("그레이 티셔츠", OwnershipStatus.OWNED,
					attrs(GarmentCategory.TOP, "crew neck t-shirt", "그레이", "grey", "#8C8C8C", "cotton jersey"));
			garment("베이지 치노", OwnershipStatus.OWNED,
					attrs(GarmentCategory.BOTTOM, "chinos", "베이지", "beige", "#C8B58E", "cotton twill"));
			garment("인디고 청바지", OwnershipStatus.OWNED,
					attrs(GarmentCategory.BOTTOM, "straight jeans", "인디고", "indigo", "#2E3B55", "denim"));
			ClosetSetView today = make(LocalDate.of(2031, 7, 3));
			assertThat(calls).hasSize(1);
			assertThat(today.status()).isEqualTo("READY");
			assertThat(today.looks()).extracting(ClosetSetView.ClosetLookView::titleKo).containsExactly("AI 룩");
		}

	}

	/** Three tops, three bottoms, two pairs of shoes, all owned and analysed. */
	private Set<UUID> fullWardrobe() throws Exception {
		Set<UUID> ids = new HashSet<>();
		ids.add(garment("화이트 옥스퍼드 셔츠", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "oxford shirt", "화이트", "white", "#F4F4F0", "cotton")));
		ids.add(garment("그레이 티셔츠", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "crew neck t-shirt", "그레이", "grey", "#8C8C8C", "cotton jersey")));
		ids.add(garment("네이비 스트라이프 셔츠", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "button-down shirt", "네이비", "navy", "#1F2A44", "cotton")));
		ids.add(garment("베이지 치노", OwnershipStatus.OWNED,
				attrs(GarmentCategory.BOTTOM, "chinos", "베이지", "beige", "#C8B58E", "cotton twill")));
		ids.add(garment("인디고 청바지", OwnershipStatus.OWNED,
				attrs(GarmentCategory.BOTTOM, "straight jeans", "인디고", "indigo", "#2E3B55", "denim")));
		ids.add(garment("차콜 슬랙스", OwnershipStatus.OWNED,
				attrs(GarmentCategory.BOTTOM, "trousers", "차콜", "charcoal", "#3A3A3A", "wool")));
		ids.add(garment("화이트 스니커즈", OwnershipStatus.OWNED,
				attrs(GarmentCategory.SHOES, "leather sneakers", "화이트", "white", "#F5F5F5", "leather")));
		ids.add(garment("브라운 로퍼", OwnershipStatus.OWNED,
				attrs(GarmentCategory.SHOES, "penny loafers", "브라운", "brown", "#5A3A22", "leather")));
		return ids;
	}

	private ClosetSetView make(LocalDate day) {
		calls.clear();
		var started = closet.ensureDaily(ClosetSet.Kind.TODAY, day).orElseThrow();
		run(started.jobId());
		return closet.find(started.id());
	}

	static Set<UUID> ids(ClosetSetView.ClosetLookView look) {
		Set<UUID> ids = new HashSet<>();
		look.items().forEach(i -> ids.add(i.garmentId()));
		return ids;
	}

	static GarmentAttributes attrs(GarmentCategory category, String subtype, String colorKo, String colorEn, String hex,
			String material) {
		return new GarmentAttributes(category, subtype, List.of(new ColorSpec(colorKo, colorEn, hex, "PRIMARY")), material,
				"solid", "regular", "regular", List.of(), List.of(), List.of());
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

		/** The forecast for any day, or null for none. */
		static class Forecast {
			volatile WeatherForecast.DayWeather weather;
		}

		@Bean
		Deque<GarmentAttributes> analyses() {
			return new ConcurrentLinkedDeque<>();
		}

		@Bean
		List<ClosetSuggester.Request> calls() {
			return new CopyOnWriteArrayList<>();
		}

		@Bean
		Forecast forecast() {
			return new Forecast();
		}

		/** Each upload is analysed as the attributes the test queued for it. */
		@Bean
		@Primary
		GarmentAnalyzer fakeAnalyzer(Deque<GarmentAttributes> analyses) {
			return image -> new GarmentAnalyzer.Result(analyses.poll(), new Detection(null, List.of(), "", 0.9, null), "{}",
					"fake", "fake", "t", null);
		}

		@Bean
		@Primary
		WeatherForecast fakeWeather(Forecast forecast) {
			return day -> java.util.Optional.ofNullable(forecast.weather);
		}

		/** The AI answers one look of the first top and bottom it is given. */
		@Bean
		@Primary
		ClosetSuggester fakeClosetSuggester(List<ClosetSuggester.Request> calls) {
			return request -> {
				calls.add(request);
				var entries = request.wardrobe().entries();
				UUID top = entries.stream().filter(e -> e.slot() == Slot.TOP && e.owned()).findFirst().orElseThrow().id();
				UUID bottom = entries.stream().filter(e -> e.slot() == Slot.BOTTOM && e.owned()).findFirst().orElseThrow().id();
				return new ClosetSuggester.Result(new ArrayList<>(List.of(new ClosetLook(ClosetLook.Group.OWNED, 1, "AI 룩", "이유",
						"", List.of(), List.of(OutfitItem.wardrobe(Slot.TOP, top, false), OutfitItem.wardrobe(Slot.BOTTOM, bottom, false)),
						null))), null);
			};
		}

	}

}
