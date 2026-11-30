package com.aifashion.styling.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.analysis.api.AnalysisView;
import com.aifashion.analysis.api.Analyses;
import com.aifashion.analysis.api.SizeCharts;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;
import com.aifashion.styling.api.OutfitRevised;
import com.aifashion.styling.api.OutfitView;
import com.aifashion.styling.api.StylingView;
import com.aifashion.styling.api.Stylings;
import com.aifashion.styling.application.port.StylingRepository;
import com.aifashion.styling.domain.Outfit;
import com.aifashion.styling.domain.OutfitDraft;
import com.aifashion.styling.domain.OutfitItem;
import com.aifashion.styling.domain.LayeringCheck;
import com.aifashion.styling.domain.OutfitSelectionPolicy;
import com.aifashion.styling.domain.OutfitStatus;
import com.aifashion.styling.domain.SelectionViolation;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.StylingMode;
import com.aifashion.styling.domain.StylingRequest;
import com.aifashion.styling.domain.Thickness;
import com.aifashion.styling.domain.WardrobeCapacity;
import com.aifashion.styling.domain.WardrobeSnapshot;
import com.aifashion.wardrobe.api.OwnershipStatus;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
/** Use cases: start a styling round, revise or approve outfits, read them. The AI call runs in {@link StylingJobs}. */
public class StylingService implements Stylings {

	private final StylingRepository stylings;
	private final Lookbooks lookbooks;
	private final Analyses analyses;
	private final SizeCharts sizeCharts;
	private final Wardrobe wardrobe;
	private final Jobs jobs;
	private final Clock clock;
	private final ApplicationEventPublisher events;
	private final OutfitSelectionPolicy policy = new OutfitSelectionPolicy();
	private final WardrobeCapacity capacity = new WardrobeCapacity();
	private final LayeringCheck layering = new LayeringCheck();

	StylingService(StylingRepository stylings, Lookbooks lookbooks, Analyses analyses, SizeCharts sizeCharts, Wardrobe wardrobe, Jobs jobs,
			ApplicationEventPublisher events, Clock clock) {
		this.stylings = stylings;
		this.lookbooks = lookbooks;
		this.analyses = analyses;
		this.sizeCharts = sizeCharts;
		this.wardrobe = wardrobe;
		this.jobs = jobs;
		this.events = events;
		this.clock = clock;
	}

	/** Starts a new styling revision: earlier outfits stay in history, the new six replace them in the UI. */
	@Transactional
	public StylingView start(UUID lookbookId, StylingMode mode, boolean includeWishlist, String userNotes) {
		LookbookView lookbook = lookbooks.find(lookbookId).orElseThrow(() -> new NotFoundException("lookbook", lookbookId));
		AnalysisView anchorAnalysis = analyses.confirmed(lookbook.anchorGarmentId())
			.orElseThrow(() -> new DomainException("ANCHOR_NOT_CONFIRMED", "confirm the anchor garment's analysis first"));
		if (mode == StylingMode.WARDROBE
				&& capacity.check(snapshot(), lookbook.anchorGarmentId(), includeWishlist) instanceof WardrobeCapacity.Result.Insufficient i) {
			throw new DomainException("WARDROBE_INSUFFICIENT",
					"not enough garments for 6 outfits; add: " + String.join(", ", i.missing()));
		}
		stylings.active(lookbookId).ifPresent(previous -> {
			previous.retire(clock.instant());
			stylings.update(previous);
		});
		var request = StylingRequest.open(Ids.newId(clock), lookbookId, stylings.nextRevision(lookbookId), mode,
				lookbook.anchorGarmentId(), anchorAnalysis.id(), includeWishlist, userNotes, clock.instant());
		stylings.insert(request);
		var job = jobs.enqueue(new JobRequest(JobType.SUGGEST_OUTFITS, "STYLE:" + request.id(), lookbookId,
				"styling_request", request.id(), null, 5, false, null));
		request.attachJob(job.id());
		stylings.update(request);
		lookbooks.advanceTo(lookbookId, LookbookStatus.STYLING);
		return view(stylings.findById(request.id()).orElseThrow());
	}

	List<SelectionViolation> validate(List<OutfitDraft> drafts, WardrobeSnapshot wardrobeNow, StylingRequest r) {
		return policy.validate(drafts, wardrobeNow, r.mode(), r.anchorGarmentId(), r.includeWishlist());
	}

	@Override
	@Transactional
	public StylingView startAiFree(UUID lookbookId, String userNotes) {
		return start(lookbookId, StylingMode.AI_FREE, false, userNotes);
	}

	@Override
	@Transactional
	public StylingView approveAll(UUID lookbookId) {
		return approve(lookbookId, List.of());
	}

	/** The user swapped items in one outfit (S5). The full set of six is re-checked so P8 still holds. */
	@Transactional
	public StylingView revise(UUID lookbookId, int position, List<OutfitItem> items) {
		StylingRequest request = active(lookbookId);
		Outfit current = request.outfits().stream().filter(o -> o.position() == position).findFirst()
			.orElseThrow(() -> new DomainException("OUTFIT_NOT_FOUND", "no outfit at position " + position));
		OutfitDraft revised = current.content().withItems(items);
		List<OutfitDraft> all = new ArrayList<>(request.outfits().stream()
			.filter(o -> o.position() != position)
			.map(Outfit::content)
			.toList());
		all.add(revised);
		var violations = validate(all, snapshot(), request).stream().filter(v -> v.position() == position).toList();
		if (!violations.isEmpty()) {
			throw new DomainException(violations.getFirst().code(), violations.getFirst().detail());
		}
		var outfit = request.revise(position, revised, clock.instant());
		stylings.update(request);
		events.publishEvent(new OutfitRevised(lookbookId, outfit.id(), outfit.revision()));
		LookbookView lookbook = lookbooks.find(lookbookId).orElseThrow();
		if (lookbook.status() != LookbookStatus.STYLING) {
			lookbooks.advanceTo(lookbookId, LookbookStatus.STYLING);
		}
		return view(stylings.findById(request.id()).orElseThrow());
	}

