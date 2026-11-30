package com.aifashion.generation.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.generation.domain.GeneratedAsset;
import com.aifashion.generation.domain.ModelProfile;

public interface GenerationRepository {

	void insert(ModelProfile profile);

	void update(ModelProfile profile);

	Optional<ModelProfile> profile(UUID id);

	List<ModelProfile> profiles(UUID lookbookId);

	void insert(GeneratedAsset asset);

	void update(GeneratedAsset asset);

	Optional<GeneratedAsset> asset(UUID id);

	List<GeneratedAsset> assets(UUID lookbookId);

}
