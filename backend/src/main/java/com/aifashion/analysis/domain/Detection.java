package com.aifashion.analysis.domain;

import java.util.List;

import com.aifashion.platform.image.NormalizedBox;

/**
 * Where things are in the source image.
 *
 * @param measuredHex dominant color measured from the pixels, or null
 */
public record Detection(NormalizedBox garmentBox, List<NormalizedBox> faceBoxes, String visibleText, double confidence,
		String measuredHex) {

	public Detection {
		faceBoxes = faceBoxes == null ? List.of() : List.copyOf(faceBoxes);
	}

	public Detection withMeasuredHex(String hex) {
		return new Detection(garmentBox, faceBoxes, visibleText, confidence, hex);
	}

}
