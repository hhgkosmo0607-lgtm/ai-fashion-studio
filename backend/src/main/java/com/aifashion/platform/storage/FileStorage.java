package com.aifashion.platform.storage;

import java.io.InputStream;
import java.util.Optional;

/**
 * Port for binary files (uploads, generated images, renders). The local disk is the only
 * implementation for now; R2 is planned for Phase 6, which is why this is an interface.
 */
public interface FileStorage {

	/** Writes atomically: readers see either the old file or the complete new one. */
	void write(StorageKey key, InputStream content);

	Optional<InputStream> read(StorageKey key);

	boolean exists(StorageKey key);

	long size(StorageKey key);

}
