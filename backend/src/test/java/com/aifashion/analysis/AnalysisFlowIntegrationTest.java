package com.aifashion.analysis;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.analysis.api.AnalysisView;
import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.application.AnalysisService;
import com.aifashion.analysis.application.port.AnalyzerException;
import com.aifashion.analysis.application.port.GarmentAnalyzer;
import com.aifashion.analysis.domain.Detection;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.jobs.application.JobWorker;
import com.aifashion.platform.money.Money;
import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.GarmentStatus;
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

@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-test-storage",
		"app.work-dir=${java.io.tmpdir}/aifs-test-work" })
@Import({ TestcontainersConfiguration.class, AnalysisFlowIntegrationTest.FakeAnalyzer.class })
class AnalysisFlowIntegrationTest {

	@Autowired
	WardrobeService wardrobe;

	@Autowired
	AnalysisService analysis;

	@Autowired
	JobWorker worker;

	@Autowired
	Jobs jobs;

	@Autowired
	Scripted scripted;

	@Test
	void uploadAnalyzeEditConfirmActivates() throws Exception {
		scripted.next.set(path -> result(GarmentCategory.TOP));
		var upload = (WardrobeService.UploadResult.Created) wardrobe.upload(jpeg(new Color(0x3B, 0x24, 0x18)), "코트",
				OwnershipStatus.WISHLIST, "ZARA 캡처");
		UUID garmentId = upload.garment().id();

		AnalysisView pending = awaitAnalysis(garmentId);
		assertThat(pending.status()).isEqualTo("PENDING");
		runUntilDone(pending.jobId());

		AnalysisView draft = analysis.latest(garmentId).orElseThrow();
		assertThat(draft.status()).isEqualTo("DRAFT");
		assertThat(draft.measuredHex()).isNotNull();
		assertThat(draft.colorMismatch()).isFalse();
		assertThat(jobs.find(draft.jobId()).orElseThrow().status()).isEqualTo(JobStatus.SUCCEEDED);

		// the AI said TOP; the user corrects it to OUTER before confirming
		var corrected = new GarmentAttributes(GarmentCategory.OUTER, draft.attributes().subtype(),
				draft.attributes().colors(), "suede", "solid", "relaxed", "below-knee", List.of("point collar"), List.of(),
				List.of());
		AnalysisView confirmed = analysis.confirm(draft.id(), corrected);
		assertThat(confirmed.status()).isEqualTo("CONFIRMED");
		assertThat(confirmed.userEdited()).isTrue();

		var garment = wardrobe.find(garmentId).orElseThrow();
		assertThat(garment.status()).isEqualTo(GarmentStatus.ACTIVE);
		assertThat(garment.category()).isEqualTo(GarmentCategory.OUTER);
		assertThat(wardrobe.activeGarments()).extracting(g -> g.id()).contains(garmentId);
	}

	@Test
	void sameFileTwiceIsADuplicate() throws Exception {
		byte[] bytes = jpeg(new Color(10, 200, 30));
		assertThat(wardrobe.upload(bytes, null, OwnershipStatus.OWNED, null)).isInstanceOf(WardrobeService.UploadResult.Created.class);
		assertThat(wardrobe.upload(bytes, null, OwnershipStatus.OWNED, null)).isInstanceOf(WardrobeService.UploadResult.Duplicate.class);
	}

	@Test
	void quotaExhaustionKeepsAnalysisPendingAndJobBlocked() throws Exception {
		scripted.next.set(path -> {
			throw new AnalyzerException(FailureKind.QUOTA_EXHAUSTED, "CODEX_QUOTA_EXHAUSTED", "try again at 3:41 PM", null);
		});
		var upload = (WardrobeService.UploadResult.Created) wardrobe.upload(jpeg(new Color(1, 2, 250)), "니트",
				OwnershipStatus.OWNED, null);
		AnalysisView pending = awaitAnalysis(upload.garment().id());
		runUntilDone(pending.jobId());
		assertThat(jobs.find(pending.jobId()).orElseThrow().status()).isEqualTo(JobStatus.BLOCKED_QUOTA);
		assertThat(analysis.latest(upload.garment().id()).orElseThrow().status()).isEqualTo("PENDING");
	}

	@Test
	void cropMakesNewPrimaryImage() throws Exception {
		var upload = (WardrobeService.UploadResult.Created) wardrobe.upload(jpeg(new Color(90, 90, 90)), "셔츠",
				OwnershipStatus.OWNED, null);
		var g = wardrobe.crop(upload.garment().id(), upload.garment().primaryImageId(),
				new com.aifashion.wardrobe.domain.CropBox(0.1, 0.1, 0.9, 0.9));
		assertThat(g.primaryImageId()).isNotEqualTo(upload.garment().primaryImageId());
		assertThat(g.images()).hasSize(2);
		assertThat(wardrobe.imageContent(g.primaryImageId())).isPresent();
	}

	/** Other tests' uploads queue jobs too; run the queue until ours has left it. */
	private void runUntilDone(UUID jobId) {
		for (int i = 0; i < 20 && jobs.find(jobId).orElseThrow().status() == JobStatus.QUEUED; i++) {
			worker.runOnce();
		}
	}

	private AnalysisView awaitAnalysis(UUID garmentId) throws InterruptedException {
		for (int i = 0; i < 100; i++) {
			var a = analysis.latest(garmentId);
			if (a.isPresent()) {
				return a.get();
			}
			Thread.sleep(50);
		}
		throw new AssertionError("analysis was not requested after upload");
	}

	private static GarmentAnalyzer.Result result(GarmentCategory category) {
		var attrs = new GarmentAttributes(category, "long coat",
				List.of(new ColorSpec("초콜릿 브라운", "chocolate brown", "#3B2418", "PRIMARY")), "suede", "solid", "relaxed",
				"below-knee", List.of("point collar", "raglan sleeves"), List.of("fall"), List.of("old money"));
		return new GarmentAnalyzer.Result(attrs, new Detection(new com.aifashion.platform.image.NormalizedBox(0.1, 0.1, 0.9, 0.9), List.of(), "", 0.8, null),
				"{}", "fake", "fake-model", "test", new AttemptRecord("fake", "fake-model", AttemptRecord.Operation.CHAT,
						null, null, 100, 10, 0, Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, 5));
	}

	private static byte[] jpeg(Color color) throws IOException {
		var img = new BufferedImage(300, 450, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, 300, 450);
		g.setColor(color);
		g.fillRect(60, 60, 180, 330);
		g.dispose();
		var out = new ByteArrayOutputStream();
		ImageIO.write(img, "jpg", out);
		return out.toByteArray();
	}

	static class Scripted {

		final AtomicReference<java.util.function.Function<Path, GarmentAnalyzer.Result>> next = new AtomicReference<>(
				p -> result(GarmentCategory.OUTER));

	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FakeAnalyzer {

		@Bean
		Scripted scripted() {
			return new Scripted();
		}

		@Bean
		@Primary
		GarmentAnalyzer fakeGarmentAnalyzer(Scripted scripted) {
			return image -> scripted.next.get().apply(image);
		}

	}

}
