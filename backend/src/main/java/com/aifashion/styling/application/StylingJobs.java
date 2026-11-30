package com.aifashion.styling.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.aifashion.analysis.api.Analyses;
import com.aifashion.analysis.api.AnalysisView;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobType;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.lookbook.api.Lookbooks;
import com.aifashion.platform.NotFoundException;
import com.aifashion.platform.id.Ids;
import com.aifashion.styling.application.port.OutfitSuggester;
import com.aifashion.styling.application.port.StylingRepository;
import com.aifashion.styling.application.port.SuggesterException;
import com.aifashion.styling.domain.OutfitDraft;
import com.aifashion.styling.domain.SelectionViolation;
import com.aifashion.styling.domain.StylingRequest;
import com.aifashion.styling.domain.WardrobeCapacity;
import com.aifashion.styling.domain.WardrobeSnapshot;

import org.springframework.stereotype.Service;

/**
 * Job handler: ask the model for six outfits, check them against the policy, ask once more with the broken rules,
 * keep what passes. Both calls go to the cost ledger.
 */
@Service
class StylingJobs implements JobHandler {

	private final StylingRepository stylings;
	private final StylingService service;
	private final OutfitSuggester suggester;
	private final Lookbooks lookbooks;
	private final Analyses analyses;
	private final Clock clock;

	StylingJobs(StylingRepository stylings, StylingService service, OutfitSuggester suggester, Lookbooks lookbooks,
			Analyses analyses, Clock clock) {
		this.stylings = stylings;
		this.service = service;
		this.suggester = suggester;
		this.lookbooks = lookbooks;
		this.analyses = analyses;
		this.clock = clock;
	}

	@Override
	public JobType type() {
		return JobType.SUGGEST_OUTFITS;
	}

	/** The suggestion ended without a result: the request stops showing as being worked on. */
	@Override
	public void abandoned(JobContext context, String code) {
		stylings.findById(context.targetId()).filter(r -> r.status() == StylingRequest.Status.SUGGESTING).ifPresent(r -> {
			r.fail(code, clock.instant());
			stylings.update(r);
		});
	}

	@Override
	public JobOutcome handle(JobContext context) {
		StylingRequest request = stylings.findById(context.targetId())
			.orElseThrow(() -> new NotFoundException("styling request", context.targetId()));
		if (request.status() != StylingRequest.Status.SUGGESTING) {
			return JobOutcome.succeeded();
		}
		LookbookView lookbook = lookbooks.find(request.lookbookId()).orElseThrow();
		AnalysisView anchor = analyses.confirmed(request.anchorGarmentId()).orElseThrow();
		WardrobeSnapshot wardrobeNow = service.snapshot();
		var base = new OutfitSuggester.Request(request.anchorGarmentId(), anchor.attributes(), request.mode(),
				lookbook.stylePreset(), lookbook.genderMode(), wardrobeNow, request.userNotes(), List.of());
		List<AttemptRecord> calls = new ArrayList<>();
		try {
			var first = suggester.suggest(base);
			calls.add(first.attempt());
			List<OutfitDraft> drafts = first.drafts();
			List<SelectionViolation> violations = service.validate(drafts, wardrobeNow, request);
			if (!violations.isEmpty()) {
				// one retry with the list of broken rules (IMAGE-PIPELINE §2.3); what still breaks a rule is dropped
				var second = suggester.suggest(new OutfitSuggester.Request(base.anchorGarmentId(), base.anchor(), base.mode(),
						base.preset(), base.genderMode(), base.wardrobe(), base.userNotes(), violations));
				calls.add(second.attempt());
				drafts = second.drafts();
				violations = service.validate(drafts, wardrobeNow, request);
			}
			Set<Integer> broken = violations.stream().map(SelectionViolation::position).collect(Collectors.toSet());
			Map<Integer, OutfitDraft> valid = new LinkedHashMap<>();
			drafts.stream().filter(d -> !broken.contains(d.position())).forEach(d -> valid.putIfAbsent(d.position(), d));
			String notice = valid.size() < WardrobeCapacity.OUTFITS
					? "코디 " + (WardrobeCapacity.OUTFITS - valid.size()) + "개는 규칙에 맞지 않아 뺐습니다: "
							+ violations.stream().map(SelectionViolation::code).distinct().collect(Collectors.joining(", "))
					: null;
			return JobOutcome.succeeded(calls).withCommit(() -> {
				StylingRequest fresh = stylings.findById(request.id()).orElseThrow();
				fresh.accept(List.copyOf(valid.values()), notice, () -> Ids.newId(clock), clock.instant());
				stylings.update(fresh);
			});
		}
		catch (SuggesterException e) {
			// the first call may have succeeded and been paid for even when the retry failed
			calls.add(e.attempt());
			return JobOutcome.failed(e.kind(), e.code(), e.getMessage(), calls);
		}
	}

}
