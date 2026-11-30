package com.aifashion.quality.application;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import com.aifashion.platform.image.ImageColors;
import com.aifashion.platform.image.NormalizedBox;
import com.aifashion.quality.api.EvaluationInput;
import com.aifashion.quality.application.port.ImageJudge;
import com.aifashion.quality.application.port.QualityReportRepository;
import com.aifashion.quality.domain.JudgeReading;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** C1 color, measured on a real image file (review of 2026-11-27). */
class QualityServiceColorTest {

	static final String COAT = "#3B2418";

	final ImageJudge judge = mock(ImageJudge.class);
	final QualityService quality = new QualityService(judge, mock(QualityReportRepository.class), new ImageColors());

	QualityServiceColorTest() {
		var reading = new JudgeReading(new NormalizedBox(0, 0, 1, 1), new NormalizedBox(0.3, 0.05, 0.7, 0.88),
				List.of(true, true), 4.5, 4.5, "clear", 4.5, 4.5, 4.5, false, "좋음", List.of());
		when(judge.judge(any())).thenReturn(new ImageJudge.Reading(reading, "{}", null));
	}

	/** The open coat: the knit under it is the biggest single color of the measured area. */
	static Path openCoat(Path dir) throws Exception {
		var img = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setColor(Color.decode(COAT));
		g.fillRect(0, 0, 100, 100);
		g.setColor(Color.decode("#D8CBB3"));
		// inside the measured core (the middle 60%) the knit covers 55%, the coat 45%
		g.fillRect(34, 0, 33, 100);
		g.dispose();
		Path file = dir.resolve("look.png");
		ImageIO.write(img, "png", file.toFile());
		return file;
	}

	EvaluationInput input(Path image, String hex) {
		return new EvaluationInput(UUID.randomUUID(), image, image, image, "coat", hex, "suede", List.of("collar", "pockets"),
				"look", "arcades", true);
	}

	@Test
	void anOpenCoatIsJudgedByTheCoatNotTheKnitUnderIt(@TempDir Path dir) throws Exception {
		var result = quality.evaluate(input(openCoat(dir), COAT));
		assertThat(result.scores().get("C1").passed()).isTrue();
	}

	@Test
	void aWrongColorStillFails(@TempDir Path dir) throws Exception {
		var result = quality.evaluate(input(openCoat(dir), "#1F4E8C"));
		assertThat(result.scores().get("C1").passed()).isFalse();
	}

	/** It used to compare with grey (#808080) and fail every image, each failure making a new one. */
	@Test
	void noConfirmedColorWarnsInsteadOfFailing(@TempDir Path dir) throws Exception {
		var result = quality.evaluate(input(openCoat(dir), null));
		assertThat(result.scores().get("C1").passed()).isTrue();
		assertThat(Files.exists(dir.resolve("look.png"))).isTrue();
	}
}
