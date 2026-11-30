package com.aifashion.analysis;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.analysis.api.SizeChartView;
import com.aifashion.analysis.application.SizeChartService;
import com.aifashion.analysis.application.port.AnalyzerException;
import com.aifashion.analysis.application.port.SizeChartReader;
import com.aifashion.analysis.domain.Measurement;
import com.aifashion.analysis.domain.SizeChartReading;
import com.aifashion.analysis.domain.SizeChartReading.Basis;
import com.aifashion.analysis.domain.SizeChartReading.Column;
import com.aifashion.analysis.domain.SizeChartReading.Row;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.jobs.application.JobWorker;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.money.Money;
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

/** F3.4 end to end with a scripted reader: storage, job, checks, one confirmed chart per garment. */
@SpringBootTest(properties = { "app.scheduling.enabled=false", "app.storage.root=${java.io.tmpdir}/aifs-test-storage",
		"app.work-dir=${java.io.tmpdir}/aifs-test-work" })
@Import({ TestcontainersConfiguration.class, SizeChartFlowIntegrationTest.FakeReader.class })
class SizeChartFlowIntegrationTest {

	@Autowired
	WardrobeService wardrobe;

	@Autowired
	SizeChartService sizeCharts;

	@Autowired
	JobWorker worker;

	@Autowired
	Jobs jobs;

	@Autowired
	AtomicReference<SizeChartReading> nextReading;

	static final List<Column> TEE = List.of(new Column("총장", Measurement.LENGTH, Basis.NOT_WIDTH),
			new Column("어깨", Measurement.SHOULDER, Basis.NOT_WIDTH), new Column("가슴단면", Measurement.CHEST, Basis.HALF));

	@Test
	void cleanChartWithBoughtSizeSavesItselfAndReplacesTheOldOne() throws Exception {
		UUID garmentId = garment(new Color(20, 40, 200));
		nextReading.set(tee(54.5));
		SizeChartView first = sizeCharts.read(garmentId, png(), "M");
		assertThat(first.status()).isEqualTo("PENDING");
		runUntilDone(first.jobId());
		SizeChartView saved = sizeCharts.find(first.id()).orElseThrow();
		assertThat(saved.status()).isEqualTo("CONFIRMED");
		assertThat(saved.rows()).hasSize(3);
		assertThat(sizeCharts.confirmed(garmentId).orElseThrow().id()).isEqualTo(first.id());
		assertThat(wardrobe.find(garmentId).orElseThrow().images()).anyMatch(i -> i.kind().equals("SIZE_CHART"));

		nextReading.set(tee(55.0));
		SizeChartView second = sizeCharts.read(garmentId, png(), "L");
		runUntilDone(second.jobId());
		assertThat(sizeCharts.confirmed(garmentId).orElseThrow().id()).isEqualTo(second.id());
		assertThat(sizeCharts.find(first.id()).orElseThrow().status()).isEqualTo("SUPERSEDED");
	}

	@Test
	void unknownSizeAsksAndFlaggedChartWaitsForTheUser() throws Exception {
		UUID garmentId = garment(new Color(200, 40, 20));
		nextReading.set(tee(54.5));
		SizeChartView ready = sizeCharts.read(garmentId, png(), null);
		runUntilDone(ready.jobId());
		assertThat(sizeCharts.find(ready.id()).orElseThrow().status()).isEqualTo("READY");
		assertThat(sizeCharts.chooseSize(ready.id(), "S").status()).isEqualTo("CONFIRMED");

		// chest 109 flat is impossible for a tee: must not save itself
		nextReading.set(tee(109.0));
		SizeChartView flagged = sizeCharts.read(garmentId, png(), "M");
		runUntilDone(flagged.jobId());
		SizeChartView review = sizeCharts.find(flagged.id()).orElseThrow();
		assertThat(review.status()).isEqualTo("NEEDS_REVIEW");
		assertThat(review.warnings()).anyMatch(w -> w.startsWith("S1:RANGE"));
		assertThat(sizeCharts.confirmed(garmentId).orElseThrow().id()).isEqualTo(ready.id());

		var fixed = List.of(new SizeChartView.MeasuredSize("M", Map.of("LENGTH", 70.0, "CHEST", 54.5)));
		assertThatThrownBy(() -> sizeCharts.confirm(flagged.id(), fixed, "XL")).isInstanceOf(DomainException.class);
		SizeChartView confirmed = sizeCharts.confirm(flagged.id(), fixed, "M");
		assertThat(confirmed.status()).isEqualTo("CONFIRMED");
		assertThat(confirmed.userEdited()).isTrue();
		assertThat(sizeCharts.find(ready.id()).orElseThrow().status()).isEqualTo("SUPERSEDED");
	}

