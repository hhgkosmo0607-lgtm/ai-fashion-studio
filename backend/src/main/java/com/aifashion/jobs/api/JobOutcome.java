package com.aifashion.jobs.api;

import java.util.List;
import java.util.Objects;

/**
 * What a handler reports back. The worker applies {@link #commit()} in the same transaction that checks the job still
 * belongs to this attempt and records the outcome, so a result is applied exactly once or not at all (a crash between
 * "saved the image" and "marked the job done" can no longer produce a duplicate).
 *
 * @param attempts every external call made, in order; all of them go to the cost ledger
 * @param commit state changes to apply with the outcome; runs only while the job still belongs to this attempt
 */
public sealed interface JobOutcome {

	Runnable NOTHING = () -> {
	};

	List<AttemptRecord> attempts();

	Runnable commit();

	/** Same outcome, with state changes to apply atomically together with it. */
	JobOutcome withCommit(Runnable commit);

	static Succeeded succeeded() {
		return new Succeeded(List.of(), NOTHING);
	}

	static Succeeded succeeded(AttemptRecord attempt) {
		return new Succeeded(attempt == null ? List.of() : List.of(attempt), NOTHING);
	}

	static Succeeded succeeded(List<AttemptRecord> attempts) {
		return new Succeeded(attempts, NOTHING);
	}

	static Failed failed(FailureKind kind, String code, String message) {
		return new Failed(kind, code, message, List.of(), NOTHING);
	}

	static Failed failed(FailureKind kind, String code, String message, AttemptRecord attempt) {
		return new Failed(kind, code, message, attempt == null ? List.of() : List.of(attempt), NOTHING);
	}

	static Failed failed(FailureKind kind, String code, String message, List<AttemptRecord> attempts) {
		return new Failed(kind, code, message, attempts, NOTHING);
	}

	record Succeeded(List<AttemptRecord> attempts, Runnable commit) implements JobOutcome {

		public Succeeded {
			attempts = attempts.stream().filter(Objects::nonNull).toList();
			Objects.requireNonNull(commit);
		}

		@Override
		public Succeeded withCommit(Runnable commit) {
			return new Succeeded(attempts, commit);
		}

	}

	record Failed(FailureKind kind, String code, String message, List<AttemptRecord> attempts, Runnable commit)
			implements JobOutcome {

		public Failed {
			Objects.requireNonNull(kind);
			attempts = attempts.stream().filter(Objects::nonNull).toList();
			Objects.requireNonNull(commit);
		}

		@Override
		public Failed withCommit(Runnable commit) {
			return new Failed(kind, code, message, attempts, commit);
		}

	}

}
