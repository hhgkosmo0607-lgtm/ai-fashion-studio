package com.aifashion.platform;

public class NotFoundException extends DomainException {

	public NotFoundException(String what, Object id) {
		super("NOT_FOUND", what + " not found: " + id);
	}

}
