package com.aifashion.styling.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobType;
import com.aifashion.platform.NotFoundException;
import com.aifashion.styling.application.port.ClosetRepository;
import com.aifashion.styling.application.port.ClosetSuggester;
import com.aifashion.styling.application.port.SuggesterException;
import com.aifashion.styling.application.port.WeatherForecast;
import com.aifashion.styling.domain.ClosetLook;
import com.aifashion.styling.domain.ClosetPolicy;
import com.aifashion.styling.domain.ClosetSet;
import com.aifashion.styling.domain.SelectionViolation;
import com.aifashion.styling.domain.WardrobeSnapshot;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Job handler for closet sets: the rule engine first where the settings say so ({@link ClosetRules}), else ask the
 * model, check every look, ask once more with the broken rules, keep what passes. Both calls go to the cost ledger
 * (the same pattern as {@link StylingJobs}).
 */
@Service
class ClosetJobs implements JobHandler {

	/** A morning look is not one recommended or worn in the last three days (PLAN §0.1). */
	static final int AVOID_DAYS = 3;

	/** Who makes the morning look: the rule engine (SR-4) or the AI as before; kept to compare the two (SR-5). */
	enum TodayEngine { RULES, AI }

	/** Who picks the midday "살 만한 것": the rule engine (SR-6) or the AI as before. */
	enum PickEngine { RULES, AI }

	/** Who makes "코디 짜기" when its notes are empty or name only an occasion: the rule engine (SR-7) or the AI. */
	enum RequestEngine { RULES, AI }

	private final ClosetRepository sets;
	private final ClosetSuggester suggester;
	private final StylingService styling;
	private final WeatherForecast weather;
	private final ClosetRules rules;
	private final ClosetPolicy policy = new ClosetPolicy();
	private final Clock clock;
	private final ZoneId zone;
	private final TodayEngine todayEngine;
	private final PickEngine pickEngine;
	private final RequestEngine requestEngine;

	ClosetJobs(ClosetRepository sets, ClosetSuggester suggester, StylingService styling, WeatherForecast weather,
			ClosetRules rules, Clock clock,
			@Value("${app.closet.zone:Asia/Seoul}") ZoneId zone,
			@Value("${app.closet.today-engine:RULES}") TodayEngine todayEngine,
			@Value("${app.closet.pick-engine:RULES}") PickEngine pickEngine,
			@Value("${app.closet.request-engine:RULES}") RequestEngine requestEngine) {
		this.sets = sets;
		this.suggester = suggester;
		this.styling = styling;
		this.weather = weather;
		this.rules = rules;
		this.clock = clock;
		this.zone = zone;
		this.todayEngine = todayEngine;
		this.pickEngine = pickEngine;
		this.requestEngine = requestEngine;
	}

	@Override
	public JobType type() {
		return JobType.SUGGEST_CLOSET_LOOKS;
	}

	@Override
	public void abandoned(JobContext context, String code) {
		sets.findById(context.targetId()).filter(s -> s.status() == ClosetSet.Status.SUGGESTING).ifPresent(s -> {
			s.fail(code, clock.instant());
			sets.update(s);
		});
	}

