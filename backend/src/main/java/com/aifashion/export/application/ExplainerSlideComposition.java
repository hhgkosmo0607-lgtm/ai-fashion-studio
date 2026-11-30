package com.aifashion.export.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.explainer.api.Explainers;
import com.aifashion.explainer.api.ManuscriptView;
import com.aifashion.export.api.SlideView;
import com.aifashion.export.application.port.ExportRepository;
import com.aifashion.export.domain.ExplainerSlideComposer;
import com.aifashion.export.domain.ExplainerSource;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExplainerSlideComposition {
	private final Explainers explainers;
	private final ExportRepository repo;
	private final Clock clock;
	private final ExplainerSlideComposer composer = new ExplainerSlideComposer();

	private static final java.util.Set<String> PEOPLE_SHOTS = java.util.Set.of("MODEL", "STREET");

	ExplainerSlideComposition(Explainers explainers, ExportRepository repo, Clock clock) {
		this.explainers = explainers;
		this.repo = repo;
		this.clock = clock;
	}

	@Transactional
	public List<SlideView> compose(UUID id) {
		var explainer = explainers.find(id).orElseThrow(() -> new NotFoundException("explainer", id));
		if (!"APPROVED".equals(explainer.status())) {
			throw new DomainException("EXPLAINER_NOT_APPROVED", "approve the manuscript first");
		}
		repo.replaceSlides(com.aifashion.export.domain.ExportOwner.explainer(id),
				composer.compose(id, source(explainer.manuscript(), explainer.images()), () -> Ids.newId(clock), clock.instant()));
		return slides(id);
	}

	/**
	 * The 4:5 pages of the Chinese edition, composed from the translation with the piece's own photos. They are not
	 * stored: the Korean pages are the record, this edition is rendered from the translation each time.
	 */
	@Transactional(readOnly = true)
	public List<com.aifashion.export.domain.Slide> chinesePages(UUID id) {
		var explainer = explainers.find(id).orElseThrow(() -> new NotFoundException("explainer", id));
		var translation = explainers.translation(id);
		if (translation.manuscript() == null) {
			throw new DomainException("EXPLAINER_TRANSLATION_NOT_READY", "the Chinese edition is not ready yet");
		}
		return composer.compose(id, source(translation.manuscript(), explainer.images()), () -> Ids.newId(clock), clock.instant())
			.stream()
			.filter(slide -> slide.format() == com.aifashion.export.domain.SlideFormat.CAROUSEL_4x5)
			.map(slide -> {
				var content = new java.util.LinkedHashMap<>(slide.content());
				content.put("lang", "zh");
				return slide.withContent(content, clock.instant());
			})
			.toList();
	}

	/** Translates the explainer module's view into export's own input; only accepted photos count. */
	public static ExplainerSource source(ManuscriptView manuscript, List<ExplainerView.ImageView> images) {
		var pages = manuscript.slides().stream().map(s -> new ExplainerSource.Page(s.id(), s.position(), s.kind(),
				s.title(), s.sentences().stream().map(ManuscriptView.Sentence::text).toList(), diagram(s.diagram()), s.labelEn()))
			.toList();
		var photos = (images == null ? List.<ExplainerView.ImageView>of() : images).stream()
			.filter(image -> "ACCEPTED".equals(image.status()))
			.map(image -> new ExplainerSource.Photo(image.slideId(), image.imageId(), manuscript.slides().stream()
				.filter(slide -> slide.id().equals(image.slideId()) && slide.photo() != null)
				.anyMatch(slide -> PEOPLE_SHOTS.contains(slide.photo().purpose()))))
			.toList();
		return new ExplainerSource(manuscript.topic(), manuscript.titleKo(), manuscript.titleEn(), pages, photos, manuscript.genre(), manuscript.caption());
	}

	private static ExplainerSource.Diagram diagram(ManuscriptView.Diagram d) {
		if (d == null) {
			return ExplainerSource.Diagram.NONE;
		}
		return new ExplainerSource.Diagram(d.kind(), d.weavePreset(), d.columns(),
				d.rows().stream().map(r -> new ExplainerSource.Row(r.label(), r.cells())).toList(),
				d.steps().stream().map(st -> new ExplainerSource.Step(st.label(), st.detail())).toList());
	}

	@Transactional(readOnly = true)
	public List<SlideView> slides(UUID id) {
		return repo.slides(com.aifashion.export.domain.ExportOwner.explainer(id)).stream()
				.map(SlideComposition::view).toList();
	}
}
