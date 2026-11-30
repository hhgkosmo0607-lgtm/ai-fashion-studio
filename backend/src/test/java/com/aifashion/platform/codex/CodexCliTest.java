package com.aifashion.platform.codex;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Against a shell script that prints the events a real run would. */
class CodexCliTest {

	static final String STARTED = "{\"type\":\"thread.started\",\"thread_id\":\"01a1a66e-eaeb-7930-84fa-3a332389fc44\"}";

	@TempDir
	Path tmp;

	@Test
	void aRunThatWroteAboutUsageLimitsIsNotAQuotaFailure() throws Exception {
		String events = STARTED + "\n{\"type\":\"item.completed\",\"item\":{\"id\":\"item_1\",\"type\":\"agent_message\","
				+ "\"text\":\"The card explains the usage limit of a down jacket. try again at lower temperatures.\"}}";
		var result = run(fakeCodex(events, "the manuscript", ""));
		assertThat(result.lastMessage()).isEqualTo("the manuscript");
	}

	@Test
	void aFailedRunWhoseOnlyMentionOfTheLimitIsTheModelsOwnTextIsAnOrdinaryFailure() throws Exception {
		String events = STARTED + "\n{\"type\":\"item.completed\",\"item\":{\"id\":\"item_1\",\"type\":\"agent_message\","
				+ "\"text\":\"about the usage limit\"}}\n{\"type\":\"turn.failed\",\"message\":\"boom\"}";
		assertThatThrownBy(() -> run(fakeCodex(events, "", "exit 1")))
			.isInstanceOfSatisfying(CodexFailure.class, f -> assertThat(f.kind()).isEqualTo(CodexFailure.Kind.UNAVAILABLE));
	}

	@Test
	void thePlansRefusalIsAQuotaFailureWithTheTimeToTryAgain() throws Exception {
		String events = "{\"type\":\"error\",\"message\":\"You've hit your usage limit. try again at 3:41 PM.\"}";
		assertThatThrownBy(() -> run(fakeCodex(events, "", "exit 1")))
			.isInstanceOfSatisfying(CodexFailure.class, f -> {
				assertThat(f.kind()).isEqualTo(CodexFailure.Kind.QUOTA_EXHAUSTED);
				assertThat(f.getMessage()).contains("try again at 3:41 PM");
			});
	}

	@Test
	void closingTheAppEndsTheRunAndItsChildProcesses() throws Exception {
		Path pid = tmp.resolve("child.pid");
		// Codex starts a child of its own and waits for it
		Path codex = fakeCodex("", "", "sleep 60 & echo $! > '" + pid + "'; wait");
		var cli = new CodexCli(codex.toString(), Clock.systemUTC());
		var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
		Thread runner = Thread.ofVirtual().start(() -> {
			try {
				cli.run(new CodexRequest("p", List.of(), null, "m", "low", Duration.ofSeconds(50), tmp.resolve("w-stop"), false));
			}
			catch (RuntimeException e) {
				failure.set(e);
			}
		});
		long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
		while (!Files.exists(pid) || Files.readString(pid).isBlank()) {
			assertThat(System.nanoTime()).isLessThan(deadline);
			Thread.sleep(50);
		}
		ProcessHandle child = ProcessHandle.of(Long.parseLong(Files.readString(pid).strip())).orElseThrow();

		runner.interrupt();
		runner.join(Duration.ofSeconds(10));

		assertThat(failure.get()).isInstanceOf(CodexFailure.class);
		child.onExit().get(5, java.util.concurrent.TimeUnit.SECONDS);
		assertThat(child.isAlive()).isFalse();
	}

	private CodexResult run(Path codex) {
		return new CodexCli(codex.toString(), Clock.systemUTC()).run(new CodexRequest("p", List.of(), null, "m", "low",
				Duration.ofSeconds(20), tmp.resolve("w-" + UUID.randomUUID()), false));
	}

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
				%s
				printf '%%s' '%s' > "$out"
				""".formatted(events, extra, answer));
		script.toFile().setExecutable(true);
		return script;
	}

}
