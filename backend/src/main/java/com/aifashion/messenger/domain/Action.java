package com.aifashion.messenger.domain;

import java.util.List;
import java.util.UUID;

/** One side effect requested by the pure autopilot decision. */
public sealed interface Action {
	record Wait() implements Action {
	}
	record ConfirmAnalysis(UUID analysisId) implements Action {
	}
	record Reanalyze() implements Action {
	}
	record StartStyling(String notes) implements Action {
	}
	record ApproveOutfits() implements Action {
	}
	record StartModel() implements Action {
	}
	record ApproveModel(UUID assetId) implements Action {
	}
	record GenerateLooks() implements Action {
	}
	record SelectAsset(UUID assetId) implements Action {
	}
	record Compose() implements Action {
	}
	record RequestExport(String kind) implements Action {
	}
	record Deliver() implements Action {
	}
	record Button(String label, String value) {
	}
	record Ask(String questionKey, String text, List<Button> buttons) implements Action {
	}
	record Notify(String noticeKey, String text) implements Action {
	}
	record Fail(String reason) implements Action {
	}
}
