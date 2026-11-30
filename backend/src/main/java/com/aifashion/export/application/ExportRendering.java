package com.aifashion.export.application;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.aifashion.export.application.port.ExportRepository;
import com.aifashion.export.application.port.HtmlRenderer;
import com.aifashion.export.application.port.SlideTemplate;
import com.aifashion.export.domain.MediaExport;
import com.aifashion.export.domain.Slide;
import com.aifashion.export.domain.SlideType;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.generation.api.Generation;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.storage.FileStorage;
import com.aifashion.platform.storage.WorkArea;
import com.aifashion.platform.storage.StorageKey;

import org.springframework.stereotype.Component;

/**
 * What the carousel and reel jobs share: rendering one slide, storing a file, and the final commit that marks the export
 * READY (or FAILED) together with the lookbook's EXPORTED status.
 */
@Component
class ExportRendering {

	private final ExportRepository repo;
	private final HtmlRenderer renderer;
	private final SlideTemplate template;
	private final Generation generation;
	private final FileStorage storage;
	private final Lookbooks lookbooks;
	private final Clock clock;
	private final Explainers explainers;
	private final WorkArea work;

	ExportRendering(ExportRepository repo, HtmlRenderer renderer, SlideTemplate template, Generation generation,
			FileStorage storage, Lookbooks lookbooks, Explainers explainers, WorkArea work, Clock clock) {
		this.repo = repo;
		this.renderer = renderer;
		this.template = template;
		this.generation = generation;
		this.storage = storage;
		this.lookbooks = lookbooks;
		this.clock = clock;
		this.explainers = explainers;
		this.work = work;
	}

	/** Marks the export RENDERING right away so the phone shows progress. */
	MediaExport start(JobContext ctx) {
		MediaExport export = repo.export(ctx.targetId()).orElseThrow();
		export.start(clock.instant());
		repo.update(export);
		return export;
	}

	HtmlRenderer.Result render(Slide slide, SlideTemplate.Layer layer, Path dir, double scale, boolean transparent) {
		Map<String, Path> files = new HashMap<>();
		String photoUrl = null;
		Object explainerImage = slide.type().name().startsWith("EX_") ? slide.content().get("photoId") : null;
		if (explainerImage != null) {
			UUID imageId = UUID.fromString(String.valueOf(explainerImage));
			String name = "assets/" + imageId + ".png";
			Path photo = dir.resolve(name);
			try (var input = explainers.imageContent(imageId)
					.orElseThrow(() -> new DomainException("EXPLAINER_PHOTO_MISSING", "photo file missing"))) {
				// file work goes through WorkArea (project rule: no java.nio.file in application code)
				work.save(input, photo);
			}
			catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			files.put(name, photo);
			photoUrl = name;
		}
		if (slide.assetId() != null) {
			Path photo = generation.imageFile(slide.assetId(), dir)
				.orElseThrow(() -> new DomainException("IMAGE_MISSING", "slide image missing"));
			files.put("assets/" + slide.assetId() + ".png", photo);
			photoUrl = "assets/" + slide.assetId() + ".png";
		}
		if (slide.type() == com.aifashion.export.domain.SlideType.CLOSING) {
			for (Object entry : (List<?>) slide.content().get("looks")) {
				UUID assetId = UUID.fromString(String.valueOf(((Map<?, ?>) entry).get("assetId")));
				Path photo = generation.imageFile(assetId, dir)
					.orElseThrow(() -> new DomainException("IMAGE_MISSING", "closing image missing"));
				files.put("assets/" + assetId + ".png", photo);
			}
		}
		return renderer.render(template.render(slide, layer, "", photoUrl), files, slide.format().width(),
				slide.format().height(), scale, transparent, slide.format().cssName());
	}

	MediaExport.File store(UUID exportId, String name, byte[] bytes, int width, int height) {
		String key = "exports/" + exportId + "/" + name;
		storage.write(new StorageKey(key), new ByteArrayInputStream(bytes));
		return new MediaExport.File(name, key, Hashes.sha256(bytes), bytes.length, width, height);
	}

	JobOutcome finished(MediaExport export, List<MediaExport.File> files, List<String> problems, List<String> warnings,
			Map<String, Object> checks) {
		checks.put("warnings", warnings);
		if (!problems.isEmpty()) {
			checks.put("problems", problems);
			return failed(export, "EXPORT_GATE", String.join("; ", problems), checks);
		}
		return JobOutcome.succeeded().withCommit(() -> {
			MediaExport fresh = repo.export(export.id()).orElseThrow();
			fresh.finish(files, checks, clock.instant());
			repo.update(fresh);
			if (export.owner().kind() == com.aifashion.export.domain.ExportOwner.Kind.LOOKBOOK) {
				lookbooks.find(export.lookbookId())
					.filter(l -> l.status() == LookbookStatus.COMPOSED)
					.ifPresent(l -> lookbooks.advanceTo(l.id(), LookbookStatus.EXPORTED));
			}
		});
	}

	/** The render job ended without a result (JobHandler#abandoned): the export stops showing as being made. */
	void giveUp(JobContext ctx, String code) {
		repo.export(ctx.targetId())
			.filter(e -> e.status() == MediaExport.Status.QUEUED || e.status() == MediaExport.Status.RENDERING)
			.ifPresent(e -> {
				e.start(clock.instant());
				e.fail(code, Map.of(), clock.instant());
				repo.update(e);
			});
	}

	JobOutcome failed(MediaExport export, String code, String message, Map<String, Object> checks) {
		return JobOutcome.failed(FailureKind.PERMANENT, code, message).withCommit(() -> {
			MediaExport fresh = repo.export(export.id()).orElseThrow();
			fresh.fail(message, checks, clock.instant());
			repo.update(fresh);
		});
	}

}
