package com.aifashion.platform.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

public class LocalFileStorage implements FileStorage {

	private final Path root;

	public LocalFileStorage(Path root) {
		try {
			this.root = Files.createDirectories(root).toRealPath();
		}
		catch (IOException e) {
			throw new UncheckedIOException("cannot create storage root " + root, e);
		}
	}

	@Override
	public void write(StorageKey key, InputStream content) {
		Path target = resolve(key);
		try {
			Files.createDirectories(target.getParent());
			requireInsideRoot(target.getParent().toRealPath(), key);
			// temp file in the same directory so the final move is a same-filesystem rename
			Path temp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
			try {
				Files.copy(content, temp, StandardCopyOption.REPLACE_EXISTING);
				Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			}
			finally {
				Files.deleteIfExists(temp);
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException("cannot write " + key, e);
		}
	}

	@Override
	public Optional<InputStream> read(StorageKey key) {
		Path path = resolve(key);
		if (!Files.isRegularFile(path)) {
			return Optional.empty();
		}
		try {
			requireInsideRoot(path.toRealPath(), key);
			return Optional.of(Files.newInputStream(path));
		}
		catch (IOException e) {
			throw new UncheckedIOException("cannot read " + key, e);
		}
	}

	@Override
	public boolean exists(StorageKey key) {
		return Files.isRegularFile(resolve(key));
	}

	@Override
	public long size(StorageKey key) {
		try {
			return Files.size(resolve(key));
		}
		catch (IOException e) {
			throw new UncheckedIOException("cannot stat " + key, e);
		}
	}

	private Path resolve(StorageKey key) {
		Path path = root.resolve(key.value()).normalize();
		requireInsideRoot(path, key);
		return path;
	}

	// StorageKey already rejects "..", so this catches symlinks pointing out of the root
	private void requireInsideRoot(Path path, StorageKey key) {
		if (!path.startsWith(root)) {
			throw new IllegalArgumentException("storage key escapes root: " + key);
		}
	}

}
