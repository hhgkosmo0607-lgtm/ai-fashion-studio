package com.aifashion.platform.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class WorkAreaTest {

	@TempDir
	Path root;

	final Instant now = Instant.parse("2026-11-26T00:00:00Z");

	@Test
	void sweepRemovesOnlyJobFoldersNothingTouchedSinceTheCutoff() throws IOException {
		var work = new WorkArea(root.resolve("work"), new LocalFileStorage(root.resolve("store")));
		Path old = aged(work.folder("export", UUID.randomUUID(), 1), Duration.ofDays(10), Duration.ofDays(10));
		// an old folder a job wrote into yesterday is still in use
		Path busy = aged(work.folder("export", UUID.randomUUID(), 1), Duration.ofDays(10), Duration.ofDays(1));
		Path fresh = aged(work.folder("explainer", UUID.randomUUID(), 2), Duration.ofHours(1), Duration.ofHours(1));

		assertThat(work.sweep(now.minus(Duration.ofDays(7)))).isEqualTo(1);

		assertThat(old).doesNotExist();
		assertThat(busy).exists();
		assertThat(fresh).exists();
		assertThat(root.resolve("work/export")).exists();
	}

	@Test
	void sweepOfAWorkAreaThatWasNeverUsedDoesNothing() {
		assertThat(new WorkArea(root.resolve("none"), new LocalFileStorage(root)).sweep(now)).isZero();
	}

	private Path aged(Path folder, Duration folderAge, Duration fileAge) throws IOException {
		Path nested = Files.createDirectories(folder.resolve("nested"));
		Path file = Files.writeString(nested.resolve("events.jsonl"), "{}");
		Files.setLastModifiedTime(file, FileTime.from(now.minus(fileAge)));
		Files.setLastModifiedTime(nested, FileTime.from(now.minus(folderAge)));
		Files.setLastModifiedTime(folder, FileTime.from(now.minus(folderAge)));
		return folder;
	}

}
