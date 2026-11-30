package com.aifashion.export.application;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.aifashion.export.application.port.ExportRepository;
import com.aifashion.export.application.port.SlideTemplate;
import com.aifashion.export.application.port.VideoEncoder;
import com.aifashion.export.domain.ExportGate;
import com.aifashion.export.domain.MediaExport;
import com.aifashion.export.domain.ReelTimeline;
import com.aifashion.export.domain.Slide;
import com.aifashion.export.domain.SlideFormat;
import com.aifashion.export.domain.SlideType;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobType;
import com.aifashion.platform.storage.WorkArea;

import org.springframework.stereotype.Service;

/**
 * Job handler: the 18-second reel. Each scene renders a 2× photo layer (zooms) and a transparent text layer (stays
 * still); FFmpeg joins them and ffprobe proves the result is exactly 540 frames.
 */
@Service
class ReelJob implements JobHandler {

	private final ExportRepository repo;
	private final ExportRendering rendering;
	private final VideoEncoder video;
	private final WorkArea work;
	private final ExportGate gate = new ExportGate();

	ReelJob(ExportRepository repo, ExportRendering rendering, VideoEncoder video, WorkArea work) {
		this.repo = repo;
		this.rendering = rendering;
		this.video = video;
		this.work = work;
	}

	@Override
	public JobType type() {
		return JobType.RENDER_REEL;
	}

	@Override
	public void abandoned(JobContext ctx, String code) {
		rendering.giveUp(ctx, code);
	}

	@Override
	public JobOutcome handle(JobContext ctx) {
		MediaExport export = rendering.start(ctx);
		Path dir = work.folder("export", ctx.jobId(), ctx.attemptNo());
		List<String> warnings = new ArrayList<>();
		List<String> problems = new ArrayList<>();
		try {
			List<VideoEncoder.Scene> scenes = new ArrayList<>();
			// the reel is the carousel played as a video: every 4:5 page becomes a scene (2026-11-20)
			List<Slide> pages = MediaExports.slides(repo, export.owner(), SlideFormat.CAROUSEL_4x5);
			ReelTimeline timeline = ReelTimeline.of(pages.size());
			for (Slide slide : pages) {
				Path photo = work.write(dir.resolve("scene-%02d-photo.png".formatted(slide.position())),
						rendering.render(slide, SlideTemplate.Layer.PHOTO, dir, 2, false).png());
				var overlay = rendering.render(slide, SlideTemplate.Layer.OVERLAY, dir, 1, true);
				// render gate (QUALITY-GATES §4) applies to the reel's text layer too
				overlay.problems().forEach(p -> problems.add("scene " + slide.position() + " " + p));
				Path overlayFile = work.write(dir.resolve("scene-%02d-overlay.png".formatted(slide.position())), overlay.png());
				scenes.add(new VideoEncoder.Scene(photo, overlayFile, motion(slide), 1.015));
			}
			Path mp4 = dir.resolve("reel.mp4");
			video.encode(scenes, timeline, mp4);
			var probe = video.probe(mp4);
			var file = rendering.store(export.id(), "reel.mp4", work.read(mp4), probe.width(), probe.height());
			Map<String, Object> checks = new LinkedHashMap<>();
			checks.put("frames", probe.frames());
			checks.put("duration", probe.durationSeconds());
			checks.put("codec", probe.codec() + " " + probe.profile() + " " + probe.pixelFormat());
			checks.put("faststart", probe.faststart());
			problems.addAll(gate.checkReel(probe, timeline));
			return rendering.finished(export, List.of(file), problems, warnings, checks);
		}
		catch (RuntimeException e) {
			return rendering.failed(export, "REEL_FAILED", e.getMessage(), Map.of("warnings", warnings));
		}
	}

	/** Pages with a photo breathe (alternating zoom in and out); text-only pages stay still. */
	private static VideoEncoder.Motion motion(Slide slide) {
		boolean photo = slide.assetId() != null || slide.content().containsKey("photoId");
		if (!photo) {
			return VideoEncoder.Motion.STILL;
		}
		return slide.position() % 2 == 0 ? VideoEncoder.Motion.ZOOM_IN : VideoEncoder.Motion.ZOOM_OUT;
	}

}
