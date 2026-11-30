package com.aifashion.platform.codex;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the ChatGPT plan usage Codex last reported. There is no API for it; Codex writes it into its session logs.
 */
public class CodexUsage {

	public record Usage(double fiveHourPercent, Instant fiveHourResetsAt, double weeklyPercent, Instant weeklyResetsAt) {
	}

	private final Path sessions;
	private final JsonMapper json;

	public CodexUsage(Path sessions, JsonMapper json) {
		this.sessions = sessions;
		this.json = json;
	}

	public Optional<Usage> latest() {
		if (!Files.isDirectory(sessions)) {
			return Optional.empty();
		}
		List<Path> recent;
		try (Stream<Path> files = Files.walk(sessions, 4)) {
			recent = files.filter(f -> f.toString().endsWith(".jsonl"))
				.sorted(Comparator.comparingLong((Path f) -> f.toFile().lastModified()).reversed())
				.limit(30)
				.toList();
		}
		catch (IOException e) {
			return Optional.empty();
		}
		// a run still in progress may not have reported yet, so look back a few sessions
		for (Path file : recent) {
			Optional<Usage> usage = read(file);
			if (usage.isPresent()) {
				return usage;
			}
		}
		return Optional.empty();
	}

	private Optional<Usage> read(Path file) {
		try (Stream<String> lines = Files.lines(file)) {
			JsonNode last = null;
			for (String line : (Iterable<String>) lines::iterator) {
				if (line.contains("\"rate_limits\"")) {
					JsonNode limits = json.readTree(line).path("payload").path("rate_limits");
					// a refused run reports another bucket ("premium") with no windows; it says nothing about the plan
					if (limits.isObject() && limits.path("primary").isObject() && limits.path("secondary").isObject()) {
						last = limits;
					}
				}
			}
			if (last == null) {
				return Optional.empty();
			}
			JsonNode p = last.path("primary");
			JsonNode w = last.path("secondary");
			return Optional.of(new Usage(p.path("used_percent").asDouble(), Instant.ofEpochSecond(p.path("resets_at").asLong()),
					w.path("used_percent").asDouble(), Instant.ofEpochSecond(w.path("resets_at").asLong())));
		}
		catch (IOException | RuntimeException e) {
			return Optional.empty();
		}
	}

}
