package com.aifashion.analysis.application;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;

import com.aifashion.analysis.api.SizeChartRead;
import com.aifashion.analysis.application.port.AnalysisRepository;
import com.aifashion.analysis.application.port.AnalyzerException;
import com.aifashion.analysis.application.port.SizeChartReader;
import com.aifashion.analysis.application.port.SizeChartRepository;
import com.aifashion.analysis.domain.SizeChart;
import com.aifashion.analysis.domain.SizeChartCheck;
import com.aifashion.analysis.domain.SizeChartStatus;
import com.aifashion.analysis.domain.SizeRow;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobType;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.storage.WorkArea;
import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/** Job handler: one vision call per size chart, then the checks decide whether it saves itself. */
@Service
class SizeChartJobs implements JobHandler {

	private final SizeChartRepository charts;
	private final SizeChartReader reader;
	private final AnalysisRepository analyses;
	private final SizeChartService service;
	private final Wardrobe wardrobe;
	private final WorkArea work;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	SizeChartJobs(SizeChartRepository charts, SizeChartReader reader, AnalysisRepository analyses, SizeChartService service,
			Wardrobe wardrobe, WorkArea work, ApplicationEventPublisher events, Clock clock) {
		this.charts = charts;
		this.reader = reader;
		this.analyses = analyses;
		this.service = service;
		this.wardrobe = wardrobe;
		this.work = work;
		this.events = events;
		this.clock = clock;
	}

	@Override
	public JobType type() {
		return JobType.READ_SIZE_CHART;
	}

	@Override
	public JobOutcome handle(JobContext context) {
		SizeChart chart = charts.findById(context.targetId())
			.orElseThrow(() -> new NotFoundException("size chart", context.targetId()));
		if (chart.status() != SizeChartStatus.PENDING) {
			return JobOutcome.succeeded();
		}
		var ref = wardrobe.image(chart.snapshot().sourceImageId())
			.orElseThrow(() -> new DomainException("IMAGE_MISSING", "image " + chart.snapshot().sourceImageId() + " is gone"));
		Path image = work.fetch(ref.storageKey(), work.folder("size-chart", context.jobId(), context.attemptNo()).resolve("chart.png"));
		try {
			SizeChartReader.Result result = reader.read(image);
			List<SizeRow> rows = result.reading().normalize();
			List<String> warnings = new java.util.ArrayList<>(SizeChartCheck.warnings(rows, chart.snapshot().ownedSize(),
					category(chart), result.reading().unreadable()));
			warnings.addAll(SizeChartCheck.shape(result.reading()));
			return JobOutcome.succeeded(result.attempt()).withCommit(() -> {
				SizeChart fresh = charts.findById(chart.id()).orElseThrow();
				fresh.complete(rows, warnings, result.raw(), result.model(), result.promptVersion(), clock.instant());
				if (fresh.status() == SizeChartStatus.CONFIRMED) {
					service.supersedeOthers(fresh);
				}
				charts.update(fresh);
				events.publishEvent(new SizeChartRead(fresh.id(), fresh.garmentId(), fresh.status().name()));
			});
		}
		catch (AnalyzerException e) {
			var outcome = JobOutcome.failed(e.kind(), e.code(), e.getMessage(), e.attempt());
			return switch (e.kind()) {
				// retrying will not help: close the reading and tell the user
				case POLICY_REJECTED, PERMANENT -> outcome.withCommit(() -> {
					SizeChart fresh = charts.findById(chart.id()).orElseThrow();
					fresh.fail(e.code(), clock.instant());
					charts.update(fresh);
					events.publishEvent(new SizeChartRead(fresh.id(), fresh.garmentId(), fresh.status().name()));
				});
				default -> outcome;
			};
		}
	}

	private GarmentCategory category(SizeChart chart) {
		return analyses.confirmed(chart.garmentId())
			.or(() -> analyses.latest(chart.garmentId()))
			.map(a -> a.attributes() == null ? null : a.attributes().category())
			.orElse(null);
	}

}
