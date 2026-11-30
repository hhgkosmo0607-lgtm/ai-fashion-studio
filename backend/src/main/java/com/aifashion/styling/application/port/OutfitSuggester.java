package com.aifashion.styling.application.port;

import java.util.List;
import java.util.UUID;

import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.lookbook.api.GenderMode;
import com.aifashion.lookbook.api.StylePreset;
import com.aifashion.styling.domain.OutfitDraft;
import com.aifashion.styling.domain.SelectionViolation;
import com.aifashion.styling.domain.StylingMode;
import com.aifashion.styling.domain.WardrobeSnapshot;

/**
 * Port to the styling model. One call returns six drafts; the policy decides what survives.
 */
public interface OutfitSuggester {

	/** @throws SuggesterException on failure, classified for the job worker */
	Result suggest(Request request);

	/**
	 * @param previousViolations non-empty on the one allowed retry: the model is told what to fix
	 */
	record Request(UUID anchorGarmentId, GarmentAttributes anchor, StylingMode mode, StylePreset preset,
			GenderMode genderMode, WardrobeSnapshot wardrobe, String userNotes, List<SelectionViolation> previousViolations) {
	}

	record Result(List<OutfitDraft> drafts, AttemptRecord attempt) {
	}

}
