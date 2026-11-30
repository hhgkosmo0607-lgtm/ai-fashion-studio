package com.aifashion.generation.application;

import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.aifashion.analysis.api.Analyses;
import com.aifashion.analysis.api.AnalysisView;
import com.aifashion.analysis.api.ColorSpec;
import com.aifashion.generation.application.port.GenerationRepository;
import com.aifashion.generation.domain.AssetKind;
import com.aifashion.generation.domain.AssetSelection;
import com.aifashion.generation.domain.GeneratedAsset;
import com.aifashion.generation.domain.PromptBuilder;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobType;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.quality.api.EvaluationInput;
import com.aifashion.quality.api.EvaluationResult;
import com.aifashion.quality.api.Quality;
import com.aifashion.quality.api.QualityException;
import com.aifashion.quality.api.Verdict;
import com.aifashion.styling.api.OutfitView;
import com.aifashion.styling.api.Stylings;

import org.springframework.stereotype.Service;

/**
 * Job handler for the automatic review of a new image: record the verdict, select a PASS when nothing is chosen yet
 * (GA3), retry a FAIL once with fix instructions, and move the lookbook to REVIEW when everything has been reviewed.
 */
@Service
public class AssetReview {

	private final GenerationRepository repo;
	private final GenerationInputs inputs;
	private final Quality quality;
	private final Stylings stylings;
	private final Analyses analyses;
	private final Lookbooks lookbooks;
	private final Clock clock;

	AssetReview(GenerationRepository repo, GenerationInputs inputs, Quality quality, Stylings stylings, Analyses analyses,
			Lookbooks lookbooks, Clock clock) {
		this.repo = repo;
		this.inputs = inputs;
		this.quality = quality;
		this.stylings = stylings;
		this.analyses = analyses;
		this.lookbooks = lookbooks;
		this.clock = clock;
	}

	public JobOutcome evaluate(JobContext ctx) {
		GeneratedAsset asset = inputs.asset(ctx.targetId());
		LookbookView lookbook = inputs.lookbook(asset.lookbookId());
		Path dir = inputs.work().folder("review", ctx.jobId(), ctx.attemptNo());
		Path image = inputs.fetchAsset(asset.id(), dir.resolve("image.png"));
		String modelSlot = asset.outfitId() == null ? "PRIMARY"
				: stylings.outfit(lookbook.id(), asset.outfitId()).map(OutfitView::modelSlot).orElse("PRIMARY");
		Path model = inputs.fetchAsset(inputs.modelFor(lookbook.id(), modelSlot).referenceAssetId(), dir.resolve("model.png"));
		Path garment = inputs.fetchGarment(lookbook.anchorGarmentId(), dir.resolve("garment.png"));
		AnalysisView anchor = analyses.confirmed(lookbook.anchorGarmentId()).orElseThrow();
		ColorSpec color = anchor.attributes().primaryColor();
		String outfitText = asset.outfitId() == null ? "magazine cover portrait in the hero garment"
				: stylings.outfit(lookbook.id(), asset.outfitId())
					.map(o -> PromptBuilder.summarize(inputs.lookBrief(o)))
					.orElse("");
		EvaluationResult result;
		try {
			result = quality.evaluate(new EvaluationInput(asset.id(), image, model, garment, anchor.attributes().subtype(),
					color == null ? null : color.hex(), anchor.attributes().material(), anchor.attributes().details(),
					outfitText, lookbook.stylePreset().scenes(), asset.kind() == AssetKind.OUTFIT));
		}
		catch (QualityException e) {
			return JobOutcome.failed(e.kind(), e.code(), e.getMessage(), e.attempt());
		}
		return JobOutcome.succeeded(result.attempt()).withCommit(() -> afterReview(asset.id(), result, ctx.jobId()));
	}

	/**
	 * A picture job ended without a result (JobHandler#abandoned). A picture that could not be judged counts as looked
	 * at, with a warning, so a person decides; and the lookbook leaves GENERATING once nothing else is on its way, with
	 * whatever is missing left to be asked for again.
	 */
	public void jobEnded(JobContext ctx) {
		if (ctx.type() == JobType.EVALUATE_ASSET) {
			repo.asset(ctx.targetId()).filter(a -> a.autoVerdict() == null).ifPresent(a -> {
				a.recordVerdict(GeneratedAsset.AutoVerdict.WARN, clock.instant());
				repo.update(a);
			});
		}
		if (ctx.lookbookId() != null) {
			finishGeneratingIfNothingIsLeft(ctx.lookbookId(), ctx.jobId());
		}
	}

	private void afterReview(UUID assetId, EvaluationResult result, UUID reviewJob) {
		GeneratedAsset asset = inputs.asset(assetId);
		asset.recordVerdict(GeneratedAsset.AutoVerdict.valueOf(result.verdict().name()), clock.instant());
		repo.update(asset);
		if (result.verdict() == Verdict.PASS && asset.usable()
				&& AssetSelection.nothingSelectedFor(asset, repo.assets(asset.lookbookId()))) {
			AssetSelection.choose(asset, repo.assets(asset.lookbookId()), clock.instant()).forEach(repo::update);
		}
		if (result.verdict() == Verdict.FAIL && asset.kind() == AssetKind.OUTFIT && asset.claimAutoRegeneration(clock.instant())) {
			repo.update(asset);
			stylings.outfit(asset.lookbookId(), asset.outfitId())
				.filter(o -> Integer.valueOf(o.revision()).equals(asset.outfitRevision()))
				.ifPresent(o -> inputs.enqueueLook(asset.lookbookId(), o, retryHints(result), asset.id()));
		}
		finishGeneratingIfNothingIsLeft(asset.lookbookId(), reviewJob);
	}

	/**
	 * GENERATING → REVIEW once no picture is being made or judged any more. It used to wait for "every look and the
	 * cover have a judged picture": a job that failed for good then kept the lookbook in GENERATING for ever, and a
	 * picture that had just failed its review counted as done while its automatic second take was still queued.
	 *
	 * @param finishingJob the job whose end is being recorded right now; it is still marked running
	 */
	void finishGeneratingIfNothingIsLeft(UUID lookbookId, UUID finishingJob) {
		if (inputs.lookbook(lookbookId).status() == LookbookStatus.GENERATING && inputs.picturesOnTheWay(lookbookId,
				finishingJob, java.util.EnumSet.of(JobType.GENERATE_OUTFIT_IMAGE, JobType.GENERATE_COVER, JobType.EVALUATE_ASSET)) == 0) {
			lookbooks.advanceTo(lookbookId, LookbookStatus.REVIEW);
		}
	}

	/**
	 * The judge's own hints are about what it noticed; failed hard rules get a fixed instruction as well, because the
	 * judge often does not mention them (e.g. feet touching the bottom edge).
	 */
	static List<String> retryHints(EvaluationResult result) {
		List<String> hints = new ArrayList<>();
		result.scores().forEach((id, score) -> {
			if (!score.hard() || score.passed()) {
				return;
			}
			switch (id) {
				case "K1" -> hints.add("show the whole figure: shoes must end at about 85% of the image height with empty floor below");
				case "M1" -> hints.add("keep exactly the same face, hair and build as Image 1");
				case "T0" -> hints.add("absolutely no text, letters, logos or labels anywhere");
				case "C1" -> hints.add("match the garment color of Image 2 exactly, no color grading on the garment");
				case "M2" -> hints.add("natural hands with five fingers, hands relaxed or in pockets");
				default -> {
				}
			}
		});
		result.fixHints().stream().limit(3).forEach(hints::add);
		return hints;
	}

}
