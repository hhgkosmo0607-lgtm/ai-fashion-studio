package com.aifashion.generation.api;

import java.nio.file.Path;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;

/** Image entry point for editorial jobs. */
public interface EditorialImages {

	Result generate(String promptText, Path workDir, String fileName);

	record Result(Path image, int width, int height, AttemptRecord attempt) { }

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

		public FailureKind kind() { return kind; }
		public String code() { return code; }
		public AttemptRecord attempt() { return attempt; }
	}
}
