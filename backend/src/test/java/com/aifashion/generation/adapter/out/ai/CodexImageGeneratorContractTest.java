package com.aifashion.generation.adapter.out.ai;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import javax.imageio.ImageIO;

import com.aifashion.generation.application.port.ImageGenerationException;
import com.aifashion.generation.domain.PromptSpec;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.platform.codex.CodexCli;
import com.aifashion.platform.codex.CodexFailure;
import com.aifashion.platform.codex.CodexRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * ImageGenerator contract (ARCHITECTURE §3.1.1-5): a result is an image of this run, and every failure is one of the
 * agreed kinds. Codex is replaced by a shell script that plays each situation.
 */
class CodexImageGeneratorContractTest {

	static final Set<FailureKind> CONTRACT = Set.of(FailureKind.TRANSIENT, FailureKind.TIMEOUT, FailureKind.POLICY_REJECTED,
			FailureKind.QUOTA_EXHAUSTED, FailureKind.PERMANENT);

	@TempDir
	Path tmp;

	private final PromptSpec prompt = new PromptSpec("outfit", 1, "make an image", List.of("image 1"), "gpt-6-sol");

	/** A stand-in codex: prints the given events, writes the answer, then runs extra shell lines in the work dir. */
	private Path fakeCodex(String events, String answer, String extra) throws Exception {
		Path script = tmp.resolve("codex-" + UUID.randomUUID() + ".sh");
		Files.writeString(script, """
				#!/bin/sh
				dir=""; out=""
				while [ $# -gt 0 ]; do
				  case "$1" in -C) dir="$2"; shift;; -o) out="$2"; shift;; esac; shift
				done
				cd "$dir"
				cat <<'EV'
				%s
				EV
				printf '%%s' '%s' > "$out"
				%s
				""".formatted(events, answer, extra));
		script.toFile().setExecutable(true);
		return script;
	}

	private Path png(Path file) throws Exception {
		Files.createDirectories(file.getParent());
		ImageIO.write(new BufferedImage(1024, 1536, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
		return file;
	}

	private CodexImageGenerator generator(Path codex, Path codexImages) {
		return new CodexImageGenerator(new CodexCli(codex.toString(), Clock.systemUTC()), codexImages);
	}

	private static final String STARTED = "{\"type\":\"thread.started\",\"thread_id\":\"01a1a66e-eaeb-7930-84fa-3a332389fc44\"}";

	@Test
	void imageSavedInTheWorkFolderIsTheResult() throws Exception {
		Path source = png(tmp.resolve("src.png"));
		var codex = fakeCodex(STARTED, "SAVED", "cp '" + source + "' look.png");
		var result = generator(codex, tmp.resolve("none")).generate(prompt, List.of(), tmp.resolve("work"), "look.png");
		assertThat(result.width()).isEqualTo(1024);
		assertThat(result.attempt().imageCount()).isEqualTo(1);
	}

	@Test
	void usageLimitIsQuotaExhausted() throws Exception {
		var codex = fakeCodex("{\"type\":\"error\",\"message\":\"You've hit your usage limit. try again at 3:41 PM.\"}", "", "exit 1");
		var e = catchThrowableOfType(ImageGenerationException.class,
				() -> generator(codex, tmp).generate(prompt, List.of(), tmp.resolve("w1"), "look.png"));
		assertThat(e.kind()).isEqualTo(FailureKind.QUOTA_EXHAUSTED);
	}

	@Test
	void refusalWithoutImageIsPolicyRejected() throws Exception {
		var codex = fakeCodex(STARTED, "I cannot create that image.", "");
		var e = catchThrowableOfType(ImageGenerationException.class,
				() -> generator(codex, tmp.resolve("none")).generate(prompt, List.of(), tmp.resolve("w2"), "look.png"));
		assertThat(e.kind()).isEqualTo(FailureKind.POLICY_REJECTED);
	}

	@Test
	void imageLeftOnlyInThisRunsCodexFolderIsRecovered() throws Exception {
		Path images = tmp.resolve("generated_images");
		png(images.resolve("01a1a66e-eaeb-7930-84fa-3a332389fc44").resolve("exec-1.png"));
		png(images.resolve("another-run").resolve("exec-2.png"));
		var codex = fakeCodex(STARTED, "saved to the default folder", "");
		var result = generator(codex, images).generate(prompt, List.of(), tmp.resolve("w3"), "look.png");
		assertThat(Files.exists(result.image())).isTrue();
	}

	@Test
	void ambiguousRunFolderIsNotGuessed() throws Exception {
		Path images = tmp.resolve("generated_images2");
		png(images.resolve("01a1a66e-eaeb-7930-84fa-3a332389fc44").resolve("a.png"));
		png(images.resolve("01a1a66e-eaeb-7930-84fa-3a332389fc44").resolve("b.png"));
		var codex = fakeCodex(STARTED, "done", "");
		var e = catchThrowableOfType(ImageGenerationException.class,
				() -> generator(codex, images).generate(prompt, List.of(), tmp.resolve("w4"), "look.png"));
		assertThat(e.kind()).isEqualTo(FailureKind.TRANSIENT);
		assertThat(e.code()).isEqualTo("IMAGE_MISSING");
	}

	@Test
	void everyFailureStaysWithinTheContract() throws Exception {
		for (String scenario : List.of("exit 3", "", "exit 0")) {
			var codex = fakeCodex("{\"type\":\"turn.failed\",\"message\":\"boom\"}", "", scenario);
			var e = catchThrowableOfType(ImageGenerationException.class,
					() -> generator(codex, tmp.resolve("none")).generate(prompt, List.of(), tmp.resolve("w-" + UUID.randomUUID()), "x.png"));
			assertThat(CONTRACT).contains(e.kind());
		}
	}

	@Test
	void runnerTimesOut() throws Exception {
		var codex = fakeCodex(STARTED, "", "sleep 5");
		var cli = new CodexCli(codex.toString(), Clock.systemUTC());
		assertThatThrownBy(() -> cli.run(new CodexRequest("p", List.of(), null, "m", "low", Duration.ofMillis(500),
				tmp.resolve("w5"), true)))
			.isInstanceOfSatisfying(CodexFailure.class, f -> assertThat(f.kind()).isEqualTo(CodexFailure.Kind.TIMEOUT));
	}

}
