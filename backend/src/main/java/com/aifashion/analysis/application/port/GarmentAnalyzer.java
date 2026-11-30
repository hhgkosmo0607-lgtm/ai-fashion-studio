package com.aifashion.analysis.application.port;

import java.nio.file.Path;

import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.domain.Detection;
import com.aifashion.jobs.api.AttemptRecord;

/**
 * Port to a vision model. Implementations: Codex CLI (ChatGPT plan) now; a Claude adapter can be added
 * behind the same interface if quality calls for it.
 */
public interface GarmentAnalyzer {

	/** @throws AnalyzerException on any failure, classified for the job worker */
	Result analyze(Path normalizedImage);

	record Result(GarmentAttributes attributes, Detection detection, String raw, String provider, String model,
			String promptVersion, AttemptRecord attempt) {
	}

}
