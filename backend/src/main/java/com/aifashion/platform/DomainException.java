package com.aifashion.platform;

/**
 * A broken business rule. The code is stable and is what the web layer and the phone UI key on.
 */
public class DomainException extends RuntimeException {

	private final String code;

	public DomainException(String code, String message) {
		super(message);
		this.code = code;
	}

	public String code() {
		return code;
	}

}
