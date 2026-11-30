package com.aifashion.export.domain;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.export.application.ExplainerSlideComposition;
import com.aifashion.explainer.api.ManuscriptView;
import com.aifashion.export.adapter.out.render.MustacheSlideTemplate;
import com.aifashion.export.adapter.out.render.PlaywrightHtmlRenderer;
import com.aifashion.export.application.port.SlideTemplate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ExplainerRenderPipelineTest {
	private static PlaywrightHtmlRenderer renderer;

	@BeforeAll static void start() { renderer = new PlaywrightHtmlRenderer(); }
	@AfterAll static void stop() { renderer.destroy(); }

	@Test void trialManuscriptsRenderWithoutGateProblems() throws Exception {
		Path out = Files.createDirectories(Path.of("build/render-check-explainer"));
		var template = new MustacheSlideTemplate();
		List<String> problems = new ArrayList<>();
		for (String topic : List.of("twill-herringbone-v4", "twill-herringbone-v2", "suede", "balmacaan")) {
			var manuscript = ExplainerSlideComposerTest.view(topic);
			for (Slide slide : new ExplainerSlideComposer().compose(UUID.randomUUID(), ExplainerSlideComposition.source(manuscript, List.of()), UUID::randomUUID, Instant.EPOCH)) {
				var result = renderer.render(template.render(slide, SlideTemplate.Layer.FULL, "", null), java.util.Map.of(),
						slide.format().width(), slide.format().height(), 1, false, slide.format().cssName());
				result.problems().forEach(p -> problems.add(topic + " " + slide.format() + " " + slide.position() + ": " + p));
				String suffix = slide.format() == SlideFormat.CAROUSEL_4x5 ? "" : "-reel";
				Files.write(out.resolve("%s-%02d%s.png".formatted(topic, slide.position(), suffix)), result.png());
			}
		}
		assertThat(problems).isEmpty();
	}

	/**
	 * An image-led v5 piece (military theme, photos on eight pages, timeline, swatches) passes the gate in both formats.
	 * EXPLAINER_PHOTOS=<dir of png files> renders with real photos (used in turn) for a look by eye.
	 */
	@Test void imageLedPieceRendersWithoutGateProblems() throws Exception {
		Path out = Files.createDirectories(Path.of("build/render-check-explainer"));
		var manuscript = ExplainerSlideComposerTest.view("flight-jacket-v5");
		List<ExplainerView.ImageView> images = new ArrayList<>();
		java.util.Map<String, Path> assets = new java.util.HashMap<>();
		String real = System.getenv("EXPLAINER_PHOTOS");
		List<Path> pool = new ArrayList<>();
		if (real != null) {
			try (var files = Files.list(Path.of(real))) {
				files.filter(f -> f.toString().endsWith(".png")).sorted().forEach(pool::add);
			}
		}
		for (var slide : manuscript.slides()) {
			if (slide.photo() == null) {
				continue;
			}
			UUID imageId = UUID.randomUUID();
			Path asset = out.resolve(imageId + ".png");
			if (pool.isEmpty()) {
				ImageIO.write(new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB), "png", asset.toFile());
			}
			else {
				Files.copy(pool.get(images.size() % pool.size()), asset);
			}
			images.add(new ExplainerView.ImageView(slide.id(), imageId, "ACCEPTED", 1, null));
			assets.put("assets/" + imageId + ".png", asset);
		}
		var slides = new ExplainerSlideComposer().compose(UUID.randomUUID(), ExplainerSlideComposition.source(manuscript, images),
				UUID::randomUUID, Instant.EPOCH);
		assertThat(slides.stream().filter(s -> s.format() == SlideFormat.CAROUSEL_4x5 && s.content().containsKey("photoId"))).hasSize(10);
		assertThat(slides.getFirst().content()).containsKey("caption");
		assertThat(slides).allSatisfy(s -> assertThat(s.content()).containsEntry("theme", "military"));
		assertThat(slides.stream().filter(s -> s.type() == SlideType.EX_CLOSING)).hasSize(1);
		var template = new MustacheSlideTemplate();
		List<String> problems = new ArrayList<>();
		for (Slide slide : slides) {
			var result = renderer.render(template.render(slide, SlideTemplate.Layer.FULL, "", null), assets, slide.format().width(),
					slide.format().height(), 1, false, slide.format().cssName());
			result.problems().forEach(p -> problems.add(slide.format() + " " + slide.position() + ": " + p));
			Files.write(out.resolve("photo-%s-%02d.png".formatted(slide.format(), slide.position())), result.png());
		}
		assets.values().forEach(file -> file.toFile().delete());
		assertThat(problems).isEmpty();
	}

	/** The Chinese edition: same pages with the Chinese faces, the brand line in both scripts, no gate problems. */
	@Test void chineseEditionRendersWithoutGateProblems() throws Exception {
		Path out = Files.createDirectories(Path.of("build/render-check-explainer"));
		var manuscript = ExplainerSlideComposerTest.view("twill-herringbone-zh");
		var template = new MustacheSlideTemplate();
		List<String> problems = new ArrayList<>();
		for (Slide page : new ExplainerSlideComposer().compose(UUID.randomUUID(), ExplainerSlideComposition.source(manuscript, List.of()),
				UUID::randomUUID, Instant.EPOCH).stream().filter(s -> s.format() == SlideFormat.CAROUSEL_4x5).toList()) {
			var content = new java.util.LinkedHashMap<>(page.content());
			content.put("lang", "zh");
			Slide slide = page.withContent(content, Instant.EPOCH);
			String html = template.render(slide, SlideTemplate.Layer.FULL, "", null);
			assertThat(html).contains("fonts-zh.css").contains("lang=\"zh-CN\"");
			var result = renderer.render(html, java.util.Map.of(), 1080, 1350, 1, false, "f45");
			result.problems().forEach(p -> problems.add(slide.position() + ": " + p));
			Files.write(out.resolve("zh-%02d.png".formatted(slide.position())), result.png());
		}
		assertThat(problems).isEmpty();
	}

	/** Each genre's theme renders the same pages legibly (fonts, sizes, overflow). */
	@Test void everyThemePassesTheGate() throws Exception {
		Path out = Files.createDirectories(Path.of("build/render-check-explainer"));
		var base = ExplainerSlideComposerTest.view("twill-herringbone-v4");
		var template = new MustacheSlideTemplate();
		List<String> problems = new ArrayList<>();
		for (String genre : List.of("HERITAGE", "MILITARY", "WORKWEAR", "MINIMAL", "STREET", "SOFT")) {
			var manuscript = new ManuscriptView(base.topic(), base.titleKo(), base.titleEn(), base.slides(), genre);
			var slides = new ExplainerSlideComposer().compose(UUID.randomUUID(), ExplainerSlideComposition.source(manuscript, List.of()),
					UUID::randomUUID, Instant.EPOCH);
			for (Slide slide : slides.stream().filter(s -> s.format() == SlideFormat.CAROUSEL_4x5 && List.of(1, 2, 6, 11).contains(s.position())).toList()) {
				var result = renderer.render(template.render(slide, SlideTemplate.Layer.FULL, "", null), java.util.Map.of(),
						slide.format().width(), slide.format().height(), 1, false, slide.format().cssName());
				result.problems().forEach(p -> problems.add(genre + " " + slide.position() + ": " + p));
				Files.write(out.resolve("theme-%s-%02d.png".formatted(genre.toLowerCase(), slide.position())), result.png());
			}
		}
		assertThat(problems).isEmpty();
	}
}
