package com.aifashion.explainer.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.explainer.api.ManuscriptView;
import com.aifashion.explainer.application.port.FactVerifier;
import com.aifashion.explainer.application.port.ManuscriptWriter;
import com.aifashion.explainer.domain.Finding;
import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.explainer.domain.SampleManuscriptsTest;
import com.aifashion.explainer.domain.SlideDraft;
import com.aifashion.explainer.domain.Verdict;
import com.aifashion.explainer.domain.VerificationReport;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.jobs.application.JobWorker;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.money.Money;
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

/** F11 end to end with scripted AI: write → automatic verification → review → approve; edits never call AI. */
@SpringBootTest(properties = "app.scheduling.enabled=false")
@Import({ TestcontainersConfiguration.class, ExplainerFlowIntegrationTest.FakeAi.class })
class ExplainerFlowIntegrationTest {

	@Autowired
	ExplainerService explainers;

	@Autowired
	JobWorker worker;

	@Autowired
	Jobs jobs;

	@Autowired
	Script script;

	@BeforeEach
	void reset() throws Exception {
		script.drafts.clear();
		script.drafts.add(SampleManuscriptsTest.read("suede"));
		script.writes.set(0);
		script.verifies.set(0);
		script.flag.set(null);
	}

	@Test
	void writeVerifyDecideApprove() throws Exception {
		Manuscript m = SampleManuscriptsTest.read("suede");
		String doubtful = m.slides().get(1).sentences().getFirst().id();
		script.flag.set(doubtful);

		ExplainerView v = explainers.create("스웨이드", null);
		v = explainers.requestWriting(v.id());
		assertThat(v.status()).isEqualTo("WRITING");
		drain();
		v = explainers.find(v.id()).orElseThrow();
		assertThat(v.status()).isEqualTo("REVIEW");
		assertThat(script.writes.get()).isEqualTo(1);
		assertThat(script.verifies.get()).isEqualTo(1);
		assertThat(v.findings().get(doubtful).verdict()).isEqualTo("CHECK");
		assertThat(v.pending()).contains(doubtful);
		assertThat(v.stale()).isFalse();

		// deciding and approving never call AI
		UUID id = v.id();
		for (String item : v.pending()) {
			v = explainers.decide(id, item, "KEEP_CONFIRMED");
		}
		assertThat(v.pending()).isEmpty();
		v = explainers.approve(id, false);
		assertThat(v.status()).isEqualTo("APPROVED");

		// approval starts the Chinese edition; it is ready after its job ran and belongs to this version of the text
		assertThat(explainers.translation(id).status()).isEqualTo("PENDING");
		drain();
		var translation = explainers.translation(id);
		assertThat(translation.status()).isEqualTo("READY");
		assertThat(translation.manuscript().slides().get(1).title()).startsWith("中文 ");
		assertThat(translation.manuscript().slides()).hasSameSizeAs(v.manuscript().slides());

		// an edit after approval reopens review, marks the report stale and still calls no AI
		ManuscriptView edited = ExplainerService.toView(m);
		var first = edited.slides().get(1);
		var sentences = new ArrayList<>(first.sentences());
		sentences.set(0, new ManuscriptView.Sentence(sentences.getFirst().id(), "스웨이드는 가죽 안쪽 면에 잔털을 낸 가죽이다.",
				sentences.getFirst().kind()));
		var slides = new ArrayList<>(edited.slides());
		slides.set(1, new ManuscriptView.Slide(first.id(), first.position(), first.kind(), first.title(), sentences, first.diagram()));
		v = explainers.edit(id, new ManuscriptView(edited.topic(), edited.titleKo(), edited.titleEn(), slides));
		assertThat(v.status()).isEqualTo("REVIEW");
		assertThat(v.stale()).isTrue();
		assertThat(v.pending()).containsExactly(doubtful);
		assertThat(script.writes.get()).isEqualTo(1);
		assertThat(script.verifies.get()).isEqualTo(1);
		// the Korean text changed, so the Chinese edition no longer matches it
		assertThat(explainers.translation(id).status()).isEqualTo("STALE");
	}

