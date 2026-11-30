package com.aifashion.generation.api;

import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

/** What later steps (slides, export) need from generation. */
public interface Generation {

	GenerationView view(UUID lookbookId);

	/** Copies the image of a selected asset to a local file for rendering. */
	Optional<Path> imageFile(UUID assetId, Path targetDir);

}
