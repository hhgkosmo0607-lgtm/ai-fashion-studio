package com.aifashion.platform.image;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javax.imageio.ImageIO;

import com.aifashion.platform.color.ColorCluster;
import com.aifashion.platform.color.DominantColor;
import com.aifashion.platform.color.Rgb;

import org.springframework.stereotype.Component;

/**
 * Reads an image file and measures its dominant color. Keeps decoding out of the application layers that need the
 * color (analysis: measured garment color; quality: C1 color check).
 */
@Component
public class ImageColors {

	/**
	 * @param region where to look, or null for the whole image
	 * @param ignoreWhite skip near-white pixels (shop cut-out backgrounds)
	 */
	public Optional<Rgb> dominant(Path image, NormalizedBox region, boolean ignoreWhite) {
		var clusters = clusters(image, region, ignoreWhite);
		return clusters.isEmpty() ? Optional.empty() : Optional.of(clusters.getFirst().rgb());
	}

	/** The region's three main colors, largest share first; empty when the file cannot be read. */
	public List<ColorCluster> clusters(Path image, NormalizedBox region, boolean ignoreWhite) {
		try {
			BufferedImage img = ImageIO.read(image.toFile());
			if (img == null) {
				return List.of();
			}
			NormalizedBox box = region == null ? new NormalizedBox(0, 0, 1, 1) : region;
			var rect = new Rectangle((int) (box.x0() * img.getWidth()), (int) (box.y0() * img.getHeight()),
					(int) ((box.x1() - box.x0()) * img.getWidth()), (int) ((box.y1() - box.y0()) * img.getHeight()));
			return DominantColor.measure(img, rect, ignoreWhite ? DominantColor.nearWhiteBackground() : rgb -> false, 3);
		}
		catch (IOException e) {
			return List.of();
		}
	}

}
