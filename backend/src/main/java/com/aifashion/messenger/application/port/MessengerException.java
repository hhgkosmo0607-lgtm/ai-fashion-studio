package com.aifashion.messenger.application.port;

import java.time.Duration;

/**
 * A chat service call failed. {@code retryAfter} is set when the service asked us to slow down (HTTP 429).
 */
public class MessengerException extends RuntimeException {

	private final boolean retryable;
	private final Duration retryAfter;

	public MessengerException(String message, boolean retryable, Duration retryAfter) {
		super(message);
		this.retryable = retryable;
		this.retryAfter = retryAfter;
	}

	public boolean retryable() {
		return retryable;
	}

	public Duration retryAfter() {
		return retryAfter;
	}

}
