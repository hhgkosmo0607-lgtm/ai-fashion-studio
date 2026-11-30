package com.aifashion.export.api;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What other modules (the messenger bot) may ask export to do. */
public interface ExportCommands {

	List<SlideView> compose(UUID lookbookId);

	List<SlideView> slides(UUID lookbookId);

	/** @param kind CAROUSEL or REEL */
	ExportView requestExport(UUID lookbookId, String kind);

	/** Newest first. */
	List<ExportView> exports(UUID lookbookId);

	List<SlideView> composeExplainer(UUID explainerId);

	List<SlideView> explainerSlides(UUID explainerId);

	ExportView requestExplainerExport(UUID explainerId, String kind);

	List<ExportView> explainerExports(UUID explainerId);

	Optional<InputStream> file(UUID exportId, String name);

}
