package com.aifashion.styling.application;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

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
import com.aifashion.platform.DomainException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** docs/PLAN-CLOSET.md: a set on request, the morning outfit once a day, what was worn, ratings. */
@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-test-storage",
		"app.work-dir=${java.io.tmpdir}/aifs-test-work" })
@Import({ TestcontainersConfiguration.class, ClosetFlowIntegrationTest.Fakes.class })
class ClosetFlowIntegrationTest {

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
	Deque<GarmentCategory> categories;

	@Autowired
	List<ClosetSuggester.Request> calls;

	@Autowired
	Answer answer;

	UUID shirt;
	UUID knit;
	UUID chinos;
	UUID jeans;
	UUID wishCoat;

	@BeforeEach
	void closet() throws Exception {
		shirt = garment(GarmentCategory.TOP, OwnershipStatus.OWNED);
		knit = garment(GarmentCategory.TOP, OwnershipStatus.OWNED);
		chinos = garment(GarmentCategory.BOTTOM, OwnershipStatus.OWNED);
		jeans = garment(GarmentCategory.BOTTOM, OwnershipStatus.OWNED);
		wishCoat = garment(GarmentCategory.OUTER, OwnershipStatus.WISHLIST);
		calls.clear();
		answer.weather = null;
	}

	/** First answer: the third owned look uses the wishlist coat; the retry fixes it. */
	@Test
	void aSetOnRequestHasOwnedLooksBuyLooksAndPicks() {
		answer.next = r -> {
			boolean retry = !r.previousViolations().isEmpty();
			return List.of(owned(1, shirt, chinos), owned(2, knit, jeans),
					retry ? owned(3, shirt, jeans) : new ClosetLook(ClosetLook.Group.OWNED, 3, "룩", "이유", "", List.of(),
							List.of(w(Slot.TOP, knit), w(Slot.BOTTOM, chinos), w(Slot.OUTER, wishCoat)), null),
					buy(4, List.of(w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos), w(Slot.OUTER, wishCoat))),
					buy(5, List.of(w(Slot.TOP, knit), w(Slot.BOTTOM, jeans), w(Slot.OUTER, wishCoat))),
					buy(6, List.of(w(Slot.TOP, knit), w(Slot.BOTTOM, chinos), loafers())));
		};
		var started = closet.request(null, "출근룩");
		assertThat(started.status()).isEqualTo("SUGGESTING");
		run(started.jobId());

		var set = closet.find(started.id());
		assertThat(set.status()).isEqualTo("READY");
		assertThat(set.looks()).hasSize(6);
		assertThat(calls).hasSize(2);
		assertThat(calls.get(1).previousViolations()).extracting(v -> v.code()).contains("NOT_OWNED");
		assertThat(calls.getFirst().userNotes()).isEqualTo("출근룩");
		// no forecast: the looks are made from the season alone, as before
		assertThat(calls).extracting(ClosetSuggester.Request::weather).containsOnlyNulls();
		// the wishlist coat makes two of the three buy looks: it leads the picks
		assertThat(set.picks().getFirst().item().garmentId()).isEqualTo(wishCoat);
		assertThat(set.picks().getFirst().looks()).containsExactly(4, 5);
		assertThat(set.looks().get(3).items()).anyMatch(i -> wishCoat.equals(i.garmentId()) && !i.owned());

