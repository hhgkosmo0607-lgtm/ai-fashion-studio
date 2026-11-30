package com.aifashion.export.application.port;

import java.util.List;

/** Encodes rendered pages into the files people download. */
public interface CarouselPackager {

	/** PNG screenshot → JPEG for Instagram (quality 0.92, sRGB). */
	byte[] jpeg(byte[] png);

	byte[] zip(List<Entry> entries);

	record Entry(String name, byte[] bytes) {
	}

}
