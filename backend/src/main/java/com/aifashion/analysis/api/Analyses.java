package com.aifashion.analysis.api;

import java.util.Optional;
import java.util.UUID;

public interface Analyses {

	/** A2: styling needs the confirmed analysis of its anchor garment. */
	Optional<AnalysisView> confirmed(UUID garmentId);

	/** Newest reading of the garment, whatever its status. */
	Optional<AnalysisView> latest(UUID garmentId);

	/** Confirms the AI's reading as is (no user edits). */
	AnalysisView confirmAsIs(UUID analysisId);

	/** Starts a new reading of the garment's current primary image. */
	AnalysisView reanalyze(UUID garmentId);

}
