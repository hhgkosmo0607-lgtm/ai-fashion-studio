package com.aifashion.export.application.port;

import java.nio.file.Path;
import java.util.List;

import com.aifashion.export.domain.ReelTimeline;
import com.aifashion.export.domain.VideoProbe;

public interface VideoEncoder {

	/**
	 * @param scenes per scene: photo layer (2× size), overlay layer (transparent text), zoom in or out or still
	 */
	void encode(List<Scene> scenes, ReelTimeline timeline, Path output);

	/** ffprobe facts used by the export gate (RENDERING-PIPELINE §6). */
	VideoProbe probe(Path video);

	enum Motion {

		ZOOM_IN, ZOOM_OUT, STILL

	}

	record Scene(Path photo, Path overlay, Motion motion, double zoom) {
	}


}
