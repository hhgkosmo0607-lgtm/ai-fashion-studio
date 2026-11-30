package com.aifashion.platform.storage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalFileStorageTest {

	@TempDir
	Path root;

	@Test
	void writesAndReadsBack() throws IOException {
		var storage = new LocalFileStorage(root);
		var key = StorageKey.of("garments", "g1", "original.jpg");
		storage.write(key, bytes("hello"));
		assertThat(storage.exists(key)).isTrue();
		assertThat(storage.size(key)).isEqualTo(5);
		try (InputStream in = storage.read(key).orElseThrow()) {
			assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("hello");
		}
	}

	@Test
	void missingFileIsEmpty() {
		assertThat(new LocalFileStorage(root).read(StorageKey.of("nope.jpg"))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "../etc/passwd", "a/../../b", "/abs/path", "a//b", ".hidden", "a/./b", "a\\b", "", "a/" })
	void rejectsKeysThatCouldEscapeOrAreMalformed(String key) {
		assertThatIllegalArgumentException().isThrownBy(() -> new StorageKey(key));
	}

	@Test
	void failedWriteLeavesOldFileIntactAndNoTempFiles() throws IOException {
		var storage = new LocalFileStorage(root);
		var key = StorageKey.of("renders", "slide.jpg");
		storage.write(key, bytes("old"));
		InputStream broken = new InputStream() {
			private int left = 3;

			@Override
			public int read() throws IOException {
				if (left-- > 0) {
					return 'x';
				}
				throw new IOException("disk unplugged");
			}
		};
		assertThatThrownBy(() -> storage.write(key, broken)).hasRootCauseMessage("disk unplugged");
		try (InputStream in = storage.read(key).orElseThrow()) {
			assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("old");
		}
		try (var files = Files.list(root.resolve("renders"))) {
			assertThat(files.map(p -> p.getFileName().toString())).containsExactly("slide.jpg");
		}
	}

	@Test
	void symlinkOutOfRootIsRefused(@TempDir Path outside) throws IOException {
		Files.createSymbolicLink(root.resolve("link"), outside);
		Files.writeString(outside.resolve("secret.txt"), "s");
		var storage = new LocalFileStorage(root);
		assertThatIllegalArgumentException().isThrownBy(() -> storage.write(StorageKey.of("link", "f.txt"), bytes("x")));
		assertThatIllegalArgumentException().isThrownBy(() -> storage.read(StorageKey.of("link", "secret.txt")));
		assertThat(Files.exists(outside.resolve("f.txt"))).isFalse();
	}

	private static InputStream bytes(String s) {
		return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
	}

}
