package com.aifashion.explainer.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.explainer.domain.Explainer;

/** Persists editorial revisions with optimistic locking. */
public interface ExplainerRepository {
	void insert(Explainer explainer);
	void update(Explainer explainer);
	Optional<Explainer> findById(UUID id);
	List<Explainer> recent(int limit);
}
