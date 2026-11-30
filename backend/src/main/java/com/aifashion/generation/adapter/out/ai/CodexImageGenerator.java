package com.aifashion.generation.adapter.out.ai;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import javax.imageio.ImageIO;

import com.aifashion.generation.application.port.ImageGenerationException;
import com.aifashion.generation.application.port.ImageGenerator;
import com.aifashion.generation.domain.PromptSpec;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.api.FailureKind;
import com.aifashion.platform.codex.CodexCli;
import com.aifashion.platform.codex.CodexFailure;
import com.aifashion.platform.codex.CodexRequest;
import com.aifashion.platform.codex.CodexResult;
import com.aifashion.platform.money.Money;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * GPT Image 2 through Codex on the ChatGPT plan (ADR-003). The plan has no size parameter: output is 1024×1536.
 */
@Component
class CodexImageGenerator implements ImageGenerator {

	private static final Duration TIMEOUT = Duration.ofMinutes(6);

	private final CodexCli codex;
	private final Path codexImages;

	@Autowired
	CodexImageGenerator(CodexCli codex) {
		this(codex, Path.of(System.getProperty("user.home"), ".codex", "generated_images"));
	}

	CodexImageGenerator(CodexCli codex, Path codexImages) {
		this.codex = codex;
		this.codexImages = codexImages;
	}

	@Override
	public Result generate(PromptSpec prompt, List<Path> references, Path workDir, String fileName) {
		CodexResult result;
		try {
			result = codex.run(new CodexRequest(prompt.text(), references, null, prompt.model(), "medium", TIMEOUT, workDir, true));
		}
		catch (CodexFailure f) {
			throw new ImageGenerationException(switch (f.kind()) {
				case QUOTA_EXHAUSTED -> FailureKind.QUOTA_EXHAUSTED;
				case TIMEOUT -> FailureKind.TIMEOUT;
				case UNAVAILABLE -> FailureKind.TRANSIENT;
				case FAILED -> FailureKind.PERMANENT;
			}, "CODEX_" + f.kind(), f.getMessage(), attempt(prompt, null, 0));
		}
		Path image = workDir.resolve(fileName);
		if (!Files.isRegularFile(image)) {
			recoverFromRunFolder(result.threadId(), image);
		}
		if (!Files.isRegularFile(image)) {
			String said = result.lastMessage().toLowerCase();
			boolean refused = said.contains("can't") || said.contains("cannot") || said.contains("unable")
					|| said.contains("policy") || said.contains("not able");
			throw new ImageGenerationException(refused ? FailureKind.POLICY_REJECTED : FailureKind.TRANSIENT,
					refused ? "IMAGE_REFUSED" : "IMAGE_MISSING", truncate(result.lastMessage()), attempt(prompt, result, 0));
		}
		try {
			BufferedImage img = ImageIO.read(image.toFile());
			if (img == null) {
				throw new ImageGenerationException(FailureKind.TRANSIENT, "IMAGE_UNREADABLE", "saved file is not an image",
						attempt(prompt, result, 0));
			}
			return new Result(image, img.getWidth(), img.getHeight(), attempt(prompt, result, 1));
		}
		catch (IOException e) {
			throw new ImageGenerationException(FailureKind.TRANSIENT, "IMAGE_UNREADABLE", e.getMessage(),
					attempt(prompt, result, 0));
		}
	}

	/**
	 * Codex keeps every generated image under ~/.codex/generated_images/{thread id}. If the agent did not copy the file
	 * into the work folder, take it from this run's own folder, and only when exactly one image is there; anything else
	 * could be another run's picture.
	 */
	void recoverFromRunFolder(String threadId, Path target) {
		if (threadId == null) {
			return;
		}
		Path folder = codexImages.resolve(threadId);
		if (!Files.isDirectory(folder)) {
			return;
		}
		try (var files = Files.list(folder)) {
			List<Path> images = files.filter(f -> f.toString().endsWith(".png")).toList();
			if (images.size() == 1) {
				Files.copy(images.getFirst(), target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			}
		}
		catch (IOException ignored) {
			// nothing recovered; the caller reports the missing image
		}
	}

	private static AttemptRecord attempt(PromptSpec prompt, CodexResult result, int images) {
		return new AttemptRecord("openai-codex", prompt.model() + "+gpt-image-2",
				prompt.references().isEmpty() ? AttemptRecord.Operation.GENERATE : AttemptRecord.Operation.EDIT, prompt.hash(),
				null, result == null ? null : result.inputTokens(), result == null ? null : result.outputTokens(), images,
				Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, result == null ? 0 : result.latencyMs());
	}

	private static String truncate(String s) {
		return s.length() > 300 ? s.substring(0, 300) + "…" : s;
	}

}
