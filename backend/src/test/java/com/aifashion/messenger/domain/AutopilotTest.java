package com.aifashion.messenger.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AutopilotTest {

	private final Autopilot autopilot = new Autopilot();
	private final UUID id = UUID.randomUUID();

	private BotSession session(Mode mode) {
		return BotSession.start(1, id, UUID.randomUUID(), mode, null, Instant.EPOCH);
	}

	private LookbookSnapshot snapshot(String analysis, String styling, boolean approved, String lookbook,
			List<LookbookSnapshot.Model> models, List<LookbookSnapshot.Look> looks, String carousel, String reel) {
		return new LookbookSnapshot(analysis, id, styling, approved, lookbook, models, looks, true,
				carousel, reel, false, null);
	}

	@Test
	void analysisModesAndRetryLimit() {
		var draft = snapshot("DRAFT", null, false, "DRAFT", List.of(), List.of(), null, null);
		assertThat(autopilot.decide(session(Mode.AUTO), draft)).isInstanceOf(Action.ConfirmAnalysis.class);
		assertThat(autopilot.decide(session(Mode.CONFIRM), draft)).isInstanceOf(Action.Ask.class);
		var failed = snapshot("FAILED", null, false, "DRAFT", List.of(), List.of(), null, null);
		BotSession s = session(Mode.AUTO);
		assertThat(autopilot.decide(s, failed)).isInstanceOf(Action.Reanalyze.class);
		s.retriedAnalysis();
		assertThat(autopilot.decide(s, failed)).isInstanceOf(Action.Fail.class);
		assertThat(autopilot.decide(s, snapshot("PENDING", null, false, "DRAFT", List.of(), List.of(), null, null)))
				.isInstanceOf(Action.Wait.class);
	}

	@Test
	void stylingAndModelModes() {
		var ready = snapshot("CONFIRMED", null, false, "DRAFT", List.of(), List.of(), null, null);
		assertThat(autopilot.decide(session(Mode.AUTO), ready)).isInstanceOf(Action.StartStyling.class);
		var proposing = snapshot("CONFIRMED", "PROPOSED", false, "STYLING", List.of(), List.of(), null, null);
		assertThat(autopilot.decide(session(Mode.AUTO), proposing)).isInstanceOf(Action.ApproveOutfits.class);
		assertThat(autopilot.decide(session(Mode.CONFIRM), proposing)).isInstanceOf(Action.Ask.class);
		var approved = snapshot("CONFIRMED", "APPROVED", true, "OUTFITS_APPROVED", List.of(), List.of(), null, null);
		assertThat(autopilot.decide(session(Mode.AUTO), approved)).isInstanceOf(Action.StartModel.class);
		var candidates = snapshot("CONFIRMED", "APPROVED", true, "OUTFITS_APPROVED",
				List.of(new LookbookSnapshot.Model(null, List.of(id, UUID.randomUUID()))), List.of(), null, null);
		assertThat(autopilot.decide(session(Mode.AUTO), candidates)).isInstanceOf(Action.ApproveModel.class);
		assertThat(autopilot.decide(session(Mode.CONFIRM), candidates)).isInstanceOf(Action.Ask.class);
	}

	@Test
	void generationReviewAndExport() {
		var model = List.of(new LookbookSnapshot.Model(id, List.of(id)));
		assertThat(autopilot.decide(session(Mode.AUTO), snapshot("CONFIRMED", "APPROVED", true, "MODEL_READY",
				model, List.of(), null, null))).isInstanceOf(Action.GenerateLooks.class);
		var look = new LookbookSnapshot.Look(id, null, id, true);
		var review = snapshot("CONFIRMED", "APPROVED", true, "REVIEW", model, List.of(look), null, null);
		assertThat(autopilot.decide(session(Mode.AUTO), review)).isInstanceOf(Action.SelectAsset.class);
		assertThat(autopilot.decide(session(Mode.CONFIRM), review)).isInstanceOf(Action.Ask.class);
		var selected = snapshot("CONFIRMED", "APPROVED", true, "REVIEW", model,
				List.of(new LookbookSnapshot.Look(id, id, id, true)), null, null);
		assertThat(autopilot.decide(session(Mode.AUTO), selected)).isInstanceOf(Action.Compose.class);
		BotSession confirm = session(Mode.CONFIRM);
		Action.Ask finalQuestion = (Action.Ask) autopilot.decide(confirm, selected);
		assertThat(finalQuestion.questionKey()).isEqualTo("review");
		assertThat(finalQuestion.buttons()).extracting(Action.Button::label).contains("이대로 완성", "1번 다시");
		confirm.approveFinal();
		assertThat(autopilot.decide(confirm, selected)).isInstanceOf(Action.Compose.class);
		var composed = snapshot("CONFIRMED", "APPROVED", true, "COMPOSED", model,
				List.of(new LookbookSnapshot.Look(id, id, id, true)), null, null);
		assertThat(autopilot.decide(session(Mode.AUTO), composed)).isEqualTo(new Action.RequestExport("CAROUSEL"));
		assertThat(autopilot.decide(session(Mode.AUTO), snapshot("CONFIRMED", "APPROVED", true, "COMPOSED",
				model, List.of(new LookbookSnapshot.Look(id, id, id, true)), "READY", null)))
				.isEqualTo(new Action.RequestExport("REEL"));
		assertThat(autopilot.decide(session(Mode.AUTO), snapshot("CONFIRMED", "APPROVED", true, "COMPOSED",
				model, List.of(new LookbookSnapshot.Look(id, id, id, true)), "READY", "READY")))
				.isInstanceOf(Action.Deliver.class);
	}

	@Test
	void noticesAndTerminalState() {
		BotSession s = session(Mode.AUTO);
		var blocked = new LookbookSnapshot("PENDING", id, null, false, "DRAFT", List.of(), List.of(), false,
				null, null, true, null);
		assertThat(autopilot.decide(s, blocked)).isInstanceOf(Action.Notify.class);
		s.notice("quota");
		assertThat(autopilot.decide(s, blocked)).isInstanceOf(Action.Wait.class);
		s.cancel();
		assertThat(autopilot.decide(s, blocked)).isInstanceOf(Action.Wait.class);
		assertThatThrownBy(() -> s.advanceTo(Stage.STYLING)).hasMessageContaining("finished");
	}
}
