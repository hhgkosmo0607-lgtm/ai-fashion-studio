package com.aifashion.explainer.application.port;

import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.domain.Translation;

/** One Chinese edition per piece; saving replaces the previous one. */
public interface TranslationRepository {

	void save(Translation translation);

	Optional<Translation> find(UUID explainerId);
}
