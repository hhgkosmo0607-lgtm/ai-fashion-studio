package com.aifashion.explainer.application;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.explainer.application.port.ExplainerImageGenerator;
import com.aifashion.explainer.application.port.FactVerifier;
import com.aifashion.explainer.application.port.ManuscriptWriter;
import com.aifashion.explainer.domain.Finding;
import com.aifashion.explainer.domain.PhotoSpec;
import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.explainer.domain.DiagramSpec;
import com.aifashion.explainer.domain.Sentence;
import com.aifashion.explainer.domain.SlideKind;
import com.aifashion.explainer.domain.SampleManuscriptsTest;
import com.aifashion.explainer.domain.SlideDraft;
import com.aifashion.explainer.domain.Verdict;
import com.aifashion.explainer.domain.VerificationReport;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.application.JobWorker;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.money.Money;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.scheduling.enabled=false")
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, ExplainerImageFlowIntegrationTest.FakeAi.class })
class ExplainerImageFlowIntegrationTest {
	@Autowired ExplainerService explainers;
	@Autowired JobWorker worker;
	@Autowired MockMvc mvc;
	@Autowired org.springframework.jdbc.core.simple.JdbcClient jdbc;

	@Test
	void generateReviewRegenerateAndRemove() throws Exception {
		var view = explainers.requestWriting(explainers.create("능직", null, 1).id());
		for (int i = 0; i < 20; i++) worker.runOnce();
		view = explainers.find(view.id()).orElseThrow();
		assertThat(view.images()).hasSize(1);
		assertThat(view.images().getFirst().status()).isEqualTo("READY");
		UUID id = view.id();
		assertThatThrownBy(() -> explainers.approve(id, false)).isInstanceOf(DomainException.class)
				.hasMessageContaining("accept each photo");
		UUID imageId = view.images().getFirst().imageId();
		mvc.perform(get("/api/v1/explainers/{id}/images/{imageId}", id, imageId))
				.andExpect(status().isOk());
		view = explainers.acceptImage(id, imageId);
		for (String item : view.pending()) view = explainers.decide(id, item, "KEEP_CONFIRMED");
		assertThat(explainers.approve(id, false).status()).isEqualTo("APPROVED");
		String slideId = view.images().getFirst().slideId();
		assertThat(explainers.regenerateImage(id, slideId).status()).isEqualTo("REVIEW");
		for (int i = 0; i < 20; i++) worker.runOnce();
		assertThat(explainers.regenerateImage(id, slideId).images().getFirst().attempt()).isEqualTo(3);
		assertThatThrownBy(() -> explainers.regenerateImage(id, slideId)).isInstanceOf(DomainException.class)
				.hasMessageContaining("at most three");
		assertThat(explainers.removePhotoSlide(id, slideId).images()).isEmpty();
	}

	/** One call looks at the ready photos; asking again for the same photos starts nothing new. */
	@Test
	void photoCheckMarksEachReadyPhotoOnce() {
		var view = explainers.requestWriting(explainers.create("헤링본", null, 1).id());
		for (int i = 0; i < 20; i++) worker.runOnce();
		UUID id = view.id();
		assertThat(explainers.find(id).orElseThrow().images().getFirst().quality()).isNull();

		FakeAi.checks.set(0);
		FakeAi.verdict = new com.aifashion.explainer.application.port.PhotoChecker.Verdict(false, "손가락이 여섯 개예요");
		explainers.requestPhotoCheck(id);
		explainers.requestPhotoCheck(id);
		for (int i = 0; i < 10; i++) worker.runOnce();
		var image = explainers.find(id).orElseThrow().images().getFirst();
		assertThat(image.status()).isEqualTo("READY");
		assertThat(image.quality()).isEqualTo("FAIL");
		assertThat(image.qualityNote()).isEqualTo("손가락이 여섯 개예요");
		explainers.requestPhotoCheck(id);
		for (int i = 0; i < 10; i++) worker.runOnce();
		assertThat(FakeAi.checks.get()).isEqualTo(1);

		// a check that cannot be done leaves the photo usable and says so
		String slideId = image.slideId();
		explainers.regenerateImage(id, slideId);
		for (int i = 0; i < 20; i++) worker.runOnce();
		FakeAi.verdict = null;
		explainers.requestPhotoCheck(id);
		for (int i = 0; i < 10; i++) worker.runOnce();
		assertThat(explainers.find(id).orElseThrow().images().getFirst().quality()).isEqualTo("UNCHECKED");
	}

	/** Taking a page out must leave the decisions on the other pages alone, or the piece can never be approved by rule. */
	@Test
	void droppingAPhotoPageKeepsTheOtherPagesSettled() {
		var view = explainers.requestWriting(explainers.create("트윌", null, 1).id());
		for (int i = 0; i < 20; i++) worker.runOnce();
		UUID id = view.id();
		view = explainers.find(id).orElseThrow();
		for (String item : view.pending()) view = explainers.decide(id, item, "KEEP_CONFIRMED");
		assertThat(view.pending()).isEmpty();
		String photoPage = view.images().getFirst().slideId();
		int last = view.manuscript().slides().size();
		assertThat(view.manuscript().slides().stream().filter(s -> s.id().equals(photoPage)).findFirst().orElseThrow().position())
			.as("the photo page stands in the middle").isLessThan(last);

		view = explainers.removePhotoSlide(id, photoPage);
		assertThat(view.manuscript().slides()).hasSize(last - 1);
		assertThat(view.pending()).isEmpty();
		assertThat(explainers.approve(id, false).status()).isEqualTo("APPROVED");
	}

