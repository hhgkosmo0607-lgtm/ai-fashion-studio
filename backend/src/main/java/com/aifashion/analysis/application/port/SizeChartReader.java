package com.aifashion.analysis.application.port;

import java.nio.file.Path;

import com.aifashion.analysis.domain.SizeChartReading;
import com.aifashion.jobs.api.AttemptRecord;

/** Port to a vision model that copies a size chart table (docs/SIZE-CHART.md §2). */
public interface SizeChartReader {

	/** @throws AnalyzerException on any failure, classified for the job worker */
	Result read(Path image);

	record Result(SizeChartReading reading, String raw, String model, String promptVersion, AttemptRecord attempt) {
	}

}
