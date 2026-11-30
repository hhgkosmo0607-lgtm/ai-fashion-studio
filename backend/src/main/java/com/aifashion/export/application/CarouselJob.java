package com.aifashion.export.application;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.aifashion.export.application.port.CarouselPackager;
import com.aifashion.export.application.port.ExportRepository;
import com.aifashion.export.application.port.SlideTemplate;
import com.aifashion.export.domain.ExportGate;
import com.aifashion.export.domain.MediaExport;
import com.aifashion.export.domain.Slide;
import com.aifashion.export.domain.SlideFormat;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobType;
import com.aifashion.platform.storage.WorkArea;

import org.springframework.stereotype.Service;

/** Job handler: 1080×1350 JPEGs and a ZIP, checked by the output gate. */
@Service
class CarouselJob implements JobHandler {

	private final ExportRepository repo;
	private final ExportRendering rendering;
	private final CarouselPackager packager;
	private final WorkArea work;
	private final ExplainerSlideComposition chineseEdition;
	private final ExportGate gate = new ExportGate();

	CarouselJob(ExportRepository repo, ExportRendering rendering, CarouselPackager packager, WorkArea work,
			ExplainerSlideComposition chinese) {
		this.chineseEdition = chinese;
		this.repo = repo;
		this.rendering = rendering;
		this.packager = packager;
		this.work = work;
	}

	@Override
	public JobType type() {
		return JobType.RENDER_CAROUSEL;
	}

	@Override
	public void abandoned(JobContext ctx, String code) {
		rendering.giveUp(ctx, code);
	}

	@Override
	public JobOutcome handle(JobContext ctx) {
		MediaExport export = rendering.start(ctx);
		Path dir = work.folder("export", ctx.jobId(), ctx.attemptNo());
		List<MediaExport.File> files = new ArrayList<>();
		List<CarouselPackager.Entry> entries = new ArrayList<>();
		List<String> warnings = new ArrayList<>();
		List<String> problems = new ArrayList<>();
		try {
			boolean chinese = export.kind() == MediaExport.Kind.CAROUSEL_ZH;
			List<Slide> pages = chinese ? chineseEdition.chinesePages(export.owner().id())
					: MediaExports.slides(repo, export.owner(), SlideFormat.CAROUSEL_4x5);
			for (Slide slide : pages) {
				var result = rendering.render(slide, SlideTemplate.Layer.FULL, dir, 1, false);
				// render gate (QUALITY-GATES §4): clipped or overflowing text is a broken slide, not a warning
				result.problems().forEach(p -> problems.add("slide " + slide.position() + " " + p));
				byte[] jpeg = packager.jpeg(result.png());
				String name = "%02d-%s.jpg".formatted(slide.position(), slide.type().name().toLowerCase(Locale.ROOT).replace('_', '-'));
				problems.addAll(gate.checkSlideJpeg(name, 1080, 1350, jpeg.length));
				files.add(rendering.store(export.id(), name, jpeg, 1080, 1350));
				entries.add(new CarouselPackager.Entry(name, jpeg));
			}
			// the post caption (explainer pieces) goes into the zip and next to the images, ready to paste
			pages.stream()
				.map(slide -> slide.content().get("caption")).filter(java.util.Objects::nonNull).map(String::valueOf).findFirst()
				.ifPresent(caption -> {
					byte[] text = caption.getBytes(java.nio.charset.StandardCharsets.UTF_8);
					files.add(rendering.store(export.id(), "caption.txt", text, 0, 0));
					entries.add(new CarouselPackager.Entry("caption.txt", text));
				});
			files.add(rendering.store(export.id(), chinese ? "carousel-zh.zip" : "carousel.zip", packager.zip(entries), 0, 0));
		}
		catch (RuntimeException e) {
			return rendering.failed(export, "RENDER_FAILED", e.getMessage(), Map.of("warnings", warnings));
		}
		return rendering.finished(export, files, problems, warnings, new LinkedHashMap<>());
	}

}
