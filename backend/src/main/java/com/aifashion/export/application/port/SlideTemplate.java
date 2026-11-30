package com.aifashion.export.application.port;

import com.aifashion.export.domain.Slide;

/** Turns a slide into the HTML page Chromium renders and the phone previews. */
public interface SlideTemplate {

	enum Layer {

		/** the finished slide: carousel and preview */
		FULL,
		/** only the photo: the reel's moving layer */
		PHOTO,
		/** everything but the photo on a transparent page: the reel's still layer */
		OVERLAY

	}

	/**
	 * @param base where fonts/ and slide.css are served from
	 * @param photoUrl the slide's image, or null
	 */
	String render(Slide slide, Layer layer, String base, String photoUrl);

}
