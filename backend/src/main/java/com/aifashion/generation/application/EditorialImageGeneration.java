package com.aifashion.generation.application;

import java.nio.file.Path;
import java.util.List;

import com.aifashion.generation.api.EditorialImages;
import com.aifashion.generation.application.port.ImageGenerationException;
import com.aifashion.generation.application.port.ImageGenerator;
import com.aifashion.generation.domain.PromptSpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class EditorialImageGeneration implements EditorialImages {
	private final ImageGenerator generator;
	private final String model;

	public EditorialImageGeneration(ImageGenerator generator, @Value("${app.codex.image-model}") String model) {
		this.generator = generator;
		this.model = model;
	}

	@Override
	public Result generate(String promptText, Path workDir, String fileName) {
		try {
			var result = generator.generate(new PromptSpec("explainer-image", 1, promptText, List.of(), model),
					List.of(), workDir, fileName);
			return new Result(result.image(), result.width(), result.height(), result.attempt());
		} catch (ImageGenerationException ex) {
			throw new Failure(ex.kind(), ex.code(), ex.getMessage(), ex.attempt());
		}
	}
}
