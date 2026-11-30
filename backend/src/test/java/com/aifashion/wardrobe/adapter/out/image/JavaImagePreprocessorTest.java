package com.aifashion.wardrobe.adapter.out.image;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import com.aifashion.platform.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JavaImagePreprocessorTest {

	private final JavaImagePreprocessor preprocessor = new JavaImagePreprocessor();

	@Test
	void largeJpegIsResizedToMaxSideAsPng() throws IOException {
		var prepared = preprocessor.prepare(encode(image(3000, 4500, Color.DARK_GRAY), "jpg"));
		assertThat(prepared.originalMime()).isEqualTo("image/jpeg");
		assertThat(prepared.originalWidth()).isEqualTo(3000);
		assertThat(prepared.height()).isEqualTo(2048);
		assertThat(prepared.width()).isEqualTo(1365);
		assertThat(JavaImagePreprocessor.sniff(prepared.normalizedPng())).isEqualTo("image/png");
	}

	@Test
	void transparentPngGetsWhiteBackground() throws IOException {
		var transparent = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
		var prepared = preprocessor.prepare(encode(transparent, "png"));
		var out = ImageIO.read(new ByteArrayInputStream(prepared.normalizedPng()));
		assertThat(out.getRGB(5, 5) & 0xFFFFFF).isEqualTo(0xFFFFFF);
	}

	@Test
	void rejectsUnknownFormatsByContentNotName() {
		assertThatThrownBy(() -> preprocessor.prepare("GIF89a....".getBytes())).isInstanceOf(DomainException.class)
			.extracting(e -> ((DomainException) e).code())
			.isEqualTo("UNSUPPORTED_IMAGE");
	}

	@Test
	void rejectsMoreThan64MegapixelsWithoutDecoding() {
		// a bare PNG header that claims 10000 x 7000; decoding would need ~280 MB
		assertThatThrownBy(() -> preprocessor.prepare(pngHeader(10_000, 7_000))).isInstanceOf(DomainException.class)
			.extracting(e -> ((DomainException) e).code())
			.isEqualTo("IMAGE_TOO_LARGE");
	}

	@Test
	void exifOrientationSixRotatesClockwise() {
		var landscape = image(40, 20, Color.RED);
		landscape.setRGB(0, 0, Color.BLUE.getRGB());
		var upright = JavaImagePreprocessor.ExifOrientation.apply(landscape, 6);
		assertThat(upright.getWidth()).isEqualTo(20);
		assertThat(upright.getHeight()).isEqualTo(40);
		// top-left pixel ends up top-right after a 90° clockwise turn
		assertThat(upright.getRGB(19, 0)).isEqualTo(Color.BLUE.getRGB());
	}

	@Test
	void cropUsesFractions() throws IOException {
		var png = JavaImagePreprocessor.png(image(200, 100, Color.WHITE));
		var cropped = ImageIO.read(new ByteArrayInputStream(preprocessor.crop(png, 0.25, 0.1, 0.75, 0.9)));
		assertThat(cropped.getWidth()).isEqualTo(100);
		assertThat(cropped.getHeight()).isEqualTo(80);
	}

	private static BufferedImage image(int w, int h, Color color) {
		var img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setColor(color);
		g.fillRect(0, 0, w, h);
		g.dispose();
		return img;
	}

	private static byte[] encode(BufferedImage img, String format) throws IOException {
		var out = new ByteArrayOutputStream();
		ImageIO.write(img, format, out);
		return out.toByteArray();
	}

	private static byte[] pngHeader(int w, int h) {
		var ihdr = ByteBuffer.allocate(17).put("IHDR".getBytes()).putInt(w).putInt(h).put((byte) 8).put((byte) 2)
			.put((byte) 0).put((byte) 0).put((byte) 0).array();
		var crc = new CRC32();
		crc.update(ihdr);
		return ByteBuffer.allocate(8 + 4 + 17 + 4)
			.put(new byte[] { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n' })
			.putInt(13)
			.put(ihdr)
			.putInt((int) crc.getValue())
			.array();
	}

}
