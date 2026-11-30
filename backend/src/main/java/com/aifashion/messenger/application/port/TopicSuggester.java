package com.aifashion.messenger.application.port;

import java.util.List;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;

/** Asks the AI for new topics for the pool, a few per lane, different from the ones already known. */
public interface TopicSuggester {

	record Suggestion(TopicPool.Lane lane, String topic) {
	}

	record Result(List<Suggestion> suggestions, AttemptRecord attempt) {
	}

	Result suggest(List<String> known, int perLane);

	/** Keeps the failed attempt so the job can record it and apply its retry rules. */
	class Failure extends RuntimeException {

		private final FailureKind kind;
		private final String code;
		private final transient AttemptRecord attempt;

		public Failure(FailureKind kind, String code, String message, AttemptRecord attempt) {
			super(message);
			this.kind = kind;
			this.code = code;
			this.attempt = attempt;
		}

		public FailureKind kind() {
			return kind;
		}

		public String code() {
			return code;
		}

		public AttemptRecord attempt() {
			return attempt;
		}

	}

}
