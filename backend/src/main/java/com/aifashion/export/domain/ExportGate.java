package com.aifashion.export.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * G5 output gate (RENDERING-PIPELINE §6): the files must match the platform specs exactly before they count as ready.
 */
public final class ExportGate {

	public static final long MAX_JPEG_BYTES = 8L * 1024 * 1024;

	public List<String> checkSlideJpeg(String name, int width, int height, long bytes) {
		List<String> problems = new ArrayList<>();
		if (width != 1080 || height != 1350) {
			problems.add(name + ": " + width + "×" + height + " instead of 1080×1350");
		}
		if (bytes > MAX_JPEG_BYTES) {
			problems.add(name + ": larger than 8 MB");
		}
		return problems;
	}

	public List<String> checkReel(VideoProbe p, ReelTimeline timeline) {
		List<String> problems = new ArrayList<>();
		if (p.frames() != timeline.totalFrames()) {
			problems.add("frames " + p.frames() + " instead of " + timeline.totalFrames());
		}
		double seconds = timeline.seconds(timeline.totalFrames());
		if (Math.abs(p.durationSeconds() - seconds) > 1.0 / 30) {
			problems.add("duration " + p.durationSeconds() + "s instead of " + seconds + "s");
		}
		if (p.width() != timeline.width() || p.height() != timeline.height()) {
			problems.add("size " + p.width() + "×" + p.height());
		}
		if (!"h264".equals(p.codec()) || !"High".equals(p.profile()) || !"yuv420p".equals(p.pixelFormat())) {
			problems.add("codec " + p.codec() + "/" + p.profile() + "/" + p.pixelFormat());
		}
		if (!"30/1".equals(p.frameRate())) {
			problems.add("frame rate " + p.frameRate());
		}
		if (!p.faststart()) {
			problems.add("moov atom not at the start (no faststart)");
		}
		return problems;
	}

}
