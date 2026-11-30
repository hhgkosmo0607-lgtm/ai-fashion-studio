package com.aifashion.generation.api;

import java.util.UUID;

/** What other modules (the messenger bot) may ask generation to do. */
public interface GenerationCommands {

	GenerationView startModel(UUID lookbookId);

	GenerationView approveModel(UUID assetId);

	GenerationView generateLooks(UUID lookbookId);

	GenerationView regenerate(UUID lookbookId, UUID outfitId, String note);

	GenerationView select(UUID assetId);

}
