package com.aifashion.export.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.export.domain.MediaExport;
import com.aifashion.export.domain.ExportOwner;
import com.aifashion.export.domain.Slide;

public interface ExportRepository {

	/** Replaces the lookbook's slides with a freshly composed set. */
	void replaceSlides(UUID lookbookId, List<Slide> slides);

	default void replaceSlides(ExportOwner owner, List<Slide> slides) {
		throw new UnsupportedOperationException("explainer slides are not supported by this repository");
	}

	void update(Slide slide);

	Optional<Slide> slide(UUID id);

	List<Slide> slides(UUID lookbookId);

	default List<Slide> slides(ExportOwner owner) {
		return owner.kind() == ExportOwner.Kind.LOOKBOOK ? slides(owner.id()) : List.of();
	}

	void insert(MediaExport export);

	void update(MediaExport export);

	Optional<MediaExport> export(UUID id);

	List<MediaExport> exports(UUID lookbookId);

	default List<MediaExport> exports(ExportOwner owner) {
		return owner.kind() == ExportOwner.Kind.LOOKBOOK ? exports(owner.id()) : List.of();
	}

}
