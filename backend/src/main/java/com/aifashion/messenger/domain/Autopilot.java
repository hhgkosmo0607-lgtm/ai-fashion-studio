package com.aifashion.messenger.domain;

import java.util.List;

/** Chooses the next bot action from persisted state and a current lookbook view. */
public class Autopilot {

	public Action decide(BotSession session, LookbookSnapshot s) {
		if (!session.active() || session.pendingQuestion() != null) {
			return new Action.Wait();
		}
		if (s.quotaBlocked()) {
			return notice(session, "quota", "ChatGPT 한도에 도달했어요. 풀리면 자동으로 이어요.");
		}
		if (s.failedJobCode() != null) {
			return new Action.Fail(s.failedJobCode());
		}
		if ("FAILED".equals(s.analysisStatus())) {
			return session.analysisRetries() < 1 ? new Action.Reanalyze() : new Action.Fail("ANALYSIS_FAILED");
		}
		if ("PENDING".equals(s.analysisStatus()) || s.analysisStatus() == null) {
			return new Action.Wait();
		}
		if ("DRAFT".equals(s.analysisStatus())) {
			return session.mode() == Mode.AUTO ? new Action.ConfirmAnalysis(s.analysisId())
					: new Action.Ask("analysis", "분석 결과를 확정할까요?", List.of(new Action.Button("확정", "confirm"),
							new Action.Button("다시 분석", "retry")));
		}
		if (s.stylingStatus() == null) {
			return new Action.StartStyling(session.notes());
		}
		if ("FAILED".equals(s.stylingStatus())) {
			return new Action.Fail("STYLING_FAILED");
		}
		if ("SUGGESTING".equals(s.stylingStatus())) {
			return new Action.Wait();
		}
		if ("PROPOSED".equals(s.stylingStatus()) && !s.outfitsApproved()) {
			return session.mode() == Mode.AUTO ? new Action.ApproveOutfits()
					: new Action.Ask("outfits", "코디 6개를 승인할까요?", List.of(new Action.Button("승인", "approve"),
							new Action.Button("다시 추천", "retry")));
		}
		if (s.models().isEmpty()) {
			return new Action.StartModel();
		}
		for (LookbookSnapshot.Model model : s.models()) {
			if (model.selectedAssetId() == null) {
				if (model.candidates().size() < 2) {
					return new Action.Wait();
				}
				return session.mode() == Mode.AUTO ? new Action.ApproveModel(model.candidates().getFirst())
						: new Action.Ask("model", "모델을 선택하세요.", List.of(new Action.Button("1", model.candidates().get(0).toString()),
								new Action.Button("2", model.candidates().get(1).toString())));
			}
		}
		if (s.looks().isEmpty() || "MODEL_READY".equals(s.lookbookStatus())) {
			return new Action.GenerateLooks();
		}
		if ("GENERATING".equals(s.lookbookStatus()) || s.looks().stream().anyMatch(l -> !l.checked())) {
			long completed = s.looks().stream().filter(LookbookSnapshot.Look::checked).count()
					+ (s.coverSelected() ? 1 : 0);
			if (completed > 0) {
				return notice(session, "images-" + completed, "사진 생성 중: " + completed + "/7");
			}
			return new Action.Wait();
		}
		if (session.mode() == Mode.CONFIRM && !session.finalApproved()) {
			List<Action.Button> buttons = new java.util.ArrayList<>();
			buttons.add(new Action.Button("이대로 완성", "approve"));
			for (int i = 0; i < Math.min(s.looks().size(), 6); i++) {
				buttons.add(new Action.Button((i + 1) + "번 다시", s.looks().get(i).outfitId().toString()));
			}
			return new Action.Ask("review", "사진을 확인하고 완성할까요?", buttons);
		}
		for (LookbookSnapshot.Look look : s.looks()) {
			if (look.selectedAssetId() == null) {
				return new Action.SelectAsset(look.latestAssetId());
			}
		}
		if (!"COMPOSED".equals(s.lookbookStatus()) && !"EXPORTED".equals(s.lookbookStatus())) {
			return new Action.Compose();
		}
		if (s.carouselStatus() == null) {
			return new Action.RequestExport("CAROUSEL");
		}
		if (s.reelStatus() == null) {
			return new Action.RequestExport("REEL");
		}
		if ("FAILED".equals(s.carouselStatus()) || "FAILED".equals(s.reelStatus())) {
			return new Action.Fail("EXPORT_FAILED");
		}
		if ("READY".equals(s.carouselStatus()) && "READY".equals(s.reelStatus())) {
			return new Action.Deliver();
		}
		return new Action.Wait();
	}

	private Action notice(BotSession session, String key, String message) {
		return key.equals(session.lastNotice()) ? new Action.Wait() : new Action.Notify(key, message);
	}
}
