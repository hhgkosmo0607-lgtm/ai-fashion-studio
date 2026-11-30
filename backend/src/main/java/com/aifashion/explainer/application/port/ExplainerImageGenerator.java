package com.aifashion.explainer.application.port;

import com.aifashion.explainer.domain.PhotoSpec;
import com.aifashion.jobs.api.AttemptRecord;

public interface ExplainerImageGenerator {
	Result generate(PhotoSpec photo, String imageId);
	record Result(byte[] png, int width, int height, AttemptRecord attempt) { }
}