		var rated = closet.rate(set.id(), 1, ClosetLook.Rating.LIKE);
		assertThat(rated.looks().getFirst().rating()).isEqualTo("LIKE");
	}

	/** A described pick kept as a wishlist garment: a swatch for a photo, usable at once, kept only once. */
	@Test
	void aDescribedPickIsKeptAsAWishlistGarment() {
		answer.next = r -> List.of(owned(1, shirt, chinos), owned(2, knit, jeans), owned(3, shirt, jeans),
				buy(4, List.of(w(Slot.TOP, shirt), w(Slot.BOTTOM, chinos), w(Slot.OUTER, wishCoat))),
				buy(5, List.of(w(Slot.TOP, knit), w(Slot.BOTTOM, jeans), loafers())),
				buy(6, List.of(w(Slot.TOP, shirt), w(Slot.BOTTOM, jeans), loafers())));
		var started = closet.request(null, null);
		run(started.jobId());
		var set = closet.find(started.id());
		int loafersAt = indexOf(set, null);
		int coatAt = indexOf(set, wishCoat);

		var kept = closet.keepPick(set.id(), loafersAt);
		assertThat(kept.ownership()).isEqualTo(OwnershipStatus.WISHLIST);
		assertThat(kept.category()).isEqualTo(GarmentCategory.SHOES);
		assertThat(kept.displayName()).isEqualTo("브라운 스웨이드 로퍼");
		assertThat(kept.status()).isEqualTo(com.aifashion.wardrobe.api.GarmentStatus.ACTIVE);
		assertThat(kept.primaryImageId()).isNotNull();
		assertThat(closet.keepPick(set.id(), loafersAt).id()).isEqualTo(kept.id());
		// the next set can build on it like any wishlist garment
		assertThat(wardrobe.activeGarments()).anyMatch(g -> g.id().equals(kept.id()));

		assertThatThrownBy(() -> closet.keepPick(set.id(), coatAt))
			.isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo("PICK_ALREADY_IN_WARDROBE"));
		assertThatThrownBy(() -> closet.keepPick(set.id(), 99)).isInstanceOf(com.aifashion.platform.NotFoundException.class);
	}

	static int indexOf(com.aifashion.styling.api.ClosetSetView set, UUID garmentId) {
		for (int i = 0; i < set.picks().size(); i++) {
			if (java.util.Objects.equals(set.picks().get(i).item().garmentId(), garmentId)) {
				return i;
			}
		}
		throw new AssertionError("no pick " + garmentId);
	}

	@Test
	void theMorningOutfitIsMadeOnceADayAndWhatWasWornIsNotRepeated() {
		LocalDate day = LocalDate.of(2031, 3, 2 + (int) (Math.random() * 20));
		answer.next = r -> List.of(owned(1, shirt, chinos), owned(2, knit, jeans), owned(3, shirt, jeans));
		answer.weather = new WeatherForecast.DayWeather(4.6, 14.2, 2.1, 13.0, 65, 2.5, 61);
		var first = closet.ensureDaily(ClosetSet.Kind.TODAY, day).orElseThrow();
		var again = closet.ensureDaily(ClosetSet.Kind.TODAY, day).orElseThrow();
		assertThat(again.id()).isEqualTo(first.id());
		run(first.jobId());
		assertThat(calls).hasSize(1);
		assertThat(calls.getFirst().kind()).isEqualTo(ClosetSet.Kind.TODAY);
		assertThat(calls.getFirst().season()).isEqualTo("spring");
		assertThat(calls.getFirst().weather()).isEqualTo("최저 5°C (체감 2°C), 최고 14°C, 비 확률 65%, 강수 2.5mm");
		var today = closet.daily(ClosetSet.Kind.TODAY, day).orElseThrow();
		assertThat(today.looks()).hasSize(3);

		// "이거 입음" on look 2; the next morning is told to avoid it and may not repeat it
		closet.worn(today.id(), 2);
		calls.clear();
		answer.next = r -> List.of(owned(1, knit, jeans), owned(2, knit, chinos), owned(3, shirt, chinos));
		var next = closet.ensureDaily(ClosetSet.Kind.TODAY, day.plusDays(1)).orElseThrow();
		run(next.jobId());
		assertThat(calls.getFirst().avoid()).anyMatch(ids -> ids.containsAll(List.of(knit, jeans)));
		var nextDay = closet.find(next.id());
		// look 1 repeats what was worn and look 3 yesterday's main look, twice in a row: both are dropped
		assertThat(nextDay.looks()).extracting(l -> l.position()).containsExactly(2);
		assertThat(nextDay.notice()).contains("RECENT_REPEAT");
	}

	@Test
	void aFailedMorningCanBeAskedForAgain() {
		LocalDate day = LocalDate.of(2032, 5, 1 + (int) (Math.random() * 25));
		answer.next = r -> List.of(new ClosetLook(ClosetLook.Group.OWNED, 1, "룩", "", "", List.of(), List.of(w(Slot.TOP, shirt)), null));
		var failed = closet.ensureDaily(ClosetSet.Kind.TODAY, day).orElseThrow();
		run(failed.jobId());
		assertThat(closet.find(failed.id()).status()).isEqualTo("FAILED");
		// the clock does not try again by itself
		assertThat(closet.ensureDaily(ClosetSet.Kind.TODAY, day).orElseThrow().status()).isEqualTo("FAILED");

		answer.next = r -> List.of(owned(1, shirt, chinos), owned(2, knit, jeans), owned(3, shirt, jeans));
		var retried = closet.ensureDaily(ClosetSet.Kind.TODAY, day, true).orElseThrow();
		assertThat(retried.id()).isEqualTo(failed.id());
		assertThat(retried.status()).isEqualTo("SUGGESTING");
		run(retried.jobId());
		assertThat(closet.find(failed.id()).status()).isEqualTo("READY");
	}

	@Test
	void anUnknownAnchorIsRefused() {
		assertThatThrownBy(() -> closet.request(UUID.randomUUID(), null)).isInstanceOf(DomainException.class)
			.extracting(e -> ((DomainException) e).code()).isEqualTo("ANCHOR_NOT_CONFIRMED");
	}

	static OutfitItem w(Slot slot, UUID id) {
		return OutfitItem.wardrobe(slot, id, false);
	}

	static OutfitItem loafers() {
		return OutfitItem.suggested(Slot.SHOES, new SuggestedItem("브라운 스웨이드 로퍼", "brown suede loafers", "브라운", "#5A3A22", "suede"));
	}

	static ClosetLook owned(int position, UUID top, UUID bottom) {
		return new ClosetLook(ClosetLook.Group.OWNED, position, "룩 " + position, "이유", "", List.of(),
				List.of(w(Slot.TOP, top), w(Slot.BOTTOM, bottom)), null);
	}

	static ClosetLook buy(int position, List<OutfitItem> items) {
		return new ClosetLook(ClosetLook.Group.BUY, position, "룩 " + position, "이유", "이게 있으면", List.of(), items, null);
	}

	private UUID garment(GarmentCategory category, OwnershipStatus ownership) throws Exception {
		categories.add(category);
		var upload = (WardrobeService.UploadResult.Created) wardrobe.upload(jpeg(), category.name(), ownership, null);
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

	/** What the fake model answers next; set by each test. */
	static class Answer {
		volatile Function<ClosetSuggester.Request, List<ClosetLook>> next = r -> List.of();

		/** The forecast for any day, or null for none. */
		volatile WeatherForecast.DayWeather weather;
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Fakes {

		@Bean
		Deque<GarmentCategory> categories() {
			return new java.util.concurrent.ConcurrentLinkedDeque<>();
		}

		@Bean
		List<ClosetSuggester.Request> calls() {
			return new CopyOnWriteArrayList<>();
		}

		@Bean
		Answer answer() {
			return new Answer();
		}

		/** Each upload is analyzed as the category the test queued for it. */
		@Bean
		@Primary
		GarmentAnalyzer fakeAnalyzer(Deque<GarmentCategory> categories) {
			return image -> {
				GarmentCategory category = categories.isEmpty() ? GarmentCategory.TOP : categories.poll();
				return new GarmentAnalyzer.Result(new GarmentAttributes(category, category.name().toLowerCase(),
						List.of(new ColorSpec("네이비", "navy", "#1F2A44", "PRIMARY")), "cotton", "solid", "regular", "regular",
						List.of(), List.of(), List.of()), new Detection(null, List.of(), "", 0.9, null), "{}", "fake", "fake", "t", null);
			};
		}

		@Bean
		@Primary
		WeatherForecast fakeWeather(Answer answer) {
			return day -> java.util.Optional.ofNullable(answer.weather);
		}

		@Bean
		@Primary
		ClosetSuggester fakeClosetSuggester(List<ClosetSuggester.Request> calls, Answer answer) {
			return request -> {
				calls.add(request);
				return new ClosetSuggester.Result(new ArrayList<>(answer.next.apply(request)), null);
			};
		}

	}

}