	/** A check that keeps failing for a passing reason ends too: the photos are left to a person, nothing waits on it. */
	@Test
	void aCheckThatRunsOutOfTriesLeavesThePhotosUnchecked() {
		var view = explainers.requestWriting(explainers.create("개버딘", null, 1).id());
		for (int i = 0; i < 20; i++) worker.runOnce();
		UUID id = view.id();
		FakeAi.verdict = null;
		FakeAi.refusal = com.aifashion.jobs.api.FailureKind.TRANSIENT;
		try {
			explainers.requestPhotoCheck(id);
			for (int i = 0; i < 10; i++) {
				worker.runOnce();
				// the retry waits a while; the test does not
				jdbc.sql("UPDATE generation_jobs SET next_run_at = now() - interval '1 hour' WHERE status = 'QUEUED'").update();
			}
			assertThat(explainers.find(id).orElseThrow().images().getFirst().quality()).isEqualTo("UNCHECKED");
		}
		finally {
			FakeAi.refusal = com.aifashion.jobs.api.FailureKind.PERMANENT;
		}
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FakeAi {
		static volatile com.aifashion.jobs.api.FailureKind refusal = com.aifashion.jobs.api.FailureKind.PERMANENT;
		static final java.util.concurrent.atomic.AtomicInteger checks = new java.util.concurrent.atomic.AtomicInteger();
		/** null: the checker refuses */
		static volatile com.aifashion.explainer.application.port.PhotoChecker.Verdict verdict;

		@Bean @Primary
		com.aifashion.explainer.application.port.PhotoChecker photoChecker() {
			return photos -> {
				checks.incrementAndGet();
				if (verdict == null) {
					throw new com.aifashion.explainer.application.port.ExplainerAiException(
							refusal, "CODEX_FAILED", "refused", attempt());
				}
				var verdicts = new java.util.HashMap<UUID, com.aifashion.explainer.application.port.PhotoChecker.Verdict>();
				photos.forEach(photo -> verdicts.put(photo.imageId(), verdict));
				return new com.aifashion.explainer.application.port.PhotoChecker.Result(verdicts, attempt());
			};
		}

		static AttemptRecord attempt() {
			return new AttemptRecord("fake", "fake", AttemptRecord.Operation.GENERATE, null, null, 1, 1, 1,
					Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, 1);
		}

		@Bean @Primary
		ManuscriptWriter writer() {
			return (topic, context, photos) -> {
				try {
					var base = SampleManuscriptsTest.read("twill-herringbone-v2");
					var m = withPhotoAfter(base, 3,
							new PhotoSpec(PhotoSpec.Purpose.TEXTURE, "camel twill"));
					return new ManuscriptWriter.Result(m, "{}", "fake", "test", attempt());
				} catch (Exception ex) { throw new IllegalStateException(ex); }
			};
		}

		@Bean @Primary
		FactVerifier verifier() {
			return m -> {
				List<Finding> findings = new ArrayList<>();
				for (SlideDraft s : m.slides()) s.sentences().forEach(t -> findings.add(new Finding(t.id(), Verdict.OK, "", null)));
				m.items().keySet().stream().filter(k -> k.endsWith("-t") || k.contains("-r") || k.contains("-st"))
						.forEach(k -> findings.add(new Finding(k, Verdict.OK, "", null)));
				return new FactVerifier.Result(new VerificationReport(m.hash(), findings, List.of(), "fake", "test"), "{}", attempt());
			};
		}

		@Bean @Primary
		ExplainerImageGenerator imageGenerator() {
			byte[] png = Base64.getDecoder().decode(
					"iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVQIHWP4z8DwHwAFgAI/ScL/nwAAAABJRU5ErkJggg==");
			return (photo, imageId) -> new ExplainerImageGenerator.Result(png, 1, 1, attempt());
		}
	}

	private static Manuscript withPhotoAfter(Manuscript m, int afterPosition, PhotoSpec photo) {
		List<SlideDraft> slides = new ArrayList<>();
		for (SlideDraft s : m.slides()) {
			slides.add(s);
			if (s.position() == afterPosition) slides.add(new SlideDraft("photo", 0, SlideKind.PHOTO, "실제 원단",
					List.of(new Sentence("photo-1", "치노 원단의 질감이다.", Sentence.Kind.FACT)),
					new DiagramSpec(DiagramSpec.Kind.NONE, null, List.of(), List.of(), List.of()), photo));
		}
		List<SlideDraft> renumbered = new ArrayList<>();
		for (SlideDraft s : slides) renumbered.add(new SlideDraft(s.id(), renumbered.size() + 1,
				s.kind(), s.title(), s.sentences(), s.diagram(), s.photo()));
		return new Manuscript(m.topic(), m.titleKo(), m.titleEn(), renumbered);
	}
}
