package com.aifashion.styling.application.port;

import java.util.Optional;
import java.util.UUID;

import com.aifashion.styling.domain.StylingRequest;

public interface StylingRepository {

	void insert(StylingRequest request);

	/** Saves the request and its outfits (outfit rows are updated in place, never re-created). */
	void update(StylingRequest request);

	Optional<StylingRequest> findById(UUID id);

	Optional<StylingRequest> active(UUID lookbookId);

	int nextRevision(UUID lookbookId);

}
