package com.aifashion.export.application;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.aifashion.analysis.api.Analyses;
import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.export.api.SlideView;
import com.aifashion.export.application.port.ExportRepository;
import com.aifashion.export.application.port.SlideTemplate;
import com.aifashion.export.domain.Slide;
import com.aifashion.export.domain.SlideComposer;
import com.aifashion.generation.api.Generation;
import com.aifashion.generation.api.GenerationView;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;
import com.aifashion.styling.api.OutfitView;
import com.aifashion.styling.api.Stylings;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases: build slides per format, edit their text and photo focus, preview them. No AI is called. */
@Service
public class SlideComposition {

	static final String PREVIEW_BASE = "/api/v1/render/";

	private final ExportRepository repo;
	private final SlideTemplate template;
	private final Lookbooks lookbooks;
	private final Generation generation;
	private final Stylings stylings;
	private final Analyses analyses;
	private final Wardrobe wardrobe;
	private final Clock clock;
	private final SlideComposer composer = new SlideComposer();

	SlideComposition(ExportRepository repo, SlideTemplate template, Lookbooks lookbooks, Generation generation,
			Stylings stylings, Analyses analyses, Wardrobe wardrobe, Clock clock) {
		this.repo = repo;
		this.template = template;
		this.lookbooks = lookbooks;
		this.generation = generation;
		this.stylings = stylings;
		this.analyses = analyses;
		this.wardrobe = wardrobe;
		this.clock = clock;
	}

	/** Re-composing resets text edits; every look needs a selected, current image. */
	@Transactional
	public List<SlideView> compose(UUID lookbookId) {
		LookbookView lookbook = lookbooks.find(lookbookId).orElseThrow(() -> new NotFoundException("lookbook", lookbookId));
		if (lookbook.status().ordinal() < LookbookStatus.REVIEW.ordinal()) {
			throw new DomainException("NOT_READY_TO_COMPOSE", "finish generating and picking the images first");
		}
		GenerationView gen = generation.view(lookbookId);
		UUID cover = gen.cover().stream().filter(a -> "SELECTED".equals(a.status())).map(a -> a.id()).findFirst()
			.or(() -> gen.cover().stream().map(a -> a.id()).findFirst())
			.orElseThrow(() -> new DomainException("COVER_MISSING", "the cover image is missing"));
		Map<UUID, UUID> selected = new HashMap<>();
		gen.looks().forEach(l -> {
			if (l.selectedAssetId() != null) {
				selected.put(l.outfitId(), l.selectedAssetId());
			}
		});
		List<OutfitView> outfits = stylings.approvedOutfits(lookbookId);
		if (outfits.size() != 6 || outfits.stream().anyMatch(o -> !selected.containsKey(o.id()))) {
			throw new DomainException("LOOK_NOT_SELECTED", "pick an image for every look first");
		}
		GarmentAttributes anchor = analyses.confirmed(lookbook.anchorGarmentId()).orElseThrow().attributes();
		ColorSpec c = anchor.primaryColor();
		var anchorColor = new SlideComposer.Color(c == null ? "" : c.nameKo(), c == null ? "" : c.nameEn(),
				c == null ? "#3B2418" : c.hex());
		List<SlideComposer.Look> looks = outfits.stream().map(o -> new SlideComposer.Look(o.id(), o.position(), o.titleKo(),
				o.titleEn(), o.concept(),
				o.palette().stream().map(p -> new SlideComposer.Color(p.nameKo(), p.nameEn(), p.hex())).toList(),
				o.items().stream().filter(i -> !i.anchor()).map(i -> new SlideComposer.Item(i.slot(), itemName(i))).toList(),
				selected.get(o.id()), o.rationale())).toList();
		var deck = new SlideComposer.Deck(lookbookId, AnchorNames.titleEn(anchor), AnchorNames.nameKo(anchor), anchorColor,
				cover, looks, lookbook.aiDisclosure(), theme(String.valueOf(lookbook.stylePreset())));
		repo.replaceSlides(lookbookId, composer.compose(deck, () -> Ids.newId(clock), clock.instant()));
		if (lookbook.status() == LookbookStatus.REVIEW) {
			lookbooks.advanceTo(lookbookId, LookbookStatus.COMPOSED);
		}
		return slides(lookbookId);
	}

	/** The lookbook's mood picks the page theme; unknown moods use the default. */
	static String theme(String stylePreset) {
		return switch (stylePreset) {
			case "CITY_MINIMAL" -> "minimal";
			case "WEEKEND_CASUAL" -> "workwear";
			default -> "heritage";
		};
	}

	@Transactional(readOnly = true)
	public List<SlideView> slides(UUID lookbookId) {
		return repo.slides(lookbookId).stream().map(SlideComposition::view).toList();
	}

	@Transactional
	public SlideView edit(UUID slideId, Map<String, String> text, Double cropX, Double cropY) {
		Slide slide = repo.slide(slideId).orElseThrow(() -> new NotFoundException("slide", slideId));
		Slide updated = text == null ? slide : slide.editText(text, clock.instant());
		if (cropX != null || cropY != null) {
			updated = updated.withCrop(cropX == null ? slide.cropX() : cropX, cropY == null ? slide.cropY() : cropY,
					clock.instant());
		}
		repo.update(updated);
		return view(updated);
	}

	/** The exact HTML the renderer uses, for the phone's preview iframe. */
	@Transactional(readOnly = true)
	public String previewHtml(UUID slideId) {
		Slide slide = repo.slide(slideId).orElseThrow(() -> new NotFoundException("slide", slideId));
		return template.render(slide, SlideTemplate.Layer.FULL, PREVIEW_BASE,
				slide.assetId() == null ? null : "/api/v1/assets/" + slide.assetId() + "/image");
	}

	private String itemName(OutfitView.Item item) {
		if (item.garmentId() != null) {
			return wardrobe.find(item.garmentId()).map(g -> g.displayName()).orElse("내 옷");
		}
		return item.descriptionKo();
	}

	static SlideView view(Slide s) {
		return new SlideView(s.id(), s.format().name(), s.position(), s.type().name(), s.assetId(), s.cropX(), s.cropY(),
				s.content(), s.contentRevision());
	}

}
