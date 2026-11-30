package com.aifashion.platform.codex;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs {@code codex exec} on the user's ChatGPT plan (ARCHITECTURE §2.2). Rules learned in Phase 0:
 * no API key in the environment (it would bill the API instead of the plan), stdin closed (otherwise it waits),
 * prompt before the {@code -i} images (the flag takes several values), one run at a time per account.
 * Runs are not ephemeral: the session log is where Codex reports the plan's usage percentages.
 */
public class CodexCli {

	private static final Logger log = LoggerFactory.getLogger(CodexCli.class);
	private static final Pattern USAGE = Pattern.compile("\"usage\":\\{[^}]*?\"input_tokens\":(\\d+)[^}]*?\"output_tokens\":(\\d+)");
	private static final Pattern THREAD = Pattern.compile("\"thread_id\":\"([0-9a-f-]{36})\"");
	// the time is optional, but when it is there it is captured: a lazy prefix followed by an optional group never reaches it
	private static final Pattern LIMIT = Pattern.compile("usage limit(?:[^\"]*?(try again at [^.\"]+))?", Pattern.CASE_INSENSITIVE);

	private final String binary;
	private final Clock clock;
	private final Semaphore oneAtATime = new Semaphore(1, true);
	private volatile Process running;

	public CodexCli(String binary, Clock clock) {
		this.binary = binary;
		this.clock = clock;
	}

	public CodexResult run(CodexRequest request) {
		try {
			oneAtATime.acquire();
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new CodexFailure(CodexFailure.Kind.UNAVAILABLE, "interrupted while waiting for Codex");
		}
		try {
			return runExclusive(request);
		}
		finally {
			oneAtATime.release();
		}
	}

	private CodexResult runExclusive(CodexRequest request) {
		long start = clock.millis();
		try {
			Files.createDirectories(request.workDir());
			Path events = request.workDir().resolve("events.jsonl");
			Path answer = request.workDir().resolve("answer.txt");
			Files.deleteIfExists(answer);
			List<String> command = new ArrayList<>(List.of(binary, "exec", "--skip-git-repo-check", "-s",
					request.allowWrites() ? "workspace-write" : "read-only", "-m", request.model(), "-c",
					"model_reasoning_effort=\"" + request.reasoningEffort() + "\"",
					// no run here needs the web; search results multiplied input tokens about sixfold (E11)
					"-c", "web_search=\"disabled\"", "--disable", "apps", "--disable",
					"browser_use", "--disable", "computer_use", "-C", request.workDir().toString(), "--json", "-o",
					answer.toString()));
			if (request.outputSchema() != null) {
				Path schema = Files.writeString(request.workDir().resolve("schema.json"), request.outputSchema());
				command.addAll(List.of("--output-schema", schema.toString()));
			}
			command.add(request.prompt());
			for (Path image : request.images()) {
				command.addAll(List.of("-i", image.toString()));
			}
			ProcessBuilder builder = new ProcessBuilder(command).redirectInput(new File("/dev/null"))
				.redirectOutput(events.toFile())
				.redirectError(request.workDir().resolve("stderr.txt").toFile());
			builder.environment().remove("OPENAI_API_KEY");
			Process process = builder.start();
			running = process;
			boolean finished;
			try {
				keepAwakeWhile(process);
				finished = process.waitFor(request.timeout().toMillis(), TimeUnit.MILLISECONDS);
			}
			finally {
				// timed out, interrupted or the app is closing: a Codex left behind would go on using the plan
				kill(process);
				running = null;
			}
			if (!finished) {
				throw new CodexFailure(CodexFailure.Kind.TIMEOUT, "Codex did not finish within " + request.timeout());
			}
			String eventText = Files.exists(events) ? Files.readString(events, StandardCharsets.UTF_8) : "";
			if (process.exitValue() != 0 || !Files.exists(answer)) {
				Matcher limit = LIMIT.matcher(withoutModelText(eventText));
				if (limit.find()) {
					throw new CodexFailure(CodexFailure.Kind.QUOTA_EXHAUSTED,
							limit.group(1) == null ? "ChatGPT usage limit reached" : limit.group(1));
				}
				String reason = eventText.contains("turn.failed") ? lastError(eventText) : "exit " + process.exitValue();
				throw new CodexFailure(CodexFailure.Kind.UNAVAILABLE, "Codex failed: " + reason);
			}
			Integer in = null;
			Integer out = null;
			Matcher usage = USAGE.matcher(eventText);
			while (usage.find()) {
				in = Integer.valueOf(usage.group(1));
				out = Integer.valueOf(usage.group(2));
			}
			Matcher thread = THREAD.matcher(eventText);
			String threadId = thread.find() ? thread.group(1) : null;
			long latency = clock.millis() - start;
			log.info("codex {} finished in {} ms, {} input tokens", request.model(), latency, in);
			return new CodexResult(Files.readString(answer, StandardCharsets.UTF_8).strip(), in, out, latency, threadId);
		}
		catch (IOException e) {
			throw new CodexFailure(CodexFailure.Kind.UNAVAILABLE, "could not run Codex: " + e.getMessage());
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new CodexFailure(CodexFailure.Kind.UNAVAILABLE, "interrupted while Codex was running");
		}
	}

	/** Called when the app closes: the run in progress, if any, is ended with its child processes. */
	public void stop() {
		Process process = running;
		if (process != null) {
			kill(process);
		}
	}

	private static void kill(Process process) {
		if (process.isAlive()) {
			process.descendants().forEach(ProcessHandle::destroyForcibly);
			process.destroyForcibly();
		}
	}

	/**
	 * Jobs are often started from the phone while the Mac sits idle; macOS would otherwise idle-sleep mid-image and drop
	 * the network. {@code caffeinate -w} holds an idle-sleep assertion until Codex exits. A closed lid still sleeps.
	 */
	private static void keepAwakeWhile(Process process) {
		try {
			new ProcessBuilder("caffeinate", "-i", "-w", String.valueOf(process.pid()))
				.redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.redirectError(ProcessBuilder.Redirect.DISCARD)
				.start();
		}
		catch (IOException e) {
			log.debug("caffeinate not available; the Mac may sleep during long runs");
		}
	}

	/**
	 * The plan's refusal is looked for only in a run that failed, and not in what the model wrote or ran: a manuscript
	 * or a file it printed may well contain the words "usage limit", and that is not a refusal.
	 */
	static String withoutModelText(String events) {
		return events.lines()
			.filter(line -> !line.contains("\"type\":\"agent_message\"") && !line.contains("\"type\":\"command_execution\"")
					&& !line.contains("\"type\":\"reasoning\""))
			.collect(java.util.stream.Collectors.joining("\n"));
	}

	private static String lastError(String events) {
		Matcher m = Pattern.compile("\"message\":\"([^\"]{0,200})").matcher(events);
		String last = "turn failed";
		while (m.find()) {
			last = m.group(1);
		}
		return last;
	}

}
