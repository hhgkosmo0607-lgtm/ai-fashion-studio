package com.aifashion.generation.application;

import java.util.List;
import java.util.UUID;

import com.aifashion.generation.api.GenerationView;
import com.aifashion.generation.application.port.GenerationRepository;
import com.aifashion.generation.domain.AssetKind;
import com.aifashion.generation.domain.GeneratedAsset;
import com.aifashion.generation.domain.ModelProfile;
import com.aifashion.jobs.api.JobInput;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;
import com.aifashion.styling.api.OutfitView;
import com.aifashion.styling.api.Stylings;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases: ask for the six looks and the cover, or for another take on one look. */
@Service
public class LookGeneration {

	static final int MAX_IMAGES_PER_LOOK = 6;

	private final GenerationRepository repo;
	private final GenerationInputs inputs;
	private final GenerationQueries queries;
	private final Stylings stylings;
	private final Lookbooks lookbooks;
	private final Jobs jobs;
	private final AssetReview review;

	LookGeneration(GenerationRepository repo, GenerationInputs inputs, GenerationQueries queries, Stylings stylings,
			Lookbooks lookbooks, Jobs jobs, AssetReview review) {
		this.review = review;
		this.repo = repo;
		this.inputs = inputs;
		this.queries = queries;
		this.stylings = stylings;
		this.lookbooks = lookbooks;
		this.jobs = jobs;
	}

	/** Queues an image for every approved look that has no current one, plus the cover. */
	@Transactional
	public GenerationView generateLooks(UUID lookbookId) {
		LookbookView lookbook = inputs.lookbook(lookbookId);
		List<ModelProfile> profiles = repo.profiles(lookbookId);
		if (profiles.isEmpty()) {
			throw new DomainException("MODEL_NOT_APPROVED", "approve a model before generating looks");
		}
		profiles.forEach(ModelProfile::requireApproved);
		List<OutfitView> outfits = stylings.approvedOutfits(lookbookId);
		if (outfits.isEmpty()) {
			throw new DomainException("OUTFITS_NOT_APPROVED", "approve the six outfits first");
		}
		List<GeneratedAsset> assets = repo.assets(lookbookId);
		for (OutfitView outfit : outfits) {
			boolean hasCurrent = assets.stream()
				.anyMatch(a -> outfit.id().equals(a.outfitId()) && a.usable()
						&& Integer.valueOf(outfit.revision()).equals(a.outfitRevision()));
			if (!hasCurrent) {
				inputs.enqueueLook(lookbookId, outfit, List.of(), null);
			}
		}
		if (assets.stream().noneMatch(a -> a.kind() == AssetKind.COVER)) {
			jobs.enqueue(new JobRequest(JobType.GENERATE_COVER, "COVER:" + lookbookId + ":0", lookbookId, "lookbook",
					lookbookId, JobInput.EMPTY, 5, true, null));
		}
		if (lookbook.status() != LookbookStatus.GENERATING) {
			lookbooks.advanceTo(lookbookId, LookbookStatus.GENERATING);
		}
		// nothing was queued after all (every picture is already there): do not wait for a job that does not exist
		review.finishGeneratingIfNothingIsLeft(lookbookId, null);
		return queries.view(lookbookId);
	}

	/** Another take on one look, optionally with the user's note ("손을 주머니에"). */
	@Transactional
	public GenerationView regenerate(UUID lookbookId, UUID outfitId, String note) {
		OutfitView outfit = stylings.outfit(lookbookId, outfitId).orElseThrow(() -> new NotFoundException("outfit", outfitId));
		long taken = repo.assets(lookbookId).stream().filter(a -> outfitId.equals(a.outfitId())).count();
		if (taken >= MAX_IMAGES_PER_LOOK) {
			throw new DomainException("REGENERATION_LIMIT", "this look already has " + taken + " images");
		}
		inputs.enqueueLook(lookbookId, outfit, note == null || note.isBlank() ? List.of() : List.of(note.strip()), null);
		LookbookStatus status = inputs.lookbook(lookbookId).status();
		if (status == LookbookStatus.REVIEW || status == LookbookStatus.COMPOSED || status == LookbookStatus.EXPORTED) {
			lookbooks.advanceTo(lookbookId, LookbookStatus.GENERATING);
		}
		// nothing was queued after all (every picture is already there): do not wait for a job that does not exist
		review.finishGeneratingIfNothingIsLeft(lookbookId, null);
		return queries.view(lookbookId);
	}

}
