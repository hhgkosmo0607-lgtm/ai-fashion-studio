package com.aifashion.publishing.application.port;

/** A store or Instagram call failed. The message never contains a token, a key or a signed address. */
public class PublishException extends RuntimeException {

	private final String code;
	private final boolean retryable;

	public PublishException(String code, String message, boolean retryable) {
		super(message);
		this.code = code;
		this.retryable = retryable;
	}

	public String code() {
		return code;
	}

	public boolean retryable() {
		return retryable;
	}

}
