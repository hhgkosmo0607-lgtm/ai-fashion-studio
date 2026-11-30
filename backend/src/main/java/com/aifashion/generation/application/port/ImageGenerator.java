package com.aifashion.generation.application.port;

import java.nio.file.Path;
import java.util.List;

import com.aifashion.generation.domain.PromptSpec;
import com.aifashion.jobs.api.AttemptRecord;

/**
 * Port to the image model. Every implementation maps its failures onto the same kinds (transient, timeout,
 * policy rejection, quota) so the worker treats providers alike (ARCHITECTURE §3.1.1, LSP).
 */
public interface ImageGenerator {

	/**
	 * @param references attached in order; the prompt refers to them as Image 1, Image 2...
	 * @param workDir a folder only this call uses; the image is expected there as {@code fileName}
	 * @throws ImageGenerationException on failure
	 */
	Result generate(PromptSpec prompt, List<Path> references, Path workDir, String fileName);

	record Result(Path image, int width, int height, AttemptRecord attempt) {
	}

}