	@Transactional
	public StylingView approve(UUID lookbookId, List<Integer> positions) {
		StylingRequest request = active(lookbookId);
		List<Integer> targets = positions == null || positions.isEmpty()
				? request.outfits().stream().map(Outfit::position).toList() : positions;
		targets.forEach(p -> request.approve(p, clock.instant()));
		stylings.update(request);
		if (request.allApproved()) {
			lookbooks.advanceTo(lookbookId, LookbookStatus.OUTFITS_APPROVED);
		}
		return view(stylings.findById(request.id()).orElseThrow());
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<StylingView> current(UUID lookbookId) {
		return stylings.active(lookbookId).map(this::view);
	}

	@Override
	@Transactional(readOnly = true)
	public List<OutfitView> approvedOutfits(UUID lookbookId) {
		WardrobeSnapshot wardrobeNow = snapshot();
		return stylings.active(lookbookId).stream()
			.flatMap(r -> r.outfits().stream())
			.filter(o -> o.status() == OutfitStatus.APPROVED)
			.sorted(Comparator.comparingInt(Outfit::position))
			.map(o -> outfitView(o, wardrobeNow))
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<OutfitView> outfit(UUID lookbookId, UUID outfitId) {
		return stylings.active(lookbookId).stream()
			.flatMap(r -> r.outfits().stream())
			.filter(o -> o.id().equals(outfitId))
			.map(o -> outfitView(o, snapshot()))
			.findFirst();
	}

	private StylingRequest active(UUID lookbookId) {
		return stylings.active(lookbookId).orElseThrow(() -> new NotFoundException("styling of lookbook", lookbookId));
	}

	/** Active garments with their confirmed analysis, described in a line the AI can work with. */
	WardrobeSnapshot snapshot() {
		List<WardrobeSnapshot.Entry> entries = new ArrayList<>();
		for (var g : wardrobe.activeGarments()) {
			if (g.category() == null) {
				continue;
			}
			var analysis = analyses.confirmed(g.id());
			String description = analysis
				.map(a -> {
					var at = a.attributes();
					var color = at.primaryColor();
					return (color == null ? "" : color.nameEn() + " ") + at.subtype() + ", " + at.material()
							+ (at.pattern() == null || at.pattern().isBlank() ? "" : ", " + at.pattern());
				})
				.orElse(g.displayName());
			var fit = sizeCharts.confirmed(g.id()).stream()
				.filter(chart -> chart.ownedSize() != null)
				.flatMap(chart -> chart.rows().stream().filter(row -> chart.ownedSize().equals(row.label())))
				.findFirst()
				.map(row -> new WardrobeSnapshot.Fit(row.cm(), analysis
					.map(a -> Thickness.of(Slot.of(g.category()), a.attributes().subtype(), a.attributes().material(),
							String.join(" ", a.attributes().details())))
					.orElse(Thickness.of(Slot.of(g.category())))))
				.orElse(null);
			if (fit != null) {
				for (String key : List.of("CHEST", "SHOULDER", "LENGTH")) {
					Double value = fit.cm().get(key);
					if (value != null) {
						String amount = value == Math.rint(value) ? Long.toString(value.longValue()) : value.toString();
						description += ", " + key.toLowerCase() + " " + amount + "cm" + (key.equals("CHEST") ? " flat" : "");
					}
				}
			}
			entries.add(new WardrobeSnapshot.Entry(g.id(), Slot.of(g.category()), g.ownership() == OwnershipStatus.OWNED,
					false, g.displayName(), description, fit));
		}
		return new WardrobeSnapshot(entries);
	}

	StylingView view(StylingRequest r) {
		var s = r.snapshot();
		var wardrobeNow = snapshot();
		return new StylingView(s.id(), s.lookbookId(), s.revision(), s.mode().name(), s.includeWishlist(), s.userNotes(),
				s.status().name(), s.notice(), s.jobId(), s.outfits().stream().map(o -> outfitView(o, wardrobeNow)).toList());
	}

	OutfitView outfitView(Outfit o, WardrobeSnapshot wardrobeNow) {
		OutfitDraft c = o.content();
		return new OutfitView(o.id(), c.position(), c.titleKo(), c.titleEn(), c.concept(), c.modelSlot().name(),
				o.status().name(), o.revision(), o.assetsStale(),
				c.items().stream().map(i -> i.fromWardrobe()
						? new OutfitView.Item(i.slot().name(), i.garmentId(), i.anchor(), null, null, null, null, null)
						: new OutfitView.Item(i.slot().name(), null, false, i.suggestion().descriptionKo(),
								i.suggestion().descriptionEn(), i.suggestion().colorNameKo(), i.suggestion().hex(),
								i.suggestion().material()))
					.toList(),
				c.palette().stream().map(p -> new OutfitView.Color(p.nameKo(), p.nameEn(), p.hex())).toList(),
				c.rationale(), layering.check(c.items(), wardrobeNow).stream()
					.map(n -> new OutfitView.Layering(n.innerGarmentId(), n.outerGarmentId(), n.verdict().name(),
							n.reasons(), n.notes()))
					.toList());
	}

}
