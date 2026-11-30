package com.aifashion.generation.application;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import javax.imageio.ImageIO;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.application.AnalysisService;
import com.aifashion.analysis.application.port.GarmentAnalyzer;
import com.aifashion.analysis.domain.Detection;
import com.aifashion.generation.api.GenerationView;
import com.aifashion.generation.application.port.ImageGenerator;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.application.JobWorker;
import com.aifashion.lookbook.api.GenderMode;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.application.LookbookService;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.money.Money;
import com.aifashion.quality.application.port.ImageJudge;
import com.aifashion.quality.domain.JudgeReading;
import com.aifashion.styling.application.StylingService;
import com.aifashion.styling.application.port.OutfitSuggester;
import com.aifashion.styling.domain.ModelSlot;
import com.aifashion.styling.domain.OutfitDraft;
import com.aifashion.styling.domain.OutfitItem;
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

@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-gen-storage",
		"app.work-dir=${java.io.tmpdir}/aifs-gen-work" })
@Import({ TestcontainersConfiguration.class, GenerationFlowIntegrationTest.Fakes.class })
class GenerationFlowIntegrationTest {

	static final Color COAT = new Color(0x3B, 0x24, 0x18);

	@Autowired
	WardrobeService wardrobe;

	@Autowired
	AnalysisService analysis;

	@Autowired
	LookbookService lookbooks;

	@Autowired
	StylingService styling;

	@Autowired
	ModelSelection modelSelection;

	@Autowired
	LookGeneration lookGeneration;

	@Autowired
	AssetChoice assetChoice;

	@Autowired
	GenerationQueries queries;

	@Autowired
	JobWorker worker;

	@Autowired
	com.aifashion.export.application.SlideComposition slides;

	@Autowired
	com.aifashion.export.application.MediaExports exports;

	@Autowired
	com.aifashion.jobs.api.Jobs jobs;

	@Autowired
	AtomicInteger judgeCalls;

	@Autowired
	java.util.concurrent.atomic.AtomicBoolean failedOnce;

	/** Each test gets its own "first look-1 image fails" moment, whatever order they run in. */
	@org.junit.jupiter.api.BeforeEach
	void reset() {
		failedOnce.set(false);
	}

	@Test
	void modelCandidatesThenSixLooksAndCoverWithReviewAndOneAutomaticRetry() throws Exception {
		int judgedBefore = judgeCalls.get();
		UUID lookbookId = approvedLookbook();
		assertThatThrownBy(() -> lookGeneration.generateLooks(lookbookId)).isInstanceOf(DomainException.class);

		var afterModel = modelSelection.startModel(lookbookId);
		drain();
		var model = queries.view(lookbookId).models().getFirst();
		assertThat(afterModel.models()).hasSize(1);
		assertThat(model.candidates()).hasSize(ModelSelection.MODEL_CANDIDATES);

		modelSelection.approveModel(model.candidates().getFirst().id());
		assertThat(lookbooks.find(lookbookId).orElseThrow().status()).isEqualTo(LookbookStatus.MODEL_READY);

		lookGeneration.generateLooks(lookbookId);
		assertThat(lookbooks.find(lookbookId).orElseThrow().status()).isEqualTo(LookbookStatus.GENERATING);
		drain();

		var view = queries.view(lookbookId);
		assertThat(view.looks()).hasSize(6);
		assertThat(view.cover()).hasSize(1);
		// look 1's first image failed review → exactly one automatic retry, which passed and was selected
		var first = view.looks().stream().filter(l -> l.position() == 1).findFirst().orElseThrow();
		assertThat(first.assets()).hasSize(2);
		assertThat(first.assets()).extracting(a -> a.autoVerdict()).containsExactlyInAnyOrder("FAIL", "PASS");
		assertThat(first.selectedAssetId()).isNotNull();
		assertThat(view.looks()).allSatisfy(l -> assertThat(l.selectedAssetId()).isNotNull());
		assertThat(view.looks().getLast().assets().getFirst().quality().scores()).containsKeys("C1", "C2", "M1", "T0", "K1");
		assertThat(lookbooks.find(lookbookId).orElseThrow().status()).isEqualTo(LookbookStatus.REVIEW);
		assertThat(judgeCalls.get() - judgedBefore).isEqualTo(6 + 1 + 1);

		// the user picks the failed one anyway (GA3) and the old choice is released (GA1)
		var failed = first.assets().stream().filter(a -> "FAIL".equals(a.autoVerdict())).findFirst().orElseThrow();
		var picked = assetChoice.select(failed.id()).looks().stream().filter(l -> l.position() == 1).findFirst().orElseThrow();
		assertThat(picked.selectedAssetId()).isEqualTo(failed.id());
		assertThat(picked.assets()).filteredOn(a -> "SELECTED".equals(a.status())).hasSize(1);

		// O2: changing look 2's items makes its image stale; it is no longer the choice and slides cannot use it
		var look2 = styling.current(lookbookId).orElseThrow().outfits().stream().filter(o -> o.position() == 2).findFirst().orElseThrow();
		var items = look2.items().stream().map(i -> i.garmentId() != null
				? com.aifashion.styling.domain.OutfitItem.wardrobe(Slot.valueOf(i.slot()), i.garmentId(), i.anchor())
				: com.aifashion.styling.domain.OutfitItem.suggested(Slot.valueOf(i.slot()),
						new SuggestedItem(i.descriptionKo() + " (변경)", i.descriptionEn(), i.colorNameKo(), i.hex(), i.material())))
			.toList();
		styling.revise(lookbookId, 2, items);
		styling.approve(lookbookId, List.of(2));
		GenerationView.Look staleLook = null;
		for (int i = 0; i < 100; i++) {
			staleLook = queries.view(lookbookId).looks().stream().filter(l -> l.position() == 2).findFirst().orElseThrow();
			if (staleLook.selectedAssetId() == null) {
				break;
			}
			Thread.sleep(50);
		}
		assertThat(staleLook.selectedAssetId()).isNull();
		assertThat(staleLook.assets()).allMatch(a -> a.stale());
	}

