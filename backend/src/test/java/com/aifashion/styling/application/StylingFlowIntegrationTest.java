package com.aifashion.styling.application;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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
import com.aifashion.lookbook.api.GenderMode;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.StylePreset;
import com.aifashion.lookbook.application.LookbookService;
import com.aifashion.platform.DomainException;
import com.aifashion.styling.application.port.OutfitSuggester;
import com.aifashion.styling.domain.ModelSlot;
import com.aifashion.styling.domain.OutfitDraft;
import com.aifashion.styling.domain.OutfitItem;
import com.aifashion.styling.domain.PaletteColor;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.StylingMode;
import com.aifashion.styling.domain.SuggestedItem;
import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.OwnershipStatus;
import com.aifashion.wardrobe.application.WardrobeService;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-test-storage",
		"app.work-dir=${java.io.tmpdir}/aifs-test-work" })
@Import({ TestcontainersConfiguration.class, StylingFlowIntegrationTest.Fakes.class })
class StylingFlowIntegrationTest {

	@Autowired
	WardrobeService wardrobe;

	@Autowired
	AnalysisService analysis;

	@Autowired
	LookbookService lookbooks;

	@Autowired
	StylingService styling;

	@Autowired
	JobWorker worker;

	@Autowired
	Jobs jobs;

	@Autowired
	List<OutfitSuggester.Request> calls;

	@Test
	void anchorToSixApprovedOutfitsWithOneRetry() throws Exception {
		UUID coat = confirmedGarment(new Color(0x3B, 0x24, 0x18));
		var lookbook = lookbooks.create(null, coat, StylePreset.CLASSIC_HERITAGE, GenderMode.MALE);
		calls.clear();

		var started = styling.start(lookbook.id(), StylingMode.AI_FREE, false, "출근룩 위주");
		assertThat(started.status()).isEqualTo("SUGGESTING");
		assertThat(lookbooks.find(lookbook.id()).orElseThrow().status()).isEqualTo(LookbookStatus.STYLING);
		runUntilDone(started.jobId());

		var proposed = styling.current(lookbook.id()).orElseThrow();
		assertThat(proposed.status()).isEqualTo("PROPOSED");
		assertThat(proposed.outfits()).hasSize(6);
		// first answer had a duplicate; the retry carried the violation back to the model
		assertThat(calls).hasSize(2);
		assertThat(calls.get(1).previousViolations()).extracting(v -> v.code()).contains("DUPLICATE_OUTFIT");
		assertThat(calls.getFirst().userNotes()).isEqualTo("출근룩 위주");

		styling.approve(lookbook.id(), List.of());
		assertThat(lookbooks.find(lookbook.id()).orElseThrow().status()).isEqualTo(LookbookStatus.OUTFITS_APPROVED);
		assertThat(styling.approvedOutfits(lookbook.id())).hasSize(6);

		// O2: editing an approved outfit sends the lookbook back to styling
		var items = new ArrayList<OutfitItem>(List.of(OutfitItem.wardrobe(Slot.OUTER, coat, true),
				OutfitItem.suggested(Slot.TOP, new SuggestedItem("블랙 터틀넥", "black turtleneck", "블랙", "#111111", "merino")),
				OutfitItem.suggested(Slot.BOTTOM, new SuggestedItem("차콜 와이드 팬츠", "charcoal wide trousers", "차콜", "#333333", "wool"))));
		var revised = styling.revise(lookbook.id(), 3, items);
		var third = revised.outfits().stream().filter(o -> o.position() == 3).findFirst().orElseThrow();
		assertThat(third.assetsStale()).isTrue();
		assertThat(lookbooks.find(lookbook.id()).orElseThrow().status()).isEqualTo(LookbookStatus.STYLING);
	}

	@Test
	void stylingNeedsAConfirmedAnchor() throws Exception {
		var upload = (WardrobeService.UploadResult.Created) wardrobe.upload(jpeg(new Color(200, 10, 10)), "레드 니트",
				OwnershipStatus.OWNED, null);
		var lookbook = lookbooks.create(null, upload.garment().id(), null, null);
		assertThatThrownBy(() -> styling.start(lookbook.id(), StylingMode.AI_FREE, false, null))
			.isInstanceOf(DomainException.class)
			.hasMessageContaining("confirm");
	}

