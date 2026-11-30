package com.aifashion.explainer.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.domain.ExplainerImage;

public interface ExplainerImageRepository {
	void insert(ExplainerImage image, UUID jobId);
	void update(ExplainerImage image);
	Optional<ExplainerImage> findById(UUID id);
	List<ExplainerImage> forExplainer(UUID explainerId);
	Optional<ExplainerImage> latestForSlide(UUID explainerId, String slideId);
}
