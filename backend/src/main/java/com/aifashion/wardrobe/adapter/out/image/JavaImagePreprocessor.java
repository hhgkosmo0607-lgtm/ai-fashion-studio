package com.aifashion.wardrobe.adapter.out.image;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import com.aifashion.platform.DomainException;
import com.aifashion.wardrobe.application.port.ImagePreprocessor;

import org.springframework.stereotype.Component;

/**
 * JDK ImageIO plus TwelveMonkeys for JPEG and WebP; HEIC (iPhone photos) goes through the OS tool: macOS {@code sips},
 * Linux {@code heif-convert} (libheif)
 * because no Java decoder handles it.
 */
@Component
class JavaImagePreprocessor implements ImagePreprocessor {

	static final long MAX_PIXELS = 64_000_000L;
	static final int MAX_SIDE = 2048;

	@Override
	public Prepared prepare(byte[] upload) {
		String mime = sniff(upload);
		byte[] decodable = "image/heic".equals(mime) ? heicToPng(upload) : upload;
		int[] size = dimensions(decodable);
		if ((long) size[0] * size[1] > MAX_PIXELS) {
			throw new DomainException("IMAGE_TOO_LARGE", "image has more than 64 megapixels");
		}
		BufferedImage image = decode(decodable);
		if ("image/jpeg".equals(mime)) {
			image = ExifOrientation.apply(image, ExifOrientation.read(upload));
		}
		BufferedImage normalized = resize(toOpaqueRgb(image), MAX_SIDE);
		return new Prepared(mime, size[0], size[1], png(normalized), normalized.getWidth(), normalized.getHeight());
	}

	@Override
	public byte[] crop(byte[] normalizedPng, double x0, double y0, double x1, double y1) {
		BufferedImage image = decode(normalizedPng);
		int left = (int) Math.round(x0 * image.getWidth());
		int top = (int) Math.round(y0 * image.getHeight());
		int right = (int) Math.round(x1 * image.getWidth());
		int bottom = (int) Math.round(y1 * image.getHeight());
		return png(image.getSubimage(left, top, Math.max(1, right - left), Math.max(1, bottom - top)));
	}

