package com.aifashion.explainer.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.aifashion.explainer.application.port.ExplainerAiException;
import com.aifashion.explainer.application.port.ExplainerImageGenerator;
import com.aifashion.explainer.domain.PhotoSpec;
import com.aifashion.generation.api.EditorialImages;
import com.aifashion.jobs.api.FailureKind;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
class EditorialImageAdapter implements ExplainerImageGenerator {
	private final EditorialImages images;
	private final Path workRoot;
	private final String template;

	EditorialImageAdapter(EditorialImages images, @Value("${app.work-dir}") Path workRoot) {
		this.images = images;
		this.workRoot = workRoot;
		try {
			template = new ClassPathResource("prompts/explainer/image-v2.txt").getContentAsString(StandardCharsets.UTF_8);
		} catch (IOException ex) { throw new UncheckedIOException(ex); }
	}

	/** What kind of picture each purpose is; the brief fills in the garment and the setting. */
	static String shot(PhotoSpec.Purpose purpose) {
		return switch (purpose) {
			case TEXTURE -> "A real macro photograph of fabric or leather, laid flat and filling the whole frame, with visible texture.";
			case STYLING -> "A real photograph of one garment on a wooden hanger against a plain plaster wall.";
			case FLAT -> "A real photograph of one garment folded or laid flat on a stone or linen surface, seen from directly above.";
			case DETAIL -> "A real close-up photograph of one construction detail of a garment, sharp stitching and material, shallow depth of field.";
			case MODEL -> "A real full-length fashion photograph of one model standing, the whole outfit visible from head to shoes, plain wall behind.";
			case STREET -> "A real full-length street fashion photograph taken outdoors in daylight on a quiet street, the people walking naturally.";
		};
	}

	static String people(PhotoSpec.Purpose purpose) {
		return switch (purpose) {
			case MODEL, STREET -> "The people are invented, not real or famous persons; natural skin, relaxed expression, no exaggerated pose.";
			default -> "No people, hands or faces.";
		};
	}

	@Override
	public Result generate(PhotoSpec photo, String imageId) {
		String fileName = imageId + ".png";
		try {
			Path dir = Files.createTempDirectory(Files.createDirectories(workRoot.resolve("explainer-images")), imageId + "-");
			String prompt = template.replace("{fileName}", fileName).replace("{briefEn}", photo.briefEn())
				.replace("{shot}", shot(photo.purpose())).replace("{people}", people(photo.purpose()));
			var result = images.generate(prompt, dir, fileName);
			try {
				return new Result(Files.readAllBytes(result.image()), result.width(), result.height(), result.attempt());
			} catch (IOException ex) {
				throw new ExplainerAiException(FailureKind.TRANSIENT, "EXPLAINER_IMAGE_IO", ex.getMessage(), result.attempt());
			}
		} catch (EditorialImages.Failure ex) {
			throw new ExplainerAiException(ex.kind(), ex.code(), ex.getMessage(), ex.attempt());
		} catch (IOException ex) {
			throw new ExplainerAiException(FailureKind.TRANSIENT, "EXPLAINER_IMAGE_IO", ex.getMessage(), null);
		}
	}
}
