package com.aifashion.generation.application.port;

import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;

public class ImageGenerationException extends RuntimeException {

	private final FailureKind kind;
	private final String code;
	private final transient AttemptRecord attempt;

	public ImageGenerationException(FailureKind kind, String code, String message, AttemptRecord attempt) {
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
