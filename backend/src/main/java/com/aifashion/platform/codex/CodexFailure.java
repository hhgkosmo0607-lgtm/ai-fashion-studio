package com.aifashion.platform.codex;

/**
 * Why a Codex run did not produce an answer. Adapters map {@link Kind} onto job failure kinds.
 */
public class CodexFailure extends RuntimeException {

	public enum Kind {

		/** "You've hit your usage limit": wait for the reset, never buy credits */
		QUOTA_EXHAUSTED,
		TIMEOUT,
		/** not logged in, network down, CLI missing: retry later */
		UNAVAILABLE,
		/** ran but gave no usable answer */
		FAILED

	}

	private final Kind kind;

	public CodexFailure(Kind kind, String message) {
		super(message);
		this.kind = kind;
	}

	public Kind kind() {
		return kind;
	}

}
