package com.aifashion.generation.application;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.aifashion.generation.application.port.GenerationRepository;
import com.aifashion.generation.application.port.ImageGenerationException;
import com.aifashion.generation.application.port.ImageGenerator;
import com.aifashion.generation.domain.AssetKind;
import com.aifashion.generation.domain.AssetStatus;
import com.aifashion.generation.domain.GeneratedAsset;
import com.aifashion.generation.domain.ModelProfile;
import com.aifashion.generation.domain.PromptBuilder;
import com.aifashion.generation.domain.PromptSpec;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobInput;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.platform.Hashes;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;
import com.aifashion.styling.api.OutfitView;
import com.aifashion.styling.api.Stylings;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Job handlers for the three image kinds. Each makes one image, stores the file, and hands the worker the database
 * changes (new asset, review job) to commit together with the job's completion.
 */
@Service
public class ImageGenerationJobs {

	private final GenerationRepository repo;
	private final GenerationInputs inputs;
	private final ImageGenerator generator;
	private final Stylings stylings;
	private final Jobs jobs;
	private final Clock clock;
	private final String imageModel;
	private final PromptBuilder prompts = new PromptBuilder();

	ImageGenerationJobs(GenerationRepository repo, GenerationInputs inputs, ImageGenerator generator, Stylings stylings,
			Jobs jobs, Clock clock, @Value("${app.codex.image-model}") String imageModel) {
		this.repo = repo;
		this.inputs = inputs;
		this.generator = generator;
		this.stylings = stylings;
		this.jobs = jobs;
		this.clock = clock;
		this.imageModel = imageModel;
	}

	public JobOutcome modelReference(JobContext ctx) {
		UUID profileId = ctx.input().uuid("profileId");
		ModelProfile profile = repo.profile(profileId).orElseThrow(() -> new NotFoundException("model profile", profileId));
		Path dir = inputs.work().folder("generation", ctx.jobId(), ctx.attemptNo());
		PromptSpec prompt = prompts.modelReference(profile.appearance(), imageModel, "model.png");
		return generate(prompt, List.of(), dir, "model.png", false,
				(result, id) -> asset(id, profile.lookbookId(), ctx, AssetKind.MODEL_REFERENCE, null, null, profile.id(), null,
						result, prompt));
	}

	public JobOutcome look(JobContext ctx) {
		JobInput in = ctx.input();
		UUID outfitId = in.uuid("outfitId");
		UUID supersedes = in.uuid("supersedes");
		OutfitView outfit = stylings.outfit(ctx.lookbookId(), outfitId).orElseThrow(() -> new NotFoundException("outfit", outfitId));
		LookbookView lookbook = inputs.lookbook(ctx.lookbookId());
		Path dir = inputs.work().folder("generation", ctx.jobId(), ctx.attemptNo());
		Path model = inputs.fetchAsset(inputs.modelFor(lookbook.id(), outfit.modelSlot()).referenceAssetId(), dir.resolve("model.png"));
		Path garment = inputs.fetchGarment(lookbook.anchorGarmentId(), dir.resolve("garment.png"));
		PromptSpec prompt = prompts.outfit(inputs.lookBrief(outfit), inputs.anchorBrief(lookbook.anchorGarmentId()),
				lookbook.stylePreset().scenes(), imageModel, "look.png", in.list("fixHints"));
		return generate(prompt, List.of(model, garment), dir, "look.png", true,
				(result, id) -> asset(id, lookbook.id(), ctx, AssetKind.OUTFIT, outfit.id(), outfit.revision(), null, supersedes,
						result, prompt));
	}

	public JobOutcome cover(JobContext ctx) {
		LookbookView lookbook = inputs.lookbook(ctx.lookbookId());
		Path dir = inputs.work().folder("generation", ctx.jobId(), ctx.attemptNo());
		Path model = inputs.fetchAsset(inputs.modelFor(lookbook.id(), "PRIMARY").referenceAssetId(), dir.resolve("model.png"));
		Path garment = inputs.fetchGarment(lookbook.anchorGarmentId(), dir.resolve("garment.png"));
		PromptSpec prompt = prompts.cover(inputs.anchorBrief(lookbook.anchorGarmentId()), lookbook.stylePreset().scenes(),
				imageModel, "cover.png");
		return generate(prompt, List.of(model, garment), dir, "cover.png", true,
				(result, id) -> asset(id, lookbook.id(), ctx, AssetKind.COVER, null, null, null, null, result, prompt));
	}

	private interface AssetFactory {

		GeneratedAsset create(ImageGenerator.Result result, UUID assetId);

	}

	private JobOutcome generate(PromptSpec prompt, List<Path> references, Path dir, String fileName, boolean review,
			AssetFactory factory) {
		ImageGenerator.Result result;
		try {
			result = generator.generate(prompt, references, dir, fileName);
		}
		catch (ImageGenerationException e) {
			return JobOutcome.failed(e.kind(), e.code(), e.getMessage(), e.attempt());
		}
		GeneratedAsset asset = factory.create(result, Ids.newId(clock));
		// the file goes to storage first under a fresh key; if the commit below never happens it is an unused file,
		// never a second asset
		inputs.work().keep(result.image(), asset.storageKey());
		return JobOutcome.succeeded(result.attempt()).withCommit(() -> {
			repo.insert(asset);
			if (review) {
				jobs.enqueue(new JobRequest(JobType.EVALUATE_ASSET, "EVAL:" + asset.id(), asset.lookbookId(), "asset",
						asset.id(), JobInput.EMPTY, 15, false, null));
			}
		});
	}

	private GeneratedAsset asset(UUID id, UUID lookbookId, JobContext ctx, AssetKind kind, UUID outfitId,
			Integer outfitRevision, UUID profileId, UUID supersedes, ImageGenerator.Result result, PromptSpec prompt) {
		return new GeneratedAsset(id, lookbookId, ctx.jobId(), kind, outfitId, outfitRevision, profileId,
				repo.assets(lookbookId).size() + 1, supersedes, GenerationInputs.storageKey(lookbookId, id),
				Hashes.sha256(inputs.work().read(result.image())), result.width(), result.height(), prompt, AssetStatus.CANDIDATE,
				false, null, supersedes != null, clock.instant(), clock.instant());
	}

}
