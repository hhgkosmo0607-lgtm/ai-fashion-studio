package com.aifashion.platform.color;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.function.Predicate;

public final class DominantColor {

	private static final int MAX_SAMPLES = 20_000;

	private static final int MAX_ITERATIONS = 30;

	private DominantColor() {
	}

	public static List<ColorCluster> measure(BufferedImage image, Rectangle region, Predicate<Rgb> exclude, int k) {
		Objects.requireNonNull(image, "image");
		Objects.requireNonNull(region, "region");
		Objects.requireNonNull(exclude, "exclude");
		if (k <= 0) {
			throw new IllegalArgumentException("k must be positive");
		}
		Rectangle bounds = region.intersection(new Rectangle(image.getWidth(), image.getHeight()));
		if (bounds.isEmpty()) {
			return List.of();
		}
		List<Lab> samples = sample(image, bounds, exclude);
		if (samples.isEmpty()) {
			return List.of();
		}
		List<Lab> centers = initialize(samples, Math.min(k, samples.size()));
		int[] assignments = new int[samples.size()];
		Arrays.fill(assignments, -1);
		int[] counts = new int[centers.size()];
		for (int iteration = 0; iteration < MAX_ITERATIONS; iteration++) {
			Arrays.fill(counts, 0);
			double[][] sums = new double[centers.size()][3];
			boolean changed = false;
			for (int i = 0; i < samples.size(); i++) {
				Lab sample = samples.get(i);
				int cluster = nearest(sample, centers);
				changed |= assignments[i] != cluster;
				assignments[i] = cluster;
				counts[cluster]++;
				sums[cluster][0] += sample.l();
				sums[cluster][1] += sample.a();
				sums[cluster][2] += sample.b();
			}
			for (int i = 0; i < centers.size(); i++) {
				if (counts[i] > 0) {
					centers.set(i, new Lab(sums[i][0] / counts[i], sums[i][1] / counts[i], sums[i][2] / counts[i]));
				}
			}
			if (!changed) {
				break;
			}
		}
		List<ColorCluster> result = new ArrayList<>();
		for (int i = 0; i < centers.size(); i++) {
			if (counts[i] > 0) {
				Lab lab = centers.get(i);
				result.add(new ColorCluster(ColorSpace.toRgb(lab), lab, counts[i] / (double) samples.size()));
			}
		}
		result.sort(Comparator.comparingDouble(ColorCluster::share).reversed());
		return List.copyOf(result);
	}

	public static Predicate<Rgb> nearWhiteBackground() {
		return rgb -> rgb.r() >= 235 && rgb.g() >= 235 && rgb.b() >= 235;
	}

	private static List<Lab> sample(BufferedImage image, Rectangle bounds, Predicate<Rgb> exclude) {
		long area = (long) bounds.width * bounds.height;
		int count = (int) Math.min(area, MAX_SAMPLES);
		List<Lab> samples = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			long offset = (long) ((i + 0.5) * area / count);
			int pixel = image.getRGB(bounds.x + (int) (offset % bounds.width), bounds.y + (int) (offset / bounds.width));
			Rgb rgb = new Rgb((pixel >> 16) & 255, (pixel >> 8) & 255, pixel & 255);
			if (!exclude.test(rgb)) {
				samples.add(ColorSpace.toLab(rgb));
			}
		}
		return samples;
	}

	private static List<Lab> initialize(List<Lab> samples, int k) {
		Random random = new Random(42);
		List<Lab> centers = new ArrayList<>();
		centers.add(samples.get(random.nextInt(samples.size())));
		double[] distances = new double[samples.size()];
		Arrays.fill(distances, Double.POSITIVE_INFINITY);
		while (centers.size() < k) {
			double total = 0;
			Lab latest = centers.getLast();
			for (int i = 0; i < samples.size(); i++) {
				distances[i] = Math.min(distances[i], squaredDistance(samples.get(i), latest));
				total += distances[i];
			}
			// Identical colors cannot supply another distinct center.
			if (total == 0) {
				break;
			}
			double target = random.nextDouble() * total;
			int selected = 0;
			for (int i = 0; i < distances.length; i++) {
				if (distances[i] > 0) {
					selected = i;
					target -= distances[i];
					if (target < 0) {
						break;
					}
				}
			}
			centers.add(samples.get(selected));
		}
		return centers;
	}

	private static int nearest(Lab sample, List<Lab> centers) {
		int nearest = 0;
		double distance = squaredDistance(sample, centers.getFirst());
		for (int i = 1; i < centers.size(); i++) {
			double candidate = squaredDistance(sample, centers.get(i));
			if (candidate < distance) {
				distance = candidate;
				nearest = i;
			}
		}
		return nearest;
	}

	private static double squaredDistance(Lab first, Lab second) {
		double l = first.l() - second.l();
		double a = first.a() - second.a();
		double b = first.b() - second.b();
		return l * l + a * a + b * b;
	}

}