	/** P5-03: the whole path a user takes, with the AI faked and rendering real (Chromium, FFmpeg). */
	@Test
	void uploadToCarouselAndReel() throws Exception {
		UUID lookbookId = approvedLookbook();
		modelSelection.startModel(lookbookId);
		drain();
		modelSelection.approveModel(queries.view(lookbookId).models().getFirst().candidates().getFirst().id());
		lookGeneration.generateLooks(lookbookId);
		drain();
		assertThat(lookbooks.find(lookbookId).orElseThrow().status()).isEqualTo(LookbookStatus.REVIEW);

		var composed = slides.compose(lookbookId);
		assertThat(composed).hasSize(16);
		assertThat(lookbooks.find(lookbookId).orElseThrow().status()).isEqualTo(LookbookStatus.COMPOSED);

		var cover = composed.getFirst();
		var edited = slides.edit(cover.id(), java.util.Map.of("titleEn", "Brown Suede"), null, 30.0);
		assertThat(edited.content()).containsEntry("titleEn", "Brown Suede");
		assertThat(slides.previewHtml(cover.id())).contains("Brown Suede").contains("--photo-pos: 50.0% 30.0%");

		exports.requestExport(lookbookId, com.aifashion.export.domain.MediaExport.Kind.CAROUSEL);
		exports.requestExport(lookbookId, com.aifashion.export.domain.MediaExport.Kind.REEL);
		drain();
		var done = exports.exports(lookbookId);
		assertThat(done).allSatisfy(e -> assertThat(e.status())
			.as(e.kind() + " " + e.error() + " job " + jobs.find(e.jobId()).orElseThrow())
			.isEqualTo("READY"));
		var carousel = done.stream().filter(e -> e.kind().equals("CAROUSEL")).findFirst().orElseThrow();
		assertThat(carousel.files()).hasSize(17); // 16 JPGs (RENDERING-PIPELINE §2.0) + ZIP
		var reel = done.stream().filter(e -> e.kind().equals("REEL")).findFirst().orElseThrow();
		assertThat(reel.checks()).containsEntry("frames", com.aifashion.export.domain.ReelTimeline.of(16).totalFrames());
		assertThat(exports.file(reel.id(), "reel.mp4")).isPresent();
		assertThat(lookbooks.find(lookbookId).orElseThrow().status()).isEqualTo(LookbookStatus.EXPORTED);
	}

	private void drain() {
		for (int i = 0; i < 60 && worker.runOnce(); i++) {
			// keep going until the queue is empty
		}
	}