	@Test
	void wardrobeModeRefusesWhenTheClosetIsTooSmall() throws Exception {
		UUID coat = confirmedGarment(new Color(20, 20, 120));
		var lookbook = lookbooks.create(null, coat, null, null);
		assertThatThrownBy(() -> styling.start(lookbook.id(), StylingMode.WARDROBE, false, null))
			.isInstanceOf(DomainException.class)
			.extracting(e -> ((DomainException) e).code())
			.isEqualTo("WARDROBE_INSUFFICIENT");
	}

	private UUID confirmedGarment(Color color) throws Exception {
		var upload = (WardrobeService.UploadResult.Created) wardrobe.upload(jpeg(color), "코트", OwnershipStatus.WISHLIST, null);
		UUID id = upload.garment().id();
		AnalysisView pending = null;
		for (int i = 0; i < 100 && pending == null; i++) {
			pending = analysis.latest(id).orElse(null);
			Thread.sleep(50);
		}
		runUntilDone(pending.jobId());
		analysis.confirm(analysis.latest(id).orElseThrow().id(), null);
		return id;
	}

	private void runUntilDone(UUID jobId) {
		for (int i = 0; i < 30 && jobs.find(jobId).orElseThrow().status() == JobStatus.QUEUED; i++) {
			worker.runOnce();
		}
	}

	private static byte[] jpeg(Color color) throws Exception {
		var img = new BufferedImage(200, 300, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setColor(color);
		g.fillRect(0, 0, 200, 300);
		g.setColor(new Color((int) (Math.random() * 255), 0, 0));
		g.fillRect(0, 0, 3, 3);
		g.dispose();
		var out = new ByteArrayOutputStream();
		ImageIO.write(img, "jpg", out);
		return out.toByteArray();
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Fakes {

		@Bean
		List<OutfitSuggester.Request> calls() {
			return new CopyOnWriteArrayList<>();
		}

		@Bean
		@Primary
		GarmentAnalyzer fakeAnalyzer() {
			return image -> new GarmentAnalyzer.Result(new GarmentAttributes(GarmentCategory.OUTER, "long suede coat",
					List.of(new ColorSpec("초콜릿 브라운", "chocolate brown", "#3B2418", "PRIMARY")), "suede", "solid",
					"relaxed", "below-knee", List.of("point collar"), List.of(), List.of()),
					new Detection(null, List.of(), "", 0.9, null), "{}", "fake", "fake", "t", null);
		}

		/** First call: look 6 duplicates look 1. Second call (with the violation): six distinct looks. */
		@Bean
		@Primary
		OutfitSuggester fakeSuggester(List<OutfitSuggester.Request> calls) {
			String[] tops = { "아이보리 케이블 니트", "버건디 터틀넥", "네이비 옥스퍼드 셔츠", "포레스트 그린 카디건", "머스터드 니트 조끼", "화이트 셔츠" };
			return request -> {
				calls.add(request);
				boolean retry = !request.previousViolations().isEmpty();
				List<OutfitDraft> drafts = new ArrayList<>();
				for (int p = 1; p <= 6; p++) {
					String top = (!retry && p == 6) ? tops[0] : tops[p - 1];
					drafts.add(new OutfitDraft(p, "룩 " + p, "Look " + p, "컨셉", ModelSlot.PRIMARY,
							List.of(OutfitItem.wardrobe(Slot.OUTER, request.anchorGarmentId(), true),
									OutfitItem.suggested(Slot.TOP, new SuggestedItem(top, top, "", null, "wool")),
									OutfitItem.suggested(Slot.BOTTOM, new SuggestedItem("차콜 울 팬츠", "charcoal trousers", "차콜", "#333333", "wool")),
									OutfitItem.suggested(Slot.SHOES, new SuggestedItem("브라운 로퍼", "brown loafers", "브라운", "#4A3020", "leather"))),
							List.of(new PaletteColor("브라운", "brown", "#3B2418")), "이유"));
				}
				return new OutfitSuggester.Result(drafts, null);
			};
		}

	}

}
