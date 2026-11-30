package com.aifashion.publishing.application.port;

import java.net.URI;

/** A place on the internet where a file can sit for the few minutes Instagram needs to fetch it. */
public interface PublicStore {

	/** @return an address anyone can read for at least an hour */
	URI put(String key, byte[] bytes, String contentType);

	/** Removing something that is not there is not an error. */
	void delete(String key);

}