	@Test
	void ruleBreakingDraftIsRewrittenOnceThenFails() throws Exception {
		Manuscript good = SampleManuscriptsTest.read("suede");
		Manuscript broken = new Manuscript(good.topic(), good.titleKo(), good.titleEn(), good.slides().subList(0, 8));
		script.drafts.clear();
		script.drafts.add(broken);
		script.drafts.add(good);
		ExplainerView v = explainers.requestWriting(explainers.create("스웨이드", null).id());
		drain();
		assertThat(explainers.find(v.id()).orElseThrow().status()).isEqualTo("REVIEW");
		assertThat(script.writes.get()).isEqualTo(2);

		script.drafts.clear();
		script.drafts.add(broken);
		script.writes.set(0);
		ExplainerView w = explainers.requestWriting(explainers.create("스웨이드 2", null).id());
		drain();
		ExplainerView failed = explainers.find(w.id()).orElseThrow();
		assertThat(failed.status()).isEqualTo("FAILED");
		assertThat(failed.failure()).startsWith("MANUSCRIPT_RULES").contains("SLIDE_COUNT:8");
		assertThat(script.writes.get()).isEqualTo(2);
	}

	@Test
	void approveNeedsEveryFlaggedItemDecided() throws Exception {
		script.flag.set(SampleManuscriptsTest.read("suede").slides().get(1).sentences().getFirst().id());
		ExplainerView v = explainers.requestWriting(explainers.create("스웨이드", null).id());
		drain();
		UUID id = v.id();
		assertThatThrownBy(() -> explainers.approve(id, false)).isInstanceOf(DomainException.class);
	}

	/** Runs the queue until nothing is waiting (writing enqueues verification in its commit). */
	private void drain() {
		for (int i = 0; i < 20; i++) {
			worker.runOnce();
		}
	}

	static class Script {

		final List<Manuscript> drafts = new ArrayList<>();
		final AtomicInteger writes = new AtomicInteger();
		final AtomicInteger verifies = new AtomicInteger();
		final AtomicReference<String> flag = new AtomicReference<>();

	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FakeAi {

		static AttemptRecord attempt() {
			return new AttemptRecord("fake", "fake", AttemptRecord.Operation.CHAT, null, null, 10, 10, 0, Money.ZERO,
					AttemptRecord.CostSource.SUBSCRIPTION, 1);
		}

		@Bean
		Script script() {
			return new Script();
		}

		@Bean
		@Primary
		ManuscriptWriter fakeWriter(Script script) {
			return (topic, context, photos) -> {
				int n = script.writes.getAndIncrement();
				Manuscript m = script.drafts.get(Math.min(n, script.drafts.size() - 1));
				return new ManuscriptWriter.Result(m, "{}", "fake", "test", attempt());
			};
		}

		/** "Translates" by prefixing every title; the structure stays as it is. */
		@Bean
		@Primary
		com.aifashion.explainer.application.port.ManuscriptTranslator fakeTranslator() {
			return manuscript -> new com.aifashion.explainer.application.port.ManuscriptTranslator.Result(
					manuscript.withSlides(manuscript.slides().stream().map(slide -> new SlideDraft(slide.id(), slide.position(),
							slide.kind(), "中文 " + slide.title(), slide.sentences(), slide.diagram(), slide.photo(), slide.labelEn())).toList()),
					attempt());
		}

		@Bean
		@Primary
		FactVerifier fakeVerifier(Script script) {
			return manuscript -> {
				script.verifies.incrementAndGet();
				List<Finding> findings = new ArrayList<>();
				for (SlideDraft s : manuscript.slides()) {
					s.sentences().forEach(t -> findings.add(new Finding(t.id(),
							t.id().equals(script.flag.get()) ? Verdict.CHECK : Verdict.OK, "", null)));
				}
				manuscript.items().keySet().stream().filter(k -> k.endsWith("-t") || k.contains("-r") || k.contains("-st"))
					.forEach(k -> findings.add(new Finding(k, Verdict.OK, "", null)));
				return new FactVerifier.Result(new VerificationReport(manuscript.hash(), findings, List.of(), "fake", "test"),
						"{}", attempt());
			};
		}

	}

}
