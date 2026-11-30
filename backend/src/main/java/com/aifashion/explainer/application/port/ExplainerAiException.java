package com.aifashion.explainer.application.port;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;

/** Preserves a failed AI attempt so jobs can apply retry and budget rules. */
public class ExplainerAiException extends RuntimeException {
	private final FailureKind kind;
	private final String code;
	private final transient AttemptRecord attempt;

	public ExplainerAiException(FailureKind kind, String code, String message, AttemptRecord attempt) {
		super(message);
		this.kind = kind;
		this.code = code;
		this.attempt = attempt;
	}

	public FailureKind kind() { return kind; }
	public String code() { return code; }
	public AttemptRecord attempt() { return attempt; }
}