	static String sniff(byte[] b) {
		if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
			return "image/jpeg";
		}
		if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
			return "image/png";
		}
		if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E'
				&& b[10] == 'B' && b[11] == 'P') {
			return "image/webp";
		}
		if (b.length > 12 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {
			String brand = new String(b, 8, 4, java.nio.charset.StandardCharsets.US_ASCII);
			if (brand.matches("hei[cxms]|hev[cxms]|mif1|msf1")) {
				return "image/heic";
			}
		}
		throw new DomainException("UNSUPPORTED_IMAGE", "only JPEG, PNG, WebP and HEIC images are supported");
	}

	private static int[] dimensions(byte[] bytes) {
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
			if (!readers.hasNext()) {
				throw new DomainException("UNSUPPORTED_IMAGE", "the image could not be read");
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(in);
				return new int[] { reader.getWidth(0), reader.getHeight(0) };
			}
			finally {
				reader.dispose();
			}
		}
		catch (IOException e) {
			throw new DomainException("UNSUPPORTED_IMAGE", "the image could not be read");
		}
	}

	private static BufferedImage decode(byte[] bytes) {
		try {
			BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
			if (image == null) {
				throw new DomainException("UNSUPPORTED_IMAGE", "the image could not be decoded");
			}
			return image;
		}
		catch (IOException e) {
			throw new DomainException("UNSUPPORTED_IMAGE", "the image could not be decoded");
		}
	}

	/** Transparent PNG product shots get a white background, like a shop's cut-out photo. */
	private static BufferedImage toOpaqueRgb(BufferedImage source) {
		BufferedImage rgb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = rgb.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
		g.drawImage(source, 0, 0, null);
		g.dispose();
		return rgb;
	}

	/** Halves in steps before the last bicubic pass; one big bicubic step aliases fine textures like tweed. */
	static BufferedImage resize(BufferedImage image, int maxSide) {
		int longSide = Math.max(image.getWidth(), image.getHeight());
		if (longSide <= maxSide) {
			return image;
		}
		double scale = (double) maxSide / longSide;
		int targetW = Math.max(1, (int) Math.round(image.getWidth() * scale));
		int targetH = Math.max(1, (int) Math.round(image.getHeight() * scale));
		BufferedImage current = image;
		while (current.getWidth() / 2 >= targetW && current.getHeight() / 2 >= targetH) {
			current = draw(current, current.getWidth() / 2, current.getHeight() / 2);
		}
		return draw(current, targetW, targetH);
	}

	private static BufferedImage draw(BufferedImage source, int w, int h) {
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.drawImage(source, 0, 0, w, h, null);
		g.dispose();
		return out;
	}

	static byte[] png(BufferedImage image) {
		try {
			var out = new ByteArrayOutputStream();
			ImageIO.write(image, "png", out);
			return out.toByteArray();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** No Java decoder handles HEIC, so each OS's own converter does it. */
	static java.util.List<String> heicCommand(Path in, Path out) {
		boolean mac = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");
		return mac ? java.util.List.of("sips", "-s", "format", "png", in.toString(), "--out", out.toString())
				: java.util.List.of("heif-convert", in.toString(), out.toString());
	}

	private static byte[] heicToPng(byte[] heic) {
		Path dir = null;
		try {
			dir = Files.createTempDirectory("heic-");
			Path in = Files.write(dir.resolve("in.heic"), heic);
			Path out = dir.resolve("out.png");
			Process p = new ProcessBuilder(heicCommand(in, out))
				.redirectErrorStream(true)
				.redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.start();
			if (!p.waitFor(60, TimeUnit.SECONDS) || p.exitValue() != 0 || !Files.exists(out)) {
				p.destroyForcibly();
				throw new DomainException("UNSUPPORTED_IMAGE", "the HEIC photo could not be converted");
			}
			return Files.readAllBytes(out);
		}
		catch (IOException e) {
			throw new DomainException("UNSUPPORTED_IMAGE", "the HEIC photo could not be converted");
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new DomainException("UNSUPPORTED_IMAGE", "interrupted while converting HEIC");
		}
		finally {
			if (dir != null) {
				try (var files = Files.list(dir)) {
					for (Path f : files.toList()) {
						Files.deleteIfExists(f);
					}
					Files.deleteIfExists(dir);
				}
				catch (IOException ignored) {
					// temp dir cleanup is best effort
				}
			}
		}
	}

	/**
	 * Reads the EXIF orientation tag from a JPEG's APP1 segment. Phone photos are stored sideways and
	 * rely on this tag; once metadata is stripped the pixels themselves must be upright.
	 */
	static final class ExifOrientation {

		private ExifOrientation() {
		}

		static int read(byte[] jpeg) {
			int pos = 2;
			while (pos + 4 < jpeg.length && (jpeg[pos] & 0xFF) == 0xFF) {
				int marker = jpeg[pos + 1] & 0xFF;
				int length = ((jpeg[pos + 2] & 0xFF) << 8) | (jpeg[pos + 3] & 0xFF);
				if (marker == 0xE1 && pos + 10 < jpeg.length && jpeg[pos + 4] == 'E' && jpeg[pos + 5] == 'x'
						&& jpeg[pos + 6] == 'i' && jpeg[pos + 7] == 'f') {
					return fromTiff(jpeg, pos + 10, Math.min(jpeg.length, pos + 2 + length));
				}
				if (marker == 0xDA) {
					break;
				}
				pos += 2 + length;
			}
			return 1;
		}

		private static int fromTiff(byte[] b, int tiff, int end) {
			if (tiff + 8 > end) {
				return 1;
			}
			boolean little = b[tiff] == 'I';
			int ifd = tiff + u32(b, tiff + 4, little);
			if (ifd + 2 > end) {
				return 1;
			}
			int entries = u16(b, ifd, little);
			for (int i = 0; i < entries; i++) {
				int entry = ifd + 2 + i * 12;
				if (entry + 12 > end) {
					break;
				}
				if (u16(b, entry, little) == 0x0112) {
					int value = u16(b, entry + 8, little);
					return value >= 1 && value <= 8 ? value : 1;
				}
			}
			return 1;
		}

		private static int u16(byte[] b, int at, boolean little) {
			return little ? (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8 : (b[at] & 0xFF) << 8 | (b[at + 1] & 0xFF);
		}

		private static int u32(byte[] b, int at, boolean little) {
			return little ? u16(b, at, true) | u16(b, at + 2, true) << 16 : u16(b, at, false) << 16 | u16(b, at + 2, false);
		}

		static BufferedImage apply(BufferedImage image, int orientation) {
			if (orientation == 1) {
				return image;
			}
			int w = image.getWidth();
			int h = image.getHeight();
			boolean swap = orientation >= 5;
			AffineTransform t = new AffineTransform();
			switch (orientation) {
				case 2 -> { t.translate(w, 0); t.scale(-1, 1); }
				case 3 -> { t.translate(w, h); t.rotate(Math.PI); }
				case 4 -> { t.translate(0, h); t.scale(1, -1); }
				case 5 -> { t.rotate(-Math.PI / 2); t.scale(-1, 1); }
				case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }
				case 7 -> { t.scale(-1, 1); t.translate(-h, 0); t.translate(0, w); t.rotate(3 * Math.PI / 2); }
				case 8 -> { t.translate(0, w); t.rotate(3 * Math.PI / 2); }
				default -> { return image; }
			}
			BufferedImage out = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = out.createGraphics();
			g.drawImage(image, t, null);
			g.dispose();
			return out;
		}

	}

}
