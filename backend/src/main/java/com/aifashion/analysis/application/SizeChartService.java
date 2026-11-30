package com.aifashion.analysis.application;

import java.time.Clock;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.analysis.api.SizeChartView;
import com.aifashion.analysis.api.SizeCharts;
import com.aifashion.analysis.application.port.SizeChartRepository;
import com.aifashion.analysis.domain.Measurement;
import com.aifashion.analysis.domain.SizeChart;
import com.aifashion.analysis.domain.SizeChartStatus;
import com.aifashion.analysis.domain.SizeRow;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases of F3.4: send a size chart, pick the bought size, confirm. The reading runs in {@link SizeChartJobs}. */
@Service
public class SizeChartService implements SizeCharts {

	private final SizeChartRepository charts;
	private final Wardrobe wardrobe;
	private final Jobs jobs;
	private final Clock clock;

	SizeChartService(SizeChartRepository charts, Wardrobe wardrobe, Jobs jobs, Clock clock) {
		this.charts = charts;
		this.wardrobe = wardrobe;
		this.jobs = jobs;
		this.clock = clock;
	}

	@Override
	@Transactional
	public SizeChartView read(UUID garmentId, byte[] screenshot, String ownedSize) {
		var image = wardrobe.addSizeChart(garmentId, screenshot);
		SizeChart chart = SizeChart.pending(Ids.newId(clock), garmentId, image.imageId(), ownedSize, clock.instant());
		charts.insert(chart);
		var job = jobs.enqueue(new JobRequest(JobType.READ_SIZE_CHART, "SIZE_CHART:" + chart.id(), null, "size_chart",
				chart.id(), null, 10, false, null));
		chart = load(chart.id());
		chart.attachJob(job.id());
		charts.update(chart);
		return view(load(chart.id()));
	}

	@Override
	@Transactional
	public Optional<SizeChartView> latest(UUID garmentId) {
		return charts.latest(garmentId).map(this::closeIfAbandoned).map(SizeChartService::view);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<SizeChartView> confirmed(UUID garmentId) {
		return charts.confirmed(garmentId).map(SizeChartService::view);
	}

	@Override
	@Transactional
	public Optional<SizeChartView> find(UUID sizeChartId) {
		return charts.findById(sizeChartId).map(this::closeIfAbandoned).map(SizeChartService::view);
	}

	/** A reading whose job gave up (retries used, e.g. the app restarted mid-run) must not look "in progress" forever. */
	private SizeChart closeIfAbandoned(SizeChart chart) {
		UUID jobId = chart.snapshot().jobId();
		if (chart.status() != SizeChartStatus.PENDING || jobId == null) {
			return chart;
		}
		boolean waiting = jobs.find(jobId).map(j -> j.status().isActive() || j.status() == JobStatus.BLOCKED_QUOTA).orElse(false);
		if (waiting) {
			return chart;
		}
		chart.fail("JOB_GAVE_UP", clock.instant());
		charts.update(chart);
		return charts.findById(chart.id()).orElseThrow();
	}

	@Override
	@Transactional
	public SizeChartView chooseSize(UUID sizeChartId, String label) {
		SizeChart chart = load(sizeChartId);
		supersedeOthers(chart);
		chart.chooseSize(label, clock.instant());
		charts.update(chart);
		return view(load(sizeChartId));
	}

	@Override
	@Transactional
	public SizeChartView confirm(UUID sizeChartId, List<SizeChartView.MeasuredSize> rows, String ownedSize) {
		SizeChart chart = load(sizeChartId);
		supersedeOthers(chart);
		chart.confirm(rows == null ? null : rows.stream().map(SizeChartService::row).toList(), ownedSize, clock.instant());
		charts.update(chart);
		return view(load(sizeChartId));
	}

	/** One confirmed chart per garment: the older one steps aside before this one is confirmed. */
	void supersedeOthers(SizeChart chart) {
		charts.confirmed(chart.garmentId()).filter(c -> !c.id().equals(chart.id())).ifPresent(previous -> {
			previous.supersede(clock.instant());
			charts.update(previous);
		});
	}

	private SizeChart load(UUID id) {
		return charts.findById(id).orElseThrow(() -> new NotFoundException("size chart", id));
	}

	private static SizeRow row(SizeChartView.MeasuredSize r) {
		Map<Measurement, Double> cm = new EnumMap<>(Measurement.class);
		if (r.cm() != null) {
			r.cm().forEach((k, v) -> {
				Measurement m;
				try {
					m = Measurement.valueOf(k);
				}
				catch (IllegalArgumentException e) {
					throw new DomainException("UNKNOWN_MEASUREMENT", "unknown measurement " + k);
				}
				if (v != null) {
					cm.put(m, v);
				}
			});
		}
		try {
			return new SizeRow(r.label(), cm);
		}
		catch (IllegalArgumentException e) {
			throw new DomainException("INVALID_SIZE_ROW", e.getMessage());
		}
	}

	static SizeChartView view(SizeChart chart) {
		var s = chart.snapshot();
		List<SizeChartView.MeasuredSize> rows = s.rows().stream().map(r -> {
			Map<String, Double> cm = new LinkedHashMap<>();
			r.cm().forEach((k, v) -> cm.put(k.name(), v));
			return new SizeChartView.MeasuredSize(r.label(), cm);
		}).toList();
		return new SizeChartView(s.id(), s.garmentId(), s.sourceImageId(), s.status().name(), rows, s.ownedSize(),
				s.warnings(), s.userEdited(), s.model(), s.errorCode(), s.jobId(), s.updatedAt());
	}

}
