package com.aifashion.platform.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

/**
 * Scratch folders for jobs that hand files to external tools (Codex, Chromium, FFmpeg), one per job attempt.
 * All file copying between the store and those folders happens here, not in use cases.
 */
@Component
public class WorkArea {

	private final Path root;
	private final FileStorage storage;

	WorkArea(@Value("${app.work-dir}") Path root, FileStorage storage) {
		this.root = root;
		this.storage = storage;
	}

	public Path folder(String area, UUID jobId, int attemptNo) {
		try {
			return Files.createDirectories(root.resolve(area).resolve(jobId + "-" + attemptNo));
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/**
	 * Removes job folders nothing has touched since {@code before}. What a job produced is kept in the store by then;
	 * the folders only hold inputs, logs and leftovers.
	 *
	 * @return how many folders were removed
	 */
	public int sweep(Instant before) {
		if (!Files.isDirectory(root)) {
			return 0;
		}
		int removed = 0;
		try (Stream<Path> areas = Files.list(root)) {
			for (Path area : areas.filter(Files::isDirectory).toList()) {
				try (Stream<Path> folders = Files.list(area)) {
					for (Path folder : folders.toList()) {
						if (newest(folder).isBefore(before)) {
							FileSystemUtils.deleteRecursively(folder);
							removed++;
						}
					}
				}
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return removed;
	}

	/** The latest change anywhere under the path: a job that is still writing keeps its folder. */
	private static Instant newest(Path path) throws IOException {
		try (Stream<Path> all = Files.walk(path)) {
			Instant newest = Instant.MIN;
			for (Path each : all.toList()) {
				Instant changed = Files.getLastModifiedTime(each, LinkOption.NOFOLLOW_LINKS).toInstant();
				newest = changed.isAfter(newest) ? changed : newest;
			}
			return newest;
		}
	}

	/** Copies a stored file into a work folder and returns the local path. */
	public Path fetch(String storageKey, Path target) {
		try (InputStream in = storage.read(new StorageKey(storageKey))
			.orElseThrow(() -> new IllegalStateException("stored file missing: " + storageKey))) {
			Files.createDirectories(target.getParent());
			Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
			return target;
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Saves a downloaded export into a work folder for the messenger adapter. */
	public Path save(InputStream in, Path target) {
		try {
			Files.createDirectories(target.getParent());
			Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
			return target;
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Stores a file produced in a work folder. */
	public void keep(Path file, String storageKey) {
		try (InputStream in = Files.newInputStream(file)) {
			storage.write(new StorageKey(storageKey), in);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public byte[] read(Path file) {
		try {
			return Files.readAllBytes(file);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public Path write(Path file, byte[] bytes) {
		try {
			Files.createDirectories(file.getParent());
			return Files.write(file, bytes);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
