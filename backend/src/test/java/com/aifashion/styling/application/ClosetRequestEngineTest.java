package com.aifashion.styling.application;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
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
import com.aifashion.styling.domain.engine.Occasion;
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
 * SR-7: "코디 짜기" with no notes or only an occasion is made by the rule engine without the AI: three looks of the
 * user's clothes (with the chosen garment), then "이걸 사면" looks of different candidates. Each nested class sets
 * properties of its own, so it gets its own context and database: the wardrobes of the cases do not mix.
 */
@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-test-storage",
		"app.work-dir=${java.io.tmpdir}/aifs-test-work" })
@Import({ TestcontainersConfiguration.class, ClosetRequestEngineTest.Fakes.class })
class ClosetRequestEngineTest {

	/** The shared wardrobe of the outer class's tests, made once for its context. */
	static Set<UUID> mine;

	static UUID navyShirt;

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

	/** Not a @BeforeEach: that would also run for the nested classes, whose wardrobes are their own. */
	private void shared() throws Exception {
		if (mine == null) {
			mine = basic();
		}
	}

	@Test
	void noNotesNoAnchorIsMadeByTheRules() throws Exception {
		shared();
		ClosetSetView set = request(null, null);

		assertThat(calls).isEmpty();
		assertThat(set.status()).isEqualTo("READY");
		List<ClosetSetView.ClosetLookView> owned = group(set, "OWNED");
		List<ClosetSetView.ClosetLookView> buy = group(set, "BUY");
		assertThat(owned).hasSize(3);
		assertThat(owned).allSatisfy(l -> {
			assertThat(l.why()).isNotBlank();
			assertThat(l.items()).allSatisfy(i -> {
				assertThat(i.owned()).isTrue();
				assertThat(mine).contains(i.garmentId());
			});
		});
		assertThat(buy).hasSizeBetween(1, 3);
		Set<String> newItems = new HashSet<>();
		for (var look : buy) {
			assertThat(look.withThis()).matches("이게 있으면 좋은 코디 \\d+개가 새로 생겨요");
			int gain = Integer.parseInt(look.withThis().replaceAll("\\D", ""));
			assertThat(gain).isGreaterThanOrEqualTo(3);
			var fresh = look.items().stream().filter(i -> i.garmentId() == null || !mine.contains(i.garmentId())).toList();
			assertThat(fresh).hasSize(1);
			newItems.add(fresh.getFirst().descriptionKo() + fresh.getFirst().garmentId());
		}
		// different candidates, one per buy look
		assertThat(newItems).hasSize(buy.size());
		assertThat(set.looks()).extracting(ClosetSetView.ClosetLookView::position)
			.containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(1, set.looks().size()).boxed().toList());
		assertThat(set.picks()).isNotEmpty();
	}

	@Test
	void anOwnedAnchorIsInEveryOwnedLook() throws Exception {
		shared();
		ClosetSetView set = request(navyShirt, null);

		assertThat(calls).isEmpty();
		List<ClosetSetView.ClosetLookView> owned = group(set, "OWNED");
		assertThat(owned).hasSize(3);
		assertThat(owned).allSatisfy(l -> assertThat(l.items()).anyMatch(i -> navyShirt.equals(i.garmentId())));
		assertThat(group(set, "BUY")).allSatisfy(l -> assertThat(l.items()).anyMatch(i -> navyShirt.equals(i.garmentId())));
	}

	@Test
	void anOccasionWordIsReadByTheRules() throws Exception {
		shared();
		ClosetSetView set = request(null, "출근룩");
		assertThat(calls).isEmpty();
		assertThat(group(set, "OWNED")).isNotEmpty();
	}

	@Test
	void otherNotesGoToTheAi() throws Exception {
		shared();
		ClosetSetView set = request(null, "좀 더 화사하게");
		assertThat(calls).hasSize(1);
		assertThat(calls.getFirst().userNotes()).isEqualTo("좀 더 화사하게");
		assertThat(set.looks()).extracting(ClosetSetView.ClosetLookView::titleKo).containsExactly("AI 룩");
	}

	@Test
	void theNotesAreReadAsAnOccasionOnlyWhenNothingElseIsLeft() {
		assertThat(ClosetRules.occasion(null)).contains(Occasion.DAILY);
		assertThat(ClosetRules.occasion("  ")).contains(Occasion.DAILY);
		assertThat(ClosetRules.occasion("출근룩")).contains(Occasion.OFFICE_BC);
		assertThat(ClosetRules.occasion("하객 코디")).contains(Occasion.WEDDING_GUEST);
		assertThat(ClosetRules.occasion("결혼식 갈 때!")).contains(Occasion.WEDDING_GUEST);
		assertThat(ClosetRules.occasion("Office")).contains(Occasion.OFFICE_BC);
		assertThat(ClosetRules.occasion("운동용")).contains(Occasion.LOUNGE);
		// several: the first one in the notes
		assertThat(ClosetRules.occasion("주말 데이트")).contains(Occasion.WEEKEND);
		assertThat(ClosetRules.occasion("데이트, 주말")).contains(Occasion.DATE);
		assertThat(ClosetRules.occasion("좀 더 화사하게")).isEmpty();
		assertThat(ClosetRules.occasion("출근룩인데 밝은 색으로")).isEmpty();
	}

	@Nested
	@TestPropertySource(properties = "test.case=wishlist-anchor")
	class WithAWishlistAnchor {

		@Test
		void theWishlistAnchorIsOnlyInTheBuyLooksAndLeadsThem() throws Exception {
			Set<UUID> own = basic();
			UUID wish = garment("그레이 와이드 팬츠", OwnershipStatus.WISHLIST,
					attrs(GarmentCategory.BOTTOM, "wide trousers", "그레이", "grey", "#7A7A7A", "wool"));
			ClosetSetView set = request(wish, null);

			assertThat(calls).isEmpty();
			List<ClosetSetView.ClosetLookView> owned = group(set, "OWNED");
			assertThat(owned).hasSize(3);
			assertThat(owned).allSatisfy(l -> assertThat(l.items()).allSatisfy(i -> assertThat(own).contains(i.garmentId())));
			List<ClosetSetView.ClosetLookView> buy = group(set, "BUY");
			assertThat(buy).isNotEmpty();
			assertThat(buy.getFirst().items()).anyMatch(i -> wish.equals(i.garmentId()));
			assertThat(buy.getFirst().items()).filteredOn(i -> !wish.equals(i.garmentId()))
				.allSatisfy(i -> assertThat(own).contains(i.garmentId()));
			assertThat(buy).allSatisfy(l -> assertThat(l.items()).anyMatch(i -> wish.equals(i.garmentId())));
		}

	}

	@Nested
	@TestPropertySource(properties = "test.case=too-few")
	class WithNoOwnedLook {

		@Test
		void theAiMakesTheWholeSet() throws Exception {
			// no shoes: the engine makes no outfit, so the AI makes both groups
			garment("화이트 셔츠", OwnershipStatus.OWNED,
					attrs(GarmentCategory.TOP, "oxford shirt", "화이트", "white", "#F4F4F0", "cotton"));
			garment("네이비 니트", OwnershipStatus.OWNED,
					attrs(GarmentCategory.TOP, "crew-neck sweater", "네이비", "navy", "#1F2A44", "wool"));
			garment("베이지 치노", OwnershipStatus.OWNED,
					attrs(GarmentCategory.BOTTOM, "chinos", "베이지", "beige", "#C8B58E", "cotton twill"));
			garment("인디고 청바지", OwnershipStatus.OWNED,
					attrs(GarmentCategory.BOTTOM, "straight jeans", "인디고", "indigo", "#2E3B55", "denim"));
			ClosetSetView set = request(null, null);
			assertThat(calls).hasSize(1);
			assertThat(calls.getFirst().kind()).isEqualTo(ClosetSet.Kind.ON_REQUEST);
			assertThat(set.looks()).extracting(ClosetSetView.ClosetLookView::titleKo).containsExactly("AI 룩");
		}

	}

	/** Five tops, four bottoms, two pairs of shoes and a coat, all owned and analysed. */
	private Set<UUID> basic() throws Exception {
		Set<UUID> ids = new HashSet<>();
		ids.add(garment("화이트 티셔츠", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "crew neck t-shirt", "화이트", "white", "#F5F5F5", "cotton jersey")));
		ids.add(garment("그레이 니트", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "crew-neck sweater", "그레이", "grey", "#808080", "wool")));
		UUID navy = garment("네이비 셔츠", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "oxford shirt", "네이비", "navy", "#1F2A44", "cotton"));
		ids.add(navy);
		ids.add(garment("하늘색 셔츠", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "button-down shirt", "라이트 블루", "light blue", "#A6C8F4", "cotton")));
		ids.add(garment("베이지 치노", OwnershipStatus.OWNED,
				attrs(GarmentCategory.BOTTOM, "chinos", "베이지", "beige", "#D8C3A5", "cotton twill")));
		ids.add(garment("차콜 슬랙스", OwnershipStatus.OWNED,
				attrs(GarmentCategory.BOTTOM, "slacks", "차콜", "charcoal", "#3A3A3A", "wool")));
		ids.add(garment("인디고 청바지", OwnershipStatus.OWNED,
				attrs(GarmentCategory.BOTTOM, "straight jeans", "인디고", "indigo", "#2E3B55", "denim")));
		ids.add(garment("네이비 치노", OwnershipStatus.OWNED,
				attrs(GarmentCategory.BOTTOM, "chinos", "네이비", "navy", "#2B3A55", "cotton twill")));
		ids.add(garment("아이보리 니트", OwnershipStatus.OWNED,
				attrs(GarmentCategory.TOP, "crew-neck sweater", "아이보리", "ivory", "#EFE8D8", "wool")));
		ids.add(garment("화이트 스니커즈", OwnershipStatus.OWNED,
				attrs(GarmentCategory.SHOES, "leather sneakers", "화이트", "white", "#F5F5F5", "leather")));
		ids.add(garment("블랙 로퍼", OwnershipStatus.OWNED,
				attrs(GarmentCategory.SHOES, "loafers", "블랙", "black", "#1C1C1C", "leather")));
		ids.add(garment("카멜 코트", OwnershipStatus.OWNED,
				attrs(GarmentCategory.OUTER, "wool coat", "카멜", "camel", "#B98A55", "wool")));
		navyShirt = navy;
		return ids;
	}

	private static List<ClosetSetView.ClosetLookView> group(ClosetSetView set, String group) {
		return set.looks().stream().filter(l -> l.group().equals(group)).toList();
	}

	private ClosetSetView request(UUID anchor, String notes) {
		calls.clear();
		var started = closet.request(anchor, notes);
		run(started.jobId());
		return closet.find(started.id());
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
			return day -> Optional.empty();
		}

		/** The AI answers one owned look: the first owned top and bottom. */
		@Bean
		@Primary
		ClosetSuggester fakeClosetSuggester(List<ClosetSuggester.Request> calls) {
			return request -> {
				calls.add(request);
				UUID top = request.wardrobe().entries().stream().filter(e -> e.slot() == Slot.TOP && e.owned())
					.findFirst().orElseThrow().id();
				UUID bottom = request.wardrobe().entries().stream().filter(e -> e.slot() == Slot.BOTTOM && e.owned())
					.findFirst().orElseThrow().id();
				return new ClosetSuggester.Result(new ArrayList<>(List.of(new ClosetLook(ClosetLook.Group.OWNED, 1, "AI 룩",
						"이유", "", List.of(), List.of(OutfitItem.wardrobe(Slot.TOP, top, false),
								OutfitItem.wardrobe(Slot.BOTTOM, bottom, false)), null))), null);
			};
		}

	}

}
