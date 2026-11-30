package com.aifashion.platform.codex;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * One non-interactive Codex run.
 *
 * @param workDir a folder only this run uses; Codex may write there (generated images are collected from it)
 * @param outputSchema JSON Schema for the final answer, or null for free text
 */
public record CodexRequest(String prompt, List<Path> images, String outputSchema, String model, String reasoningEffort,
		Duration timeout, Path workDir, boolean allowWrites) {

	public CodexRequest {
		Objects.requireNonNull(prompt);
		Objects.requireNonNull(model);
		Objects.requireNonNull(workDir);
		images = List.copyOf(images);
		reasoningEffort = reasoningEffort == null ? "medium" : reasoningEffort;
		timeout = timeout == null ? Duration.ofMinutes(5) : timeout;
	}

}
