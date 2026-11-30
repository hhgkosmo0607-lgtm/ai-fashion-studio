package com.aifashion.analysis.application.port;

import java.util.Optional;
import java.util.UUID;

import com.aifashion.analysis.domain.GarmentAnalysis;

public interface AnalysisRepository {

	void insert(GarmentAnalysis analysis);

	void update(GarmentAnalysis analysis);

	Optional<GarmentAnalysis> findById(UUID id);

	/** The newest analysis of a garment, whatever its status. */
	Optional<GarmentAnalysis> latest(UUID garmentId);

	Optional<GarmentAnalysis> confirmed(UUID garmentId);

	int nextVersion(UUID garmentId);

}