	private UUID approvedLookbook() throws Exception {
		var img = new BufferedImage(300, 450, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setColor(COAT);
		g.fillRect(0, 0, 300, 450);
		g.setColor(new Color((int) (Math.random() * 200), 10, 10));
		g.fillRect(0, 0, 4, 4);
		g.dispose();
		var out = new ByteArrayOutputStream();
		ImageIO.write(img, "jpg", out);
		var upload = (WardrobeService.UploadResult.Created) wardrobe.upload(out.toByteArray(), "코트", OwnershipStatus.WISHLIST, null);
		UUID garmentId = upload.garment().id();
		for (int i = 0; i < 100 && analysis.latest(garmentId).isEmpty(); i++) {
			Thread.sleep(50);
		}
		drain();
		analysis.confirm(analysis.latest(garmentId).orElseThrow().id(), null);
		var lookbook = lookbooks.create(null, garmentId, null, GenderMode.MALE);
		styling.start(lookbook.id(), StylingMode.AI_FREE, false, null);
		drain();
		styling.approve(lookbook.id(), List.of());
		return lookbook.id();
	}

	/** A cover that cannot be made must not hold the lookbook in GENERATING, and asking again must really try again. */
	@Test
	void aCoverThatFailsLeavesTheLookbookReviewableAndCanBeAskedForAgain() throws Exception {
		UUID lookbookId = approvedLookbook();
		modelSelection.startModel(lookbookId);
		drain();
		modelSelection.approveModel(queries.view(lookbookId).models().getFirst().candidates().getFirst().id());
		Fakes.refuseCover = true;
		try {
			lookGeneration.generateLooks(lookbookId);
			drain();
		}
		finally {
			Fakes.refuseCover = false;
		}
		var stopped = queries.view(lookbookId);
		assertThat(stopped.cover()).isEmpty();
		assertThat(stopped.activeJobs()).isZero();
		assertThat(stopped.lookbookStatus()).isEqualTo("REVIEW");

		assertThat(lookGeneration.generateLooks(lookbookId).activeJobs()).isEqualTo(1);
		drain();
		var done = queries.view(lookbookId);
		assertThat(done.cover()).hasSize(1);
		assertThat(done.lookbookStatus()).isEqualTo("REVIEW");
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Fakes {

		static volatile boolean refuseCover;

		@Bean
		AtomicInteger judgeCalls() {
			return new AtomicInteger();
		}

		@Bean
		@Primary
		GarmentAnalyzer fakeAnalyzer() {
			return image -> new GarmentAnalyzer.Result(new GarmentAttributes(GarmentCategory.OUTER, "long suede coat",
					List.of(new ColorSpec("초콜릿 브라운", "chocolate brown", "#3B2418", "PRIMARY")), "suede", "solid",
					"relaxed", "below-knee", List.of("point collar", "raglan sleeves", "welt pockets"), List.of(), List.of()),
					new Detection(null, List.of(), "", 0.9, null), "{}", "fake", "fake", "t", null);
		}

		@Bean
		@Primary
		OutfitSuggester fakeSuggester() {
			return request -> {
				List<OutfitDraft> drafts = new ArrayList<>();
				for (int p = 1; p <= 6; p++) {
					drafts.add(new OutfitDraft(p, "룩 " + p, "Look " + p, "", ModelSlot.PRIMARY,
							List.of(OutfitItem.wardrobe(Slot.OUTER, request.anchorGarmentId(), true),
									OutfitItem.suggested(Slot.TOP, new SuggestedItem("니트 " + p, "knit " + p, "", "#6B1E2E", "wool")),
									OutfitItem.suggested(Slot.BOTTOM, new SuggestedItem("팬츠", "trousers", "", null, "wool"))),
							List.of(), ""));
				}
				return new OutfitSuggester.Result(drafts, null);
			};
		}

		/** Paints a 1024×1536 image in the coat color, as the model would. */
		@Bean
		@Primary
		ImageGenerator fakeGenerator() {
			return (prompt, references, dir, fileName) -> {
				if (refuseCover && fileName.equals("cover.png")) {
					throw new com.aifashion.generation.application.port.ImageGenerationException(
							com.aifashion.jobs.api.FailureKind.PERMANENT, "IMAGE_REFUSED", "refused", null);
				}
				try {
					var img = new BufferedImage(1024, 1536, BufferedImage.TYPE_INT_RGB);
					var g = img.createGraphics();
					g.setColor(COAT);
					g.fillRect(0, 0, 1024, 1536);
					g.dispose();
					Files.createDirectories(dir);
					ImageIO.write(img, "png", dir.resolve(fileName).toFile());
					return new ImageGenerator.Result(dir.resolve(fileName), 1024, 1536, new AttemptRecord("fake", "fake",
							AttemptRecord.Operation.EDIT, prompt.hash(), null, 1, 1, 1, Money.ZERO,
							AttemptRecord.CostSource.SUBSCRIPTION, 1));
				}
				catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
			};
		}

		/** Fails the first look-1 image (no retry hint applied yet), passes everything else. */
		@Bean
		java.util.concurrent.atomic.AtomicBoolean failedOnce() {
			return new java.util.concurrent.atomic.AtomicBoolean();
		}

		@Bean
		@Primary
		ImageJudge fakeJudge(AtomicInteger judgeCalls, java.util.concurrent.atomic.AtomicBoolean failedOnce) {
			return input -> {
				judgeCalls.incrementAndGet();
				boolean firstLookOne = input.outfitDescription().startsWith("Look 1") && failedOnce.compareAndSet(false, true);
				var reading = new JudgeReading(new com.aifashion.platform.image.NormalizedBox(0.3, 0.2, 0.7, 0.7), new com.aifashion.platform.image.NormalizedBox(0.3, 0.05, 0.7, 0.88),
						List.of(true, true, true), 4.5, firstLookOne ? 2 : 5, "none", 4.5, 4.5, 4.5, false, "좋음",
						firstLookOne ? List.of("keep the same face as image 2") : List.of());
				return new ImageJudge.Reading(reading, "{}", null);
			};
		}

	}

}
