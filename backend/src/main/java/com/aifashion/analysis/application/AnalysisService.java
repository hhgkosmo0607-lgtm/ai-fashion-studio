package com.aifashion.analysis.application;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.analysis.api.AnalysisView;
import com.aifashion.analysis.api.Analyses;
import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.application.port.AnalysisRepository;
import com.aifashion.analysis.domain.AnalysisStatus;
import com.aifashion.analysis.domain.Detection;
import com.aifashion.analysis.domain.GarmentAnalysis;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.color.ColorSpace;
import com.aifashion.platform.color.DeltaE;
import com.aifashion.platform.color.Rgb;
import com.aifashion.platform.id.Ids;
import com.aifashion.wardrobe.api.GarmentUploaded;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
/** Use cases: start an analysis, confirm (and correct) it, read it. The vision call itself runs in {@link AnalysisJobs}. */
public class AnalysisService implements Analyses {

	/** AI color and measured color further apart than this: ask the user (IMAGE-PIPELINE §2.2). */
	static final double COLOR_MISMATCH_DE = 12;

	private final AnalysisRepository analyses;
	private final Wardrobe wardrobe;
	private final Jobs jobs;
	private final Clock clock;

	AnalysisService(AnalysisRepository analyses, Wardrobe wardrobe, Jobs jobs, Clock clock) {
		this.analyses = analyses;
		this.wardrobe = wardrobe;
		this.jobs = jobs;
		this.clock = clock;
	}

	@ApplicationModuleListener
	void on(GarmentUploaded event) {
		requestAnalysis(event.garmentId(), event.normalizedImageId());
	}

	/** Starts a (new) analysis of the given image, e.g. after the user cropped it. */
	@Transactional
	public AnalysisView requestAnalysis(UUID garmentId, UUID imageId) {
		var latest = analyses.latest(garmentId);
		if (latest.isPresent() && latest.get().status() == AnalysisStatus.PENDING) {
			GarmentAnalysis pending = latest.get();
			boolean stillWaiting = pending.snapshot().jobId() != null && jobs.find(pending.snapshot().jobId())
				.map(j -> j.status().isActive() || j.status() == JobStatus.BLOCKED_QUOTA)
				.orElse(false);
			if (stillWaiting) {
				return view(pending);
			}
			// the job gave up (retries used up); close this reading so a new one can start
			pending.fail("JOB_GAVE_UP", clock.instant());
			analyses.update(pending);
		}
		var analysis = GarmentAnalysis.pending(Ids.newId(clock), garmentId, imageId, analyses.nextVersion(garmentId),
				clock.instant());
		analyses.insert(analysis);
		var job = jobs.enqueue(new JobRequest(JobType.ANALYZE_GARMENT, "ANALYZE:" + analysis.id(), null, "garment_analysis",
				analysis.id(), null, 10, false, null));
		analysis.attachJob(job.id());
		analyses.update(analysis);
		return view(analyses.findById(analysis.id()).orElseThrow());
	}

	@Override
	@Transactional
	public AnalysisView confirmAsIs(UUID analysisId) {
		return confirm(analysisId, null);
	}

	@Override
	@Transactional
	public AnalysisView reanalyze(UUID garmentId) {
		var garment = wardrobe.find(garmentId).orElseThrow(() -> new NotFoundException("garment", garmentId));
		return requestAnalysis(garmentId, garment.primaryImageId());
	}

	/** The user's corrected attributes become the truth for styling (A1, A2). */
	@Transactional
	public AnalysisView confirm(UUID analysisId, GarmentAttributes edited) {
		GarmentAnalysis analysis = analyses.findById(analysisId).orElseThrow(() -> new NotFoundException("analysis", analysisId));
		if (analysis.status() == AnalysisStatus.CONFIRMED) {
			if (edited == null || edited.equals(analysis.attributes())) {
				return view(analysis);
			}
			analysis = GarmentAnalysis.correctionOf(analysis, Ids.newId(clock), analyses.nextVersion(analysis.garmentId()),
					edited, clock.instant());
			analyses.insert(analysis);
			analysis = analyses.findById(analysis.id()).orElseThrow();
		}
		else if (edited != null) {
			analysis.edit(edited, clock.instant());
		}
		analyses.confirmed(analysis.garmentId()).ifPresent(previous -> {
			previous.supersede(clock.instant());
			analyses.update(previous);
		});
		analysis.confirm(clock.instant());
		analyses.update(analysis);
		wardrobe.activate(analysis.garmentId(), analysis.attributes().category());
		return view(analyses.findById(analysis.id()).orElseThrow());
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<AnalysisView> latest(UUID garmentId) {
		return analyses.latest(garmentId).map(AnalysisService::view);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<AnalysisView> confirmed(UUID garmentId) {
		return analyses.confirmed(garmentId).map(AnalysisService::view);
	}

	static AnalysisView view(GarmentAnalysis a) {
		var s = a.snapshot();
		Detection d = s.detection();
		String measured = d == null ? null : d.measuredHex();
		ColorSpec primary = s.attributes() == null ? null : s.attributes().primaryColor();
		boolean mismatch = measured != null && primary != null && DeltaE.ciede2000(ColorSpace.toLab(Rgb.fromHex(measured)),
				ColorSpace.toLab(Rgb.fromHex(primary.hex()))) > COLOR_MISMATCH_DE;
		return new AnalysisView(s.id(), s.garmentId(), s.sourceImageId(), s.analysisVersion(), s.status().name(),
				s.attributes(), measured, mismatch, d == null || d.garmentBox() == null ? null : d.garmentBox().toList(),
				d == null ? List.of() : d.faceBoxes().stream().map(b -> b.toList()).toList(),
				d == null ? null : d.visibleText(), d == null ? 0 : d.confidence(), s.userEdited(), s.model(), s.errorCode(),
				s.jobId(), s.updatedAt());
	}

}
