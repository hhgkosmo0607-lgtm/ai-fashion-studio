package com.aifashion.generation.application;

import java.time.Clock;
import java.util.UUID;

import com.aifashion.generation.api.GenerationView;
import com.aifashion.generation.application.port.GenerationRepository;
import com.aifashion.generation.domain.AssetSelection;
import com.aifashion.generation.domain.GeneratedAsset;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use case: the user picks an image for a look or the cover (GA1, GA3: a FAIL may be picked by hand). */
@Service
public class AssetChoice {

	private final GenerationRepository repo;
	private final GenerationInputs inputs;
	private final GenerationQueries queries;
	private final Clock clock;

	AssetChoice(GenerationRepository repo, GenerationInputs inputs, GenerationQueries queries, Clock clock) {
		this.repo = repo;
		this.inputs = inputs;
		this.queries = queries;
		this.clock = clock;
	}

	@Transactional
	public GenerationView select(UUID assetId) {
		GeneratedAsset asset = inputs.asset(assetId);
		AssetSelection.choose(asset, repo.assets(asset.lookbookId()), clock.instant()).forEach(repo::update);
		return queries.view(asset.lookbookId());
	}

}
