package com.aifashion.generation.application;

import java.util.UUID;

import com.aifashion.generation.api.GenerationCommands;
import com.aifashion.generation.api.GenerationView;

import org.springframework.stereotype.Service;

/** Exposes the generation use cases to other modules through the module API. */
@Service
class GenerationCommandsFacade implements GenerationCommands {

	private final ModelSelection models;
	private final LookGeneration looks;
	private final AssetChoice choice;

	GenerationCommandsFacade(ModelSelection models, LookGeneration looks, AssetChoice choice) {
		this.models = models;
		this.looks = looks;
		this.choice = choice;
	}

	@Override
	public GenerationView startModel(UUID lookbookId) {
		return models.startModel(lookbookId);
	}

	@Override
	public GenerationView approveModel(UUID assetId) {
		return models.approveModel(assetId);
	}

	@Override
	public GenerationView generateLooks(UUID lookbookId) {
		return looks.generateLooks(lookbookId);
	}

	@Override
	public GenerationView regenerate(UUID lookbookId, UUID outfitId, String note) {
		return looks.regenerate(lookbookId, outfitId, note);
	}

	@Override
	public GenerationView select(UUID assetId) {
		return choice.select(assetId);
	}

}
