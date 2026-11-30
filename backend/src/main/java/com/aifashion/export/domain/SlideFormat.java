package com.aifashion.export.domain;

/**
 * The page size. Only 4:5 is left: since 2026-11-20 the reel is the carousel pages played as a video, so no 9:16
 * pages are composed (V25 removed the old ones). The column and the name stay because the page hash includes them.
 */
public enum SlideFormat {

	CAROUSEL_4x5(1080, 1350);

	private final int width;
	private final int height;

	SlideFormat(int width, int height) {
		this.width = width;
		this.height = height;
	}

	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	public String cssName() {
		return "f45";
	}

}
