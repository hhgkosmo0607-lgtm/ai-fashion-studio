package com.aifashion.platform.color;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

class DominantColorTest {

	@Test
	void measuresSixtyPercentRedAndFortyPercentBlue() {
		BufferedImage image = blocks(100, 100, 60);
		assertRedAndBlue(DominantColor.measure(image, new Rectangle(100, 100), rgb -> false, 2));
	}

	@Test
	void excludesWhiteAndNormalizesRemainingShares() {
		BufferedImage image = blocks(100, 100, 60);
		for (int y = 50; y < 100; y++) {
			for (int x = 0; x < 100; x++) {
				image.setRGB(x, y, 0xFFFFFF);
			}
		}
		assertRedAndBlue(DominantColor.measure(image, new Rectangle(100, 100), DominantColor.nearWhiteBackground(), 2));
	}

	@Test
	void whiteThresholdRequiresAllThreeChannels() {
		assertThat(DominantColor.nearWhiteBackground().test(new Rgb(235, 235, 235))).isTrue();
		assertThat(DominantColor.nearWhiteBackground().test(new Rgb(234, 255, 255))).isFalse();
		assertThat(DominantColor.nearWhiteBackground().test(new Rgb(255, 234, 255))).isFalse();
		assertThat(DominantColor.nearWhiteBackground().test(new Rgb(255, 255, 234))).isFalse();
	}

	@Test
	void honorsRegionAndClipsToImageBounds() {
		BufferedImage image = blocks(100, 100, 60);
		List<ColorCluster> clusters = DominantColor.measure(image, new Rectangle(60, 10, 80, 100), rgb -> false, 3);
		assertThat(clusters).hasSize(1);
		assertThat(clusters.getFirst().rgb()).isEqualTo(new Rgb(0, 0, 255));
		assertThat(clusters.getFirst().share()).isEqualTo(1.0);
	}

	@Test
	void returnsEmptyWhenNoPixelsRemain() {
		BufferedImage image = blocks(10, 10, 6);
		assertThat(DominantColor.measure(image, new Rectangle(10, 10), rgb -> true, 2)).isEmpty();
		assertThat(DominantColor.measure(image, new Rectangle(20, 20, 5, 5), rgb -> false, 2)).isEmpty();
		assertThat(DominantColor.measure(image, new Rectangle(0, 0), rgb -> false, 2)).isEmpty();
	}

	@Test
	void handlesMoreClustersThanPixelsAndDistinctColors() {
		BufferedImage image = blocks(2, 1, 1);
		assertThat(DominantColor.measure(image, new Rectangle(2, 1), rgb -> false, 10)).hasSize(2);
		assertThat(DominantColor.measure(image, new Rectangle(1, 1), rgb -> false, 10)).hasSize(1);
	}

	@Test
	void usesLabMeanForOneCluster() {
		BufferedImage image = blocks(10, 1, 6);
		ColorCluster cluster = DominantColor.measure(image, new Rectangle(10, 1), rgb -> false, 1).getFirst();
		Lab red = ColorSpace.toLab(new Rgb(255, 0, 0));
		Lab blue = ColorSpace.toLab(new Rgb(0, 0, 255));
		assertThat(cluster.lab().l()).isCloseTo(0.6 * red.l() + 0.4 * blue.l(), within(1e-10));
		assertThat(cluster.lab().a()).isCloseTo(0.6 * red.a() + 0.4 * blue.a(), within(1e-10));
		assertThat(cluster.lab().b()).isCloseTo(0.6 * red.b() + 0.4 * blue.b(), within(1e-10));
		assertThat(cluster.rgb()).isEqualTo(ColorSpace.toRgb(cluster.lab()));
		assertThat(cluster.share()).isEqualTo(1.0);
	}

	@Test
	void samplesAcrossLargeRegionAtMostTwentyThousandTimes() {
		BufferedImage image = blocks(400, 300, 240);
		AtomicInteger visited = new AtomicInteger();
		List<ColorCluster> clusters = DominantColor.measure(image, new Rectangle(400, 300), rgb -> {
			visited.incrementAndGet();
			return false;
		}, 2);
		assertThat(visited.get()).isEqualTo(20_000);
		assertRedAndBlue(clusters);
	}

	@Test
	void repeatsExactlyForManyColors() {
		BufferedImage image = new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB);
		Random random = new Random(7);
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				image.setRGB(x, y, random.nextInt(0x1000000));
			}
		}
		List<ColorCluster> first = DominantColor.measure(image, new Rectangle(60, 40), rgb -> false, 3);
		assertThat(first).isEqualTo(DominantColor.measure(image, new Rectangle(60, 40), rgb -> false, 3));
		assertThat(first).hasSize(3);
		assertThat(first.stream().mapToDouble(ColorCluster::share).sum()).isCloseTo(1, within(1e-12));
		assertThat(first).extracting(ColorCluster::share).isSortedAccordingTo(java.util.Comparator.reverseOrder());
	}

	@Test
	void rejectsNonPositiveClusterCounts() {
		BufferedImage image = blocks(1, 1, 1);
		assertThatIllegalArgumentException()
			.isThrownBy(() -> DominantColor.measure(image, new Rectangle(1, 1), rgb -> false, 0));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> DominantColor.measure(image, new Rectangle(1, 1), rgb -> false, -1));
	}

	private static BufferedImage blocks(int width, int height, int redWidth) {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				image.setRGB(x, y, x < redWidth ? 0xFF0000 : 0x0000FF);
			}
		}
		return image;
	}

	private static void assertRedAndBlue(List<ColorCluster> clusters) {
		assertThat(clusters).hasSize(2);
		assertThat(clusters.get(0).rgb()).isEqualTo(new Rgb(255, 0, 0));
		assertThat(clusters.get(0).share()).isCloseTo(0.6, within(0.02));
		assertThat(clusters.get(1).rgb()).isEqualTo(new Rgb(0, 0, 255));
		assertThat(clusters.get(1).share()).isCloseTo(0.4, within(0.02));
		assertThat(clusters.stream().mapToDouble(ColorCluster::share).sum()).isCloseTo(1, within(1e-12));
	}

}
