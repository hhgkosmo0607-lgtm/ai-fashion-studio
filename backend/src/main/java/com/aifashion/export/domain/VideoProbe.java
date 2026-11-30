package com.aifashion.export.domain;

/** ffprobe facts about a rendered reel. */
public record VideoProbe(int width, int height, String codec, String profile, String pixelFormat, String frameRate,
		int frames, double durationSeconds, boolean faststart) {
}
