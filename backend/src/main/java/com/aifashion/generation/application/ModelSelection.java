package com.aifashion.generation.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.aifashion.generation.api.GenerationView;
import com.aifashion.generation.application.port.GenerationRepository;
import com.aifashion.generation.domain.AppearanceSpec;
import com.aifashion.generation.domain.AssetKind;
import com.aifashion.generation.domain.AssetSelection;
import com.aifashion.generation.domain.GeneratedAsset;
import com.aifashion.generation.domain.ModelProfile;
import com.aifashion.generation.domain.Presentation;
import com.aifashion.jobs.api.JobInput;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.lookbook.api.GenderMode;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.platform.DomainException;
import com.aifashion.platform.id.Ids;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases: create the lookbook's model candidates, and approve one of them (M1, M2). */
@Service
public class ModelSelection {

	static final int MODEL_CANDIDATES = 2;

	private final GenerationRepository repo;
	private final GenerationInputs inputs;
	private final GenerationQueries queries;
	private final Lookbooks lookbooks;
	private final Jobs jobs;
	private final Clock clock;

	ModelSelection(GenerationRepository repo, GenerationInputs inputs, GenerationQueries queries, Lookbooks lookbooks,
			Jobs jobs, Clock clock) {
		this.repo = repo;
		this.inputs = inputs;
		this.queries = queries;
		this.lookbooks = lookbooks;
		this.jobs = jobs;
		this.clock = clock;
	}

	@Transactional
	public GenerationView startModel(UUID lookbookId) {
		LookbookView lookbook = inputs.lookbook(lookbookId);
		if (lookbook.status() != LookbookStatus.OUTFITS_APPROVED && lookbook.status() != LookbookStatus.MODEL_READY) {
			throw new DomainException("OUTFITS_NOT_APPROVED", "approve the six outfits first");
		}
		List<ModelProfile> profiles = new ArrayList<>(repo.profiles(lookbookId));
		if (profiles.isEmpty()) {
			for (var slot : slotsFor(lookbook.genderMode())) {
				Presentation presentation = lookbook.genderMode() == GenderMode.FEMALE || slot == ModelProfile.Slot.SECONDARY
						? Presentation.FEMALE : Presentation.MALE;
				var profile = ModelProfile.draft(Ids.newId(clock), lookbookId, slot,
						AppearanceSpec.random(presentation, clock.millis() + slot.ordinal()), clock.instant());
				repo.insert(profile);
				profiles.add(profile);
			}
		}
		for (ModelProfile profile : profiles) {
			if (profile.status() == ModelProfile.Status.APPROVED) {
				continue;
			}
			profile.startGenerating(clock.instant());
			repo.update(profile);
			long existing = repo.assets(lookbookId).stream().filter(a -> profile.id().equals(a.modelProfileId())).count();
			for (int i = 0; i < MODEL_CANDIDATES; i++) {
				jobs.enqueue(new JobRequest(JobType.GENERATE_MODEL_REF, "MODEL:" + profile.id() + ":" + (existing + i),
						lookbookId, "model_profile", null, JobInput.of("profileId", profile.id()), 20, true, null));
			}
		}
		return queries.view(lookbookId);
	}

	@Transactional
	public GenerationView approveModel(UUID assetId) {
		GeneratedAsset asset = inputs.asset(assetId);
		if (asset.kind() != AssetKind.MODEL_REFERENCE) {
			throw new DomainException("NOT_A_MODEL_IMAGE", "this image is not a model candidate");
		}
		ModelProfile profile = repo.profile(asset.modelProfileId()).orElseThrow();
		AssetSelection.choose(asset, repo.assets(profile.lookbookId()), clock.instant()).forEach(repo::update);
		profile.approve(asset.id(), clock.instant());
		repo.update(profile);
		if (repo.profiles(profile.lookbookId()).stream().allMatch(p -> p.status() == ModelProfile.Status.APPROVED)) {
			lookbooks.advanceTo(profile.lookbookId(), LookbookStatus.MODEL_READY);
		}
		return queries.view(profile.lookbookId());
	}

	private static List<ModelProfile.Slot> slotsFor(GenderMode mode) {
		return mode == GenderMode.UNISEX ? List.of(ModelProfile.Slot.PRIMARY, ModelProfile.Slot.SECONDARY)
				: List.of(ModelProfile.Slot.PRIMARY);
	}

}
