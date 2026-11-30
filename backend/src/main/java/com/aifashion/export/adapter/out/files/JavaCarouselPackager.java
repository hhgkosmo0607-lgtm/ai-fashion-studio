package com.aifashion.export.adapter.out.files;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import com.aifashion.export.application.port.CarouselPackager;

import org.springframework.stereotype.Component;

@Component
public class JavaCarouselPackager implements CarouselPackager {

	@Override
	public byte[] jpeg(byte[] png) {
		try {
			BufferedImage src = ImageIO.read(new ByteArrayInputStream(png));
			BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
			rgb.getGraphics().drawImage(src, 0, 0, null);
			ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(0.92f);
			var out = new ByteArrayOutputStream();
			try (var ios = new MemoryCacheImageOutputStream(out)) {
				writer.setOutput(ios);
				writer.write(null, new IIOImage(rgb, null, null), param);
			}
			finally {
				writer.dispose();
			}
			return out.toByteArray();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public byte[] zip(List<Entry> entries) {
		var out = new ByteArrayOutputStream();
		try (var zip = new ZipOutputStream(out)) {
			for (Entry e : entries) {
				zip.putNextEntry(new ZipEntry(e.name()));
				zip.write(e.bytes());
				zip.closeEntry();
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return out.toByteArray();
	}

}
