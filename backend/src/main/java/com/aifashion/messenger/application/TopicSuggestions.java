package com.aifashion.messenger.application;

import java.time.Clock;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.aifashion.jobs.api.FailureKind;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobRequest;
import com.aifashion.jobs.api.JobStatus;
import com.aifashion.jobs.api.JobType;
import com.aifashion.jobs.api.JobView;
import com.aifashion.jobs.api.Jobs;
import com.aifashion.messenger.application.port.TopicPool;
import com.aifashion.messenger.application.port.TopicPool.Lane;
import com.aifashion.messenger.application.port.TopicSuggester;
import com.aifashion.platform.id.Ids;

import org.springframework.stereotype.Component;

/**
 * Fills the topic pool on request (docs/TRACKS.md §7): one AI call proposes a few topics per lane, and the ones that
 * are usable and new go straight into the pool, where the user can still take any of them out.
 */
@Component
public class TopicSuggestions implements JobHandler {

	static final int PER_LANE = 3;

	private final Jobs jobs;
	private final TopicPool pool;
	private final TopicSuggester suggester;
	private final Clock clock;
	/** The last request of this run of the app; only used to say "still thinking" or why it failed. */
	private volatile UUID lastJob;

	TopicSuggestions(Jobs jobs, TopicPool pool, TopicSuggester suggester, Clock clock) {
		this.jobs = jobs;
		this.pool = pool;
		this.suggester = suggester;
		this.clock = clock;
	}

	/** @param failure why the last request failed, or null */
	public record State(boolean running, String failure) {
	}

	/** Asks for suggestions; a request that is still running is not doubled. */
	public synchronized void request() {
		if (state().running()) {
			return;
		}
		UUID id = Ids.newId(clock);
		lastJob = jobs.enqueue(new JobRequest(JobType.SUGGEST_TOPICS, "SUGGEST_TOPICS:" + id, null, "topics", id, null, 5,
				false, null)).id();
	}

	public State state() {
		JobView job = lastJob == null ? null : jobs.find(lastJob).orElse(null);
		if (job == null) {
			return new State(false, null);
		}
		boolean running = job.status().isActive() || job.status() == JobStatus.BLOCKED_QUOTA;
		return new State(running, job.status() == JobStatus.FAILED ? job.lastErrorCode() : null);
	}

	@Override
	public JobType type() {
		return JobType.SUGGEST_TOPICS;
	}

	@Override
	public JobOutcome handle(JobContext context) {
		List<String> known = pool.topics().stream().map(TopicPool.Topic::topic).toList();
		try {
			TopicSuggester.Result result = suggester.suggest(known, PER_LANE);
			List<TopicSuggester.Suggestion> usable = usable(result.suggestions(), known);
			if (usable.isEmpty()) {
				return JobOutcome.failed(FailureKind.TRANSIENT, "TOPICS_NONE_USABLE", "no new usable topic in the answer",
						result.attempt());
			}
			return JobOutcome.succeeded(result.attempt()).withCommit(() -> usable.forEach(s -> pool.add(s.lane(), s.topic())));
		}
		catch (TopicSuggester.Failure e) {
			return JobOutcome.failed(e.kind(), e.code(), e.getMessage(), e.attempt());
		}
	}

	/** Titles of a usable length that are not already known, at most {@link #PER_LANE} per lane. */
	static List<TopicSuggester.Suggestion> usable(List<TopicSuggester.Suggestion> suggestions, List<String> known) {
		Set<String> seen = new HashSet<>();
		known.forEach(topic -> seen.add(key(topic)));
		Map<Lane, Integer> count = new EnumMap<>(Lane.class);
		return suggestions.stream().map(s -> new TopicSuggester.Suggestion(s.lane(), s.topic().strip().replaceAll("\\s+", " ")))
			.filter(s -> s.topic().length() >= 6 && s.topic().length() <= 60)
			.filter(s -> seen.add(key(s.topic())))
			.filter(s -> count.merge(s.lane(), 1, Integer::sum) <= PER_LANE)
			.toList();
	}

	/** Two titles that differ only in spacing, case or punctuation are the same topic. */
	static String key(String topic) {
		return topic.toLowerCase(java.util.Locale.ROOT).replaceAll("[\\s\\p{Punct}—–·]", "");
	}

}
