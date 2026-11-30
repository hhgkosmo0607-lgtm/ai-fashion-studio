package com.aifashion.export.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Scene lengths of the reel. Since 2026-11-20 the reel is the carousel itself played as a video (user: "인스타 게시글
 * 뽑은 걸로 붙여서 영상으로"): one scene per carousel page, in the page's own 4:5 size, with short crossfades.
 * Crossfades overlap neighbouring scenes, so the video is the sum of the scenes minus the overlaps.
 */
public record ReelTimeline(List<Integer> sceneFrames, int crossfadeFrames, int fps, int width, int height) {

	private static final int COVER_FRAMES = 84;

	private static final int PAGE_FRAMES = 66;

	public ReelTimeline {
		sceneFrames = List.copyOf(sceneFrames);
		if (sceneFrames.size() < 2) {
			throw new IllegalArgumentException("a reel needs at least 2 scenes, got " + sceneFrames.size());
		}
		if (sceneFrames.stream().anyMatch(f -> f <= crossfadeFrames * 2)) {
			throw new IllegalArgumentException("every scene must be longer than two crossfades");
		}
	}

	/** The cover stays 2.8 s, every other page 2.2 s, with 0.3 s crossfades, at 30 fps and 1080×1350. */
	public static ReelTimeline of(int pages) {
		List<Integer> frames = new ArrayList<>();
		for (int i = 0; i < pages; i++) {
			frames.add(i == 0 ? COVER_FRAMES : PAGE_FRAMES);
		}
		return new ReelTimeline(frames, 9, 30, 1080, 1350);
	}

	public int totalFrames() {
		return sceneFrames.stream().mapToInt(Integer::intValue).sum() - (sceneFrames.size() - 1) * crossfadeFrames;
	}

	/** Frame where scene {@code index} (0-based) starts fading in, i.e. the xfade offset before it. */
	public int fadeOffsetFrames(int index) {
		int offset = 0;
		for (int i = 0; i < index; i++) {
			offset += sceneFrames.get(i) - crossfadeFrames;
		}
		return offset;
	}

	public double seconds(int frames) {
		return (double) frames / fps;
	}
}
