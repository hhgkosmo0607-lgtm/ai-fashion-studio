package com.aifashion.generation.application;

import java.time.Clock;

import com.aifashion.generation.application.port.GenerationRepository;
import com.aifashion.styling.api.OutfitRevised;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

/** O2: when an outfit changes, images of its earlier versions are marked stale and released. */
@Service
class StaleAssets {

	private final GenerationRepository repo;
	private final Clock clock;

	StaleAssets(GenerationRepository repo, Clock clock) {
		this.repo = repo;
		this.clock = clock;
	}

	@ApplicationModuleListener
	void on(OutfitRevised event) {
		repo.assets(event.lookbookId()).stream()
			.filter(a -> event.outfitId().equals(a.outfitId()))
			.filter(a -> a.markStaleIfOlderThan(event.revision(), clock.instant()))
			.forEach(repo::update);
	}

}
