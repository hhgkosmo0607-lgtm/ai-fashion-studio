package com.aifashion.generation.application;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.aifashion.analysis.api.Analyses;
import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.generation.application.port.GenerationRepository;
import com.aifashion.generation.domain.GeneratedAsset;
import com.aifashion.generation.domain.ModelProfile;
import com.aifashion.generation.domain.PromptBuilder;
import com.aifashion.jobs.api.JobInput;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.storage.WorkArea;
import com.aifashion.styling.api.OutfitView;
import com.aifashion.wardrobe.api.Wardrobe;

import org.springframework.stereotype.Component;

/**
 * Reads what the generation use cases need from other modules and turns it into prompt inputs and local files.
 * Shared lookups only; no decisions are made here.
 */
@Component
class GenerationInputs {

	private final GenerationRepository repo;
	private final Lookbooks lookbooks;
	private final Analyses analyses;
	private final Wardrobe wardrobe;
	private final Jobs jobs;
	private final WorkArea work;

	GenerationInputs(GenerationRepository repo, Lookbooks lookbooks, Analyses analyses, Wardrobe wardrobe, Jobs jobs,
			WorkArea work) {
		this.repo = repo;
		this.lookbooks = lookbooks;
		this.analyses = analyses;
		this.wardrobe = wardrobe;
		this.jobs = jobs;
		this.work = work;
	}

	/** The jobs that make or judge a lookbook's pictures. */
	static final java.util.Set<JobType> PICTURE_JOBS = java.util.EnumSet.of(JobType.GENERATE_MODEL_REF,
			JobType.GENERATE_OUTFIT_IMAGE, JobType.GENERATE_COVER, JobType.EVALUATE_ASSET);

	/** How many of those are still on their way: queued, running, or waiting for the plan's limit to reset. */
	long picturesOnTheWay(UUID lookbookId, UUID exceptJob, java.util.Set<JobType> types) {
		return jobs.forLookbook(lookbookId).stream()
			.filter(j -> types.contains(j.type()) && !j.id().equals(exceptJob))
			.filter(j -> j.status() != com.aifashion.jobs.api.JobStatus.SUCCEEDED
					&& j.status() != com.aifashion.jobs.api.JobStatus.FAILED
					&& j.status() != com.aifashion.jobs.api.JobStatus.CANCELLED)
			.count();
	}

	LookbookView lookbook(UUID id) {
		return lookbooks.find(id).orElseThrow(() -> new NotFoundException("lookbook", id));
	}

	GeneratedAsset asset(UUID id) {
		return repo.asset(id).orElseThrow(() -> new NotFoundException("image", id));
	}

	/** M2: the approved model for the outfit's slot (PRIMARY unless the lookbook is unisex). */
	ModelProfile modelFor(UUID lookbookId, String modelSlot) {
		var slot = ModelProfile.Slot.valueOf(modelSlot == null ? "PRIMARY" : modelSlot);
		List<ModelProfile> profiles = repo.profiles(lookbookId);
		ModelProfile profile = profiles.stream().filter(p -> p.slot() == slot).findFirst()
			.orElse(profiles.stream().findFirst().orElseThrow(() -> new DomainException("MODEL_NOT_APPROVED", "no model yet")));
		profile.requireApproved();
		return profile;
	}

	PromptBuilder.AnchorBrief anchorBrief(UUID garmentId) {
		var a = analyses.confirmed(garmentId)
			.orElseThrow(() -> new DomainException("ANCHOR_NOT_CONFIRMED", "anchor analysis missing"))
			.attributes();
		ColorSpec c = a.primaryColor();
		return new PromptBuilder.AnchorBrief(a.category().name(), a.subtype(), c == null ? "" : c.nameEn(), c == null ? "" : c.hex(), a.material(),
				a.pattern(), a.details());
	}

	PromptBuilder.LookBrief lookBrief(OutfitView o) {
		List<String> others = new ArrayList<>();
		for (OutfitView.Item item : o.items()) {
			if (item.anchor()) {
				continue;
			}
			String what = item.garmentId() != null
					? analyses.confirmed(item.garmentId()).map(a -> {
						var c = a.attributes().primaryColor();
						return (c == null ? "" : c.nameEn() + " ") + a.attributes().subtype() + ", " + a.attributes().material();
					}).orElse("a garment from the wardrobe")
					: item.descriptionEn() + (item.hex() == null ? "" : " (" + item.hex() + ")");
			others.add(item.slot().toLowerCase().replace('_', ' ') + ": " + what);
		}
		return new PromptBuilder.LookBrief(o.position(), o.titleEn(), others,
				o.palette().stream().map(OutfitView.Color::nameEn).toList());
	}

	/** Queues one more image for a look; {@code supersedes} marks an automatic retry of a failed image. */
	void enqueueLook(UUID lookbookId, OutfitView outfit, List<String> fixHints, UUID supersedes) {
		long seq = repo.assets(lookbookId).stream().filter(a -> outfit.id().equals(a.outfitId())).count();
		JobInput input = JobInput.of("outfitId", outfit.id()).with("fixHints", fixHints);
		if (supersedes != null) {
			input = input.with("supersedes", supersedes);
		}
		jobs.enqueue(new JobRequest(JobType.GENERATE_OUTFIT_IMAGE, "LOOK:" + outfit.id() + ":" + outfit.revision() + ":" + seq,
				lookbookId, "outfit", outfit.id(), input, 10, true, null));
	}

	Path fetchAsset(UUID assetId, Path target) {
		return work.fetch(asset(assetId).storageKey(), target);
	}

	Path fetchGarment(UUID garmentId, Path target) {
		var garment = wardrobe.find(garmentId).orElseThrow(() -> new NotFoundException("garment", garmentId));
		var ref = wardrobe.image(garment.primaryImageId()).orElseThrow();
		return work.fetch(ref.storageKey(), target);
	}

	WorkArea work() {
		return work;
	}

	static String storageKey(UUID lookbookId, UUID assetId) {
		return "lookbooks/" + lookbookId + "/assets/" + assetId + ".png";
	}

}