	@Test
	void readingWhoseJobGaveUpShowsAsFailed() throws Exception {
		UUID garmentId = garment(new Color(90, 20, 160));
		SizeChartView chart = sizeCharts.read(garmentId, png(), "M");
		jobs.cancel(chart.jobId());
		SizeChartView closed = sizeCharts.latest(garmentId).orElseThrow();
		assertThat(closed.status()).isEqualTo("FAILED");
		assertThat(closed.errorCode()).isEqualTo("JOB_GAVE_UP");
	}

	@Test
	void notASizeChartFails() throws Exception {
		UUID garmentId = garment(new Color(20, 200, 40));
		nextReading.set(null);
		SizeChartView chart = sizeCharts.read(garmentId, png(), null);
		runUntilDone(chart.jobId());
		SizeChartView failed = sizeCharts.find(chart.id()).orElseThrow();
		assertThat(failed.status()).isEqualTo("FAILED");
		assertThat(failed.errorCode()).isEqualTo("NOT_A_SIZE_CHART");
	}

	private static SizeChartReading tee(double mediumChest) {
		return new SizeChartReading(true, SizeChartReading.Unit.CM, TEE, List.of(new Row("S", List.of(68.0, 46.0, 52.0)),
				new Row("M", List.of(70.0, 48.0, mediumChest)), new Row("L", List.of(72.0, 50.0, 57.0 + mediumChest - 54.5))),
				List.of(), 1);
	}

	private UUID garment(Color color) throws IOException {
		var upload = (WardrobeService.UploadResult.Created) wardrobe.upload(png(color), "티셔츠", OwnershipStatus.OWNED, null);
		return upload.garment().id();
	}

	private void runUntilDone(UUID jobId) {
		for (int i = 0; i < 30 && jobs.find(jobId).orElseThrow().status() == JobStatus.QUEUED; i++) {
			worker.runOnce();
		}
	}

	private static byte[] png() throws IOException {
		return png(new Color((int) (Math.random() * 0xFFFFFF)));
	}

	private static byte[] png(Color color) throws IOException {
		var img = new BufferedImage(200, 300, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setColor(color);
		g.fillRect(0, 0, 200, 300);
		g.dispose();
		var out = new ByteArrayOutputStream();
		ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FakeReader {

		/** uploads start a garment analysis too; keep it away from the real Codex */
		@Bean
		@Primary
		com.aifashion.analysis.application.port.GarmentAnalyzer quietGarmentAnalyzer() {
			return image -> {
				throw new AnalyzerException(FailureKind.PERMANENT, "TEST", "not under test", null);
			};
		}

		@Bean
		AtomicReference<SizeChartReading> nextReading() {
			return new AtomicReference<>();
		}

		@Bean
		@Primary
		SizeChartReader fakeSizeChartReader(AtomicReference<SizeChartReading> nextReading) {
			return image -> {
				var attempt = new AttemptRecord("fake", "fake-model", AttemptRecord.Operation.CHAT, null, null, 100, 10, 1,
						Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, 5);
				SizeChartReading reading = nextReading.get();
				if (reading == null) {
					throw new AnalyzerException(FailureKind.PERMANENT, "NOT_A_SIZE_CHART", "no table", attempt);
				}
				return new SizeChartReader.Result(reading, "{}", "fake-model", "test", attempt);
			};
		}

	}

}
