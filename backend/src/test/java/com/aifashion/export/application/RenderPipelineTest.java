package com.aifashion.export.application;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import com.aifashion.export.adapter.out.render.PlaywrightHtmlRenderer;
import com.aifashion.export.adapter.out.video.FfmpegVideoEncoder;
import com.aifashion.export.application.port.VideoEncoder;
import com.aifashion.export.domain.ExportGate;
import com.aifashion.export.domain.ReelTimeline;
import com.aifashion.export.domain.Slide;
import com.aifashion.export.domain.SlideComposer;
import com.aifashion.export.domain.SlideFormat;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real Chromium and FFmpeg, no AI: all 25 slides render without gate problems, the carousel JPGs are 1080×1350 and
 * the reel is the carousel played as a 1080×1350 video. Writes the outputs to build/render-check for a look by eye.
 */
class RenderPipelineTest {

	static PlaywrightHtmlRenderer renderer;

	@BeforeAll
	static void start() {
		renderer = new PlaywrightHtmlRenderer();
	}

	@AfterAll
	static void stop() {
		renderer.destroy();
	}

	/**
	 * Visual check with real photos: RENDER_PHOTOS=<dir> holding cover.png and look01.png … look06.png.
	 * Without it every slide uses the generated placeholder.
	 */
	private static Path real(Object lookNumber, Path fallback) {
		String dir = System.getenv("RENDER_PHOTOS");
		if (dir == null) {
			return fallback;
		}
		Path file = Path.of(dir, lookNumber == null ? "cover.png" : "look" + lookNumber + ".png");
		return Files.exists(file) ? file : fallback;
	}

	@Test
	void carouselAndReel(@TempDir Path tmp) throws Exception {
		Path out = Files.createDirectories(Path.of("build/render-check"));
		Path photo = photo(tmp.resolve("photo.png"));
		var slides = new SlideComposer().compose(com.aifashion.export.domain.ExportDomainTestAccess.deck(), UUID::randomUUID, Instant.EPOCH);
		assertThat(slides.stream().filter(s -> s.format() == SlideFormat.CAROUSEL_4x5)).hasSize(SlideComposer.CAROUSEL_SLIDES);
		assertThat(slides).hasSize(SlideComposer.CAROUSEL_SLIDES);
		var html = new com.aifashion.export.adapter.out.render.MustacheSlideTemplate();
		var packager = new com.aifashion.export.adapter.out.files.JavaCarouselPackager();
		List<String> problems = new ArrayList<>();
		List<VideoEncoder.Scene> scenes = new ArrayList<>();
		for (Slide s : slides) {
			Map<String, Path> files = s.assetId() == null ? Map.of() : Map.of("assets/p.png", real(s.content().get("number"), photo));
			if (s.type() == com.aifashion.export.domain.SlideType.CLOSING) {
				files = new java.util.HashMap<>();
				for (Object entry : (List<?>) s.content().get("looks")) {
					files.put("assets/" + ((Map<?, ?>) entry).get("assetId") + ".png", real(((Map<?, ?>) entry).get("number"), photo));
				}
			}
			String url = s.assetId() == null ? null : "assets/p.png";
			var full = renderer.render(html.render(s, com.aifashion.export.application.port.SlideTemplate.Layer.FULL, "", url), files, s.format().width(),
					s.format().height(), 1, false, s.format().cssName());
			full.problems().forEach(p -> problems.add(s.format() + " " + s.position() + " " + p));
			var img = ImageIO.read(new ByteArrayInputStream(full.png()));
			assertThat(img.getWidth()).isEqualTo(s.format().width());
			assertThat(img.getHeight()).isEqualTo(s.format().height());
			String name = "%s-%02d.png".formatted(s.format() == SlideFormat.CAROUSEL_4x5 ? "carousel" : "reel", s.position());
			Files.write(out.resolve(name), full.png());
			if (s.format() == SlideFormat.CAROUSEL_4x5) {
				byte[] jpeg = packager.jpeg(full.png());
				assertThat(new ExportGate().checkSlideJpeg(name, img.getWidth(), img.getHeight(), jpeg.length)).isEmpty();
				// the reel is the carousel played as a video: a photo layer that zooms and a still text layer
				Path p = tmp.resolve("p" + s.position() + ".png");
				Path o = tmp.resolve("o" + s.position() + ".png");
				Files.write(p, renderer.render(html.render(s, com.aifashion.export.application.port.SlideTemplate.Layer.PHOTO, "", url), files, 1080, 1350, 2, false, "f45").png());
				byte[] overlay = renderer.render(html.render(s, com.aifashion.export.application.port.SlideTemplate.Layer.OVERLAY, "", url), files, 1080, 1350, 1, true, "f45").png();
				Files.write(o, overlay);
				if (s.assetId() != null) {
					// inside the photo pane the text layer must be transparent, or the photo never shows
					int x = s.type() == com.aifashion.export.domain.SlideType.OUTFIT ? (s.position() % 4 == 0 ? 810 : 270) : 540;
					int y = s.type() == com.aifashion.export.domain.SlideType.OUTFIT_DETAIL ? 300 : 700;
					int alpha = ImageIO.read(new ByteArrayInputStream(overlay)).getRGB(x, y) >>> 24;
					assertThat(alpha).as("overlay alpha over the photo, slide " + s.position()).isLessThan(10);
				}
				scenes.add(new VideoEncoder.Scene(p, o, s.position() % 2 == 0 ? VideoEncoder.Motion.ZOOM_IN : VideoEncoder.Motion.ZOOM_OUT, 1.015));
			}
		}
		assertThat(problems).isEmpty();

		var encoder = new FfmpegVideoEncoder(JsonMapper.builder().build());
		Path mp4 = out.resolve("reel.mp4");
		var timeline = ReelTimeline.of(scenes.size());
		encoder.encode(scenes, timeline, mp4);
		var probe = encoder.probe(mp4);
		assertThat(new ExportGate().checkReel(probe, timeline)).isEmpty();
		assertThat(probe.height()).isEqualTo(1350);
	}

	/** A stand-in for a generated photo: 1024×1536 with a figure-like block so crops are visible. */
	private static Path photo(Path file) throws Exception {
		var img = new BufferedImage(1024, 1536, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setPaint(new GradientPaint(0, 0, new Color(0xB9, 0xAE, 0x9F), 0, 1536, new Color(0x6E, 0x63, 0x58)));
		g.fillRect(0, 0, 1024, 1536);
		g.setColor(new Color(0x3B, 0x24, 0x18));
		g.fillRoundRect(380, 220, 264, 1120, 80, 80);
		g.setColor(new Color(0xE8, 0xD3, 0xC0));
		g.fillOval(452, 100, 120, 140);
		g.dispose();
		ImageIO.write(img, "png", file.toFile());
		return file;
	}

}
