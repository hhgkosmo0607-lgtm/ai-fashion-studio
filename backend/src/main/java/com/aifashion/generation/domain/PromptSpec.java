package com.aifashion.generation.domain;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.aifashion.platform.Hashes;

/**
 * Exactly what was asked of the image model, kept with the image so it can be reproduced or debugged.
 *
 * @param references what each attached image is, in order ("image 1 = model reference ...")
 */
public record PromptSpec(String templateId, int templateVersion, String text, List<String> references, String model) {

	public PromptSpec {
		references = List.copyOf(references);
	}

	public String hash() {
		return Hashes.sha256((templateId + templateVersion + model + text + references).getBytes(StandardCharsets.UTF_8));
	}

}
