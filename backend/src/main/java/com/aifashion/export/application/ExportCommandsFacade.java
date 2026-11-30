package com.aifashion.export.application;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.export.api.ExportCommands;
import com.aifashion.export.api.ExportView;
import com.aifashion.export.api.SlideView;
import com.aifashion.export.domain.MediaExport;

import org.springframework.stereotype.Service;

/** Exposes the export use cases to other modules through the module API. */
@Service
class ExportCommandsFacade implements ExportCommands {

	private final SlideComposition slides;
	private final MediaExports exports;
	private final ExplainerSlideComposition explainers;

	ExportCommandsFacade(SlideComposition slides, MediaExports exports, ExplainerSlideComposition explainers) {
		this.slides = slides;
		this.exports = exports;
		this.explainers = explainers;
	}

	@Override
	public List<SlideView> compose(UUID lookbookId) {
		return slides.compose(lookbookId);
	}

	@Override
	public List<SlideView> slides(UUID lookbookId) {
		return slides.slides(lookbookId);
	}

	@Override
	public ExportView requestExport(UUID lookbookId, String kind) {
		return exports.requestExport(lookbookId, MediaExport.Kind.valueOf(kind));
	}

	@Override
	public List<ExportView> exports(UUID lookbookId) {
		return exports.exports(lookbookId);
	}

	@Override
	public List<SlideView> composeExplainer(UUID id) { return explainers.compose(id); }

	@Override
	public List<SlideView> explainerSlides(UUID id) { return explainers.slides(id); }

	@Override
	public ExportView requestExplainerExport(UUID id, String kind) {
		return exports.requestExplainerExport(id, MediaExport.Kind.valueOf(kind));
	}

	@Override
	public List<ExportView> explainerExports(UUID id) { return exports.explainerExports(id); }

	@Override
	public Optional<InputStream> file(UUID exportId, String name) {
		return exports.file(exportId, name);
	}

}
