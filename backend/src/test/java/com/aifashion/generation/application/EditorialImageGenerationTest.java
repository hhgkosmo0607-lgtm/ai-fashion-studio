package com.aifashion.generation.application;

import java.nio.file.Path;

import com.aifashion.generation.application.port.ImageGenerationException;
import com.aifashion.generation.application.port.ImageGenerator;
import com.aifashion.generation.api.EditorialImages;
import com.aifashion.jobs.api.FailureKind;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EditorialImageGenerationTest {
	@Test
	void sendsTextWithoutReferencesAndReturnsImage() {
		ImageGenerator fake = (prompt, references, workDir, fileName) -> {
			assertThat(prompt.model()).isEqualTo("image-test");
			assertThat(prompt.text()).isEqualTo("brief");
			assertThat(references).isEmpty();
			return new ImageGenerator.Result(workDir.resolve(fileName), 2, 3, null);
		};
		var result = new EditorialImageGeneration(fake, "image-test").generate("brief", Path.of("work"), "a.png");
		assertThat(result.image()).isEqualTo(Path.of("work/a.png"));
		assertThat(result.width()).isEqualTo(2);
	}

	@Test
	void mapsGeneratorFailureToPublicFailure() {
		ImageGenerator fake = (prompt, references, workDir, fileName) -> {
			throw new ImageGenerationException(FailureKind.POLICY_REJECTED, "REFUSED", "no", null);
		};
		assertThatThrownBy(() -> new EditorialImageGeneration(fake, "image-test")
				.generate("brief", Path.of("work"), "a.png"))
				.isInstanceOf(EditorialImages.Failure.class)
				.satisfies(e -> assertThat(((EditorialImages.Failure) e).code()).isEqualTo("REFUSED"));
	}
}
