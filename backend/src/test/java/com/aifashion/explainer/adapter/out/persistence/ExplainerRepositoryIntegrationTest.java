package com.aifashion.explainer.adapter.out.persistence;

import java.time.Clock;
import java.util.List;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.explainer.application.port.ExplainerRepository;
import com.aifashion.explainer.domain.Choice;
import com.aifashion.explainer.domain.Explainer;
import com.aifashion.explainer.domain.ExplainerStatus;
import com.aifashion.explainer.domain.Finding;
import com.aifashion.explainer.domain.Manuscript;
import com.aifashion.explainer.domain.SampleManuscriptsTest;
import com.aifashion.explainer.domain.Verdict;
import com.aifashion.explainer.domain.VerificationReport;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V12 round trip: a real trial manuscript, its report and the user's decisions survive storage unchanged. */
@SpringBootTest(properties = "app.scheduling.enabled=false")
@Import(TestcontainersConfiguration.class)
class ExplainerRepositoryIntegrationTest {

	@Autowired
	ExplainerRepository repo;

	@Autowired
	Clock clock;

	@Test
	void manuscriptReportAndDecisionsRoundTrip() throws Exception {
		Manuscript m = SampleManuscriptsTest.read("suede");
		Explainer e = Explainer.start("스웨이드", null, clock);
		repo.insert(e);
		e = repo.findById(e.id()).orElseThrow();
		e.requestWriting();
		e.written(m);
		repo.update(e);

		e = repo.findById(e.id()).orElseThrow();
		assertThat(e.status()).isEqualTo(ExplainerStatus.VERIFYING);
		assertThat(e.manuscript()).isEqualTo(m);
		assertThat(e.manuscript().hash()).isEqualTo(m.hash());

		String doubtful = m.slides().get(1).sentences().getFirst().id();
		e.verified(new VerificationReport(m.hash(), List.of(new Finding(doubtful, Verdict.CHECK, "조건 필요", null)), List.of(),
				"gpt-6-astra", "explainer-verify-v2"));
		e.decide(doubtful, Choice.KEEP_CONFIRMED);
		List<String> pendingBefore = e.pendingItems();
		repo.update(e);

		Explainer reloaded = repo.findById(e.id()).orElseThrow();
		assertThat(reloaded.status()).isEqualTo(ExplainerStatus.REVIEW);
		assertThat(reloaded.verification()).isEqualTo(e.verification());
		assertThat(reloaded.decisions()).isEqualTo(e.decisions());
		assertThat(reloaded.pendingItems()).isEqualTo(pendingBefore).doesNotContain(doubtful);
		assertThat(repo.recent(5)).extracting(Explainer::id).contains(e.id());
	}

	/** The table's photo limit must follow the domain's (2026-11-18: the domain went to ten, the check stayed at two). */
	@Test
	void imageLedPieceWithTheMaximumPhotosRoundTrips() throws Exception {
		Manuscript m = SampleManuscriptsTest.read("flight-jacket-v5");
		Explainer e = Explainer.start("항공점퍼", null, Explainer.MAX_PHOTOS, clock);
		repo.insert(e);
		e = repo.findById(e.id()).orElseThrow();
		e.requestWriting();
		e.written(m);
		repo.update(e);
		e = repo.findById(e.id()).orElseThrow();
		assertThat(e.photos()).isEqualTo(Explainer.MAX_PHOTOS);
		assertThat(e.manuscript()).isEqualTo(m);
		assertThat(e.manuscript().genre()).isEqualTo(com.aifashion.explainer.domain.Genre.MILITARY);
		assertThat(e.manuscript().slides().get(1).labelEn()).isEqualTo("LINING · RESCUE ORANGE");
	}

	@Test
	void staleCopyCannotOverwrite() {
		Explainer e = Explainer.start("트윌", null, clock);
		repo.insert(e);
		Explainer a = repo.findById(e.id()).orElseThrow();
		Explainer b = repo.findById(e.id()).orElseThrow();
		a.requestWriting();
		repo.update(a);
		b.requestWriting();
		assertThatThrownBy(() -> repo.update(b)).isInstanceOf(OptimisticLockingFailureException.class);
	}

}
