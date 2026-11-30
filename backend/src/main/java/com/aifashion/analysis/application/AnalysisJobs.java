package com.aifashion.analysis.application;

import java.nio.file.Path;
import java.time.Clock;

import com.aifashion.analysis.application.port.AnalysisRepository;
import com.aifashion.analysis.application.port.AnalyzerException;
import com.aifashion.analysis.application.port.GarmentAnalyzer;
import com.aifashion.analysis.domain.AnalysisStatus;
import com.aifashion.analysis.domain.GarmentAnalysis;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobType;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.image.ImageColors;
import com.aifashion.platform.storage.WorkArea;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.stereotype.Service;

/** Job handler: one vision call per garment, plus the measured color, committed with the job. */
@Service
class AnalysisJobs implements JobHandler {

	private final AnalysisRepository analyses;
	private final GarmentAnalyzer analyzer;
	private final Wardrobe wardrobe;
	private final WorkArea work;
	private final ImageColors colors;
	private final Clock clock;

	AnalysisJobs(AnalysisRepository analyses, GarmentAnalyzer analyzer, Wardrobe wardrobe, WorkArea work,
			ImageColors colors, Clock clock) {
		this.analyses = analyses;
		this.analyzer = analyzer;
		this.wardrobe = wardrobe;
		this.work = work;
		this.colors = colors;
		this.clock = clock;
	}

	@Override
	public JobType type() {
		return JobType.ANALYZE_GARMENT;
	}

	/** The reading ended without a result: close it so the user can start over instead of waiting for it. */
	@Override
	public void abandoned(JobContext context, String code) {
		analyses.findById(context.targetId()).filter(a -> a.status() == AnalysisStatus.PENDING).ifPresent(a -> {
			a.fail(code, clock.instant());
			analyses.update(a);
		});
	}

	@Override
	public JobOutcome handle(JobContext context) {
		GarmentAnalysis analysis = analyses.findById(context.targetId())
			.orElseThrow(() -> new NotFoundException("analysis", context.targetId()));
		if (analysis.status() != AnalysisStatus.PENDING) {
			return JobOutcome.succeeded();
		}
		var ref = wardrobe.image(analysis.sourceImageId())
			.orElseThrow(() -> new DomainException("IMAGE_MISSING", "image " + analysis.sourceImageId() + " is gone"));
		Path image = work.fetch(ref.storageKey(), work.folder("analysis", context.jobId(), context.attemptNo()).resolve("garment.png"));
		try {
			GarmentAnalyzer.Result result = analyzer.analyze(image);
			// shop photos sit on white; ignore it so the garment's own color wins
			String measured = colors.dominant(image, result.detection().garmentBox(), true).map(c -> c.toHex()).orElse(null);
			var detection = result.detection().withMeasuredHex(measured);
			return JobOutcome.succeeded(result.attempt()).withCommit(() -> {
				GarmentAnalysis fresh = analyses.findById(analysis.id()).orElseThrow();
				fresh.complete(result.attributes(), detection, result.raw(), result.provider(), result.model(),
						result.promptVersion(), clock.instant());
				analyses.update(fresh);
			});
		}
		catch (AnalyzerException e) {
			var outcome = JobOutcome.failed(e.kind(), e.code(), e.getMessage(), e.attempt());
			return switch (e.kind()) {
				// retrying will not help: close the reading so the user can start over
				case POLICY_REJECTED, PERMANENT -> outcome.withCommit(() -> {
					GarmentAnalysis fresh = analyses.findById(analysis.id()).orElseThrow();
					fresh.fail(e.code(), clock.instant());
					analyses.update(fresh);
				});
				default -> outcome;
			};
		}
	}

}
