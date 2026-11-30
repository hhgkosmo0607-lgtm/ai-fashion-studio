package com.aifashion.export.application;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.export.api.ExportView;
import com.aifashion.export.application.port.ExportRepository;
import com.aifashion.export.domain.MediaExport;
import com.aifashion.export.domain.ExportOwner;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.export.domain.Slide;
import com.aifashion.export.domain.SlideComposer;
import com.aifashion.export.domain.SlideFormat;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.id.Ids;
import com.aifashion.platform.storage.FileStorage;
import com.aifashion.platform.storage.StorageKey;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases: ask for a carousel or a reel, list what was produced, hand out the files. */
@Service
public class MediaExports {

	private final ExportRepository repo;
	private final FileStorage storage;
	private final Jobs jobs;
	private final Clock clock;
	private final Explainers explainers;

	MediaExports(ExportRepository repo, FileStorage storage, Jobs jobs, Clock clock, Explainers explainers) {
		this.repo = repo;
		this.storage = storage;
		this.jobs = jobs;
		this.clock = clock;
		this.explainers = explainers;
	}

	@Transactional
	public ExportView requestExport(UUID lookbookId, MediaExport.Kind kind) {
		return requestExport(ExportOwner.lookbook(lookbookId), kind);
	}

	@Transactional
	public ExportView requestExplainerExport(UUID id, MediaExport.Kind kind) {
		var explainer = explainers.find(id).orElseThrow(() -> new com.aifashion.platform.NotFoundException("explainer", id));
		if (!"APPROVED".equals(explainer.status())) {
			throw new DomainException("EXPLAINER_NOT_APPROVED", "approve the manuscript first");
		}
		boolean translated = "READY".equals(explainers.translation(id).status());
		if (kind == MediaExport.Kind.CAROUSEL_ZH && !translated) {
			throw new DomainException("EXPLAINER_TRANSLATION_NOT_READY", "the Chinese edition is not ready yet");
		}
		ExportView export = requestExport(ExportOwner.explainer(id), kind);
		if (kind == MediaExport.Kind.CAROUSEL && translated) {
			// both editions every time (user 2026-11-18): the Chinese carousel is rendered along with the Korean one
			requestExport(ExportOwner.explainer(id), MediaExport.Kind.CAROUSEL_ZH);
		}
		return export;
	}

	private ExportView requestExport(ExportOwner owner, MediaExport.Kind kind) {
		// every kind is made from the 4:5 pages: the carousels directly, the reel by playing them as a video
		List<Slide> slides = slides(repo, owner, SlideFormat.CAROUSEL_4x5);
		String inputHash = Hashes.sha256(slides.stream()
			.map(s -> s.renderHash(SlideComposer.TEMPLATE_VERSION))
			.reduce(kind.name(), String::concat)
			.getBytes(StandardCharsets.UTF_8));
		var export = MediaExport.queue(Ids.newId(clock), owner, kind, inputHash, clock.instant());
		repo.insert(export);
		var job = jobs.enqueue(new JobRequest(kind == MediaExport.Kind.REEL ? JobType.RENDER_REEL : JobType.RENDER_CAROUSEL,
				"EXPORT:" + export.id(), owner.id(), "media_export", export.id(), null, 30, false, null));
		export.attachJob(job.id());
		repo.update(export);
		return view(export);
	}

	@Transactional(readOnly = true)
	public List<ExportView> exports(UUID lookbookId) {
		return exports(ExportOwner.lookbook(lookbookId));
	}

	@Transactional(readOnly = true)
	public List<ExportView> explainerExports(UUID id) {
		return exports(ExportOwner.explainer(id));
	}

	private List<ExportView> exports(ExportOwner owner) {
		return repo.exports(owner).stream().map(MediaExports::view).toList();
	}

	public Optional<InputStream> file(UUID exportId, String name) {
		return repo.export(exportId)
			.flatMap(e -> e.files().stream().filter(f -> f.name().equals(name)).findFirst())
			.flatMap(f -> storage.read(new StorageKey(f.storageKey())));
	}

	static List<Slide> slides(ExportRepository repo, UUID lookbookId, SlideFormat format) {
		return slides(repo, ExportOwner.lookbook(lookbookId), format);
	}

	static List<Slide> slides(ExportRepository repo, ExportOwner owner, SlideFormat format) {
		List<Slide> slides = repo.slides(owner).stream().filter(s -> s.format() == format).toList();
		boolean valid = owner.kind() == ExportOwner.Kind.LOOKBOOK
				? slides.size() == SlideComposer.CAROUSEL_SLIDES
				: slides.size() >= 9 && slides.size() <= 20;
		if (!valid) throw new DomainException("SLIDES_MISSING", "compose the slides first");
		return slides;
	}

	static ExportView view(MediaExport e) {
		List<Map<String, Object>> files = e.files().stream().map(f -> {
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("name", f.name());
			m.put("url", "/api/v1/exports/" + e.id() + "/files/" + f.name());
			m.put("bytes", f.bytes());
			m.put("width", f.width());
			m.put("height", f.height());
			return m;
		}).toList();
		return new ExportView(e.id(), e.kind().name(), e.status().name(), e.jobId(), files, e.checks(), e.error(), e.createdAt());
	}

}