	@Override
	public JobOutcome handle(JobContext context) {
		ClosetSet set = sets.findById(context.targetId()).orElseThrow(() -> new NotFoundException("closet set", context.targetId()));
		if (set.status() != ClosetSet.Status.SUGGESTING) {
			return JobOutcome.succeeded();
		}
		WardrobeSnapshot wardrobe = styling.snapshot();
		LocalDate day = set.forDate() != null ? set.forDate() : LocalDate.now(clock.withZone(zone));
		List<List<UUID>> avoid = set.kind() == ClosetSet.Kind.TODAY ? recent(day) : List.of();
		Set<Set<UUID>> recentSignatures = avoid.stream().map(Set::copyOf).collect(Collectors.toSet());
		// no forecast is not a failure: the looks then follow the season alone
		Optional<WeatherForecast.DayWeather> forecast = this.weather.forecast(day);
		Optional<ClosetRules.Made> byRules = byRules(set, day, wardrobe, forecast.orElse(null), recentSignatures);
		if (byRules.isPresent()) {
			return commit(set, byRules.get().looks(), byRules.get().notice());
		}
		String weather = forecast.map(WeatherForecast.DayWeather::summary).orElse(null);
		var base = new ClosetSuggester.Request(set.kind(), set.anchorGarmentId(), wardrobe, set.userNotes(), season(day), weather,
				avoid, List.of());
		List<AttemptRecord> calls = new ArrayList<>();
		try {
			var first = suggester.suggest(base);
			calls.add(first.attempt());
			List<ClosetLook> looks = first.looks();
			List<SelectionViolation> violations = validate(set, looks, wardrobe, recentSignatures);
			if (!violations.isEmpty()) {
				var second = suggester.suggest(new ClosetSuggester.Request(base.kind(), base.anchorGarmentId(), base.wardrobe(),
						base.userNotes(), base.season(), base.weather(), base.avoid(), violations));
				calls.add(second.attempt());
				looks = second.looks();
				violations = validate(set, looks, wardrobe, recentSignatures);
			}
			Set<Integer> broken = violations.stream().map(SelectionViolation::position).collect(Collectors.toSet());
			Map<Integer, ClosetLook> valid = new LinkedHashMap<>();
			looks.stream().filter(l -> !broken.contains(l.position())).forEach(l -> valid.putIfAbsent(l.position(), l));
			int asked = set.kind().owned() + set.kind().buy();
			String notice = valid.size() < asked ? "코디 " + (asked - valid.size()) + "개는 규칙에 맞지 않아 뺐어요: "
					+ violations.stream().map(SelectionViolation::code).distinct().collect(Collectors.joining(", ")) : null;
			return JobOutcome.succeeded(calls).withCommit(() -> {
				ClosetSet fresh = sets.findById(set.id()).orElseThrow();
				if (fresh.status() == ClosetSet.Status.SUGGESTING) {
					fresh.accept(List.copyOf(valid.values()), notice, clock.instant());
					sets.update(fresh);
				}
			});
		}
		catch (SuggesterException e) {
			calls.add(e.attempt());
			return JobOutcome.failed(e.kind(), e.code(), e.getMessage(), calls);
		}
	}

	/** The set by the rule engine when the settings give this kind to the rules; empty sends it to the AI. */
	private Optional<ClosetRules.Made> byRules(ClosetSet set, LocalDate day, WardrobeSnapshot wardrobe,
			WeatherForecast.DayWeather forecast, Set<Set<UUID>> recentSignatures) {
		return switch (set.kind()) {
			case TODAY -> todayEngine == TodayEngine.RULES
					? rules.today(set, day, wardrobe, forecast, recentSignatures) : Optional.empty();
			case PICK -> pickEngine == PickEngine.RULES
					? rules.pick(set, day, wardrobe, forecast, recentSignatures) : Optional.empty();
			case ON_REQUEST -> requestEngine == RequestEngine.RULES
					? rules.request(set, day, wardrobe, forecast, recentSignatures) : Optional.empty();
		};
	}

	/** No AttemptRecord: nothing was called, so nothing goes to the cost ledger. */
	private JobOutcome commit(ClosetSet set, List<ClosetLook> looks, String notice) {
		return JobOutcome.succeeded().withCommit(() -> {
			ClosetSet fresh = sets.findById(set.id()).orElseThrow();
			if (fresh.status() == ClosetSet.Status.SUGGESTING) {
				fresh.accept(List.copyOf(looks), notice, clock.instant());
				sets.update(fresh);
			}
		});
	}

	private List<SelectionViolation> validate(ClosetSet set, List<ClosetLook> looks, WardrobeSnapshot wardrobe,
			Set<Set<UUID>> recent) {
		return policy.validate(set.kind(), looks, wardrobe, set.anchorGarmentId(), recent);
	}

	/** Outfits recommended (main look) or worn in the last days, newest first. */
	private List<List<UUID>> recent(LocalDate day) {
		List<List<UUID>> out = new ArrayList<>(sets.wornSince(day.minusDays(AVOID_DAYS)));
		for (ClosetSet earlier : sets.recent(ClosetSet.Kind.TODAY, AVOID_DAYS + 1)) {
			if (earlier.forDate() != null && earlier.forDate().isBefore(day) && !earlier.forDate().isBefore(day.minusDays(AVOID_DAYS))
					&& !earlier.looks().isEmpty()) {
				out.add(earlier.looks().getFirst().items().stream().filter(i -> i.fromWardrobe()).map(i -> i.garmentId()).toList());
			}
		}
		return out;
	}

	static String season(LocalDate day) {
		return switch (day.getMonth()) {
			case DECEMBER, JANUARY, FEBRUARY -> "winter";
			case MARCH, APRIL, MAY -> "spring";
			case JUNE, JULY, AUGUST -> "summer";
			case SEPTEMBER, OCTOBER, NOVEMBER -> "autumn";
		};
	}

}
