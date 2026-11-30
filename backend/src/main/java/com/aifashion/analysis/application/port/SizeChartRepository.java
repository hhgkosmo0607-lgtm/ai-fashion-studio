package com.aifashion.analysis.application.port;

import java.util.Optional;
import java.util.UUID;

import com.aifashion.analysis.domain.SizeChart;

/** Stores size chart readings. */
public interface SizeChartRepository {

	void insert(SizeChart chart);

	void update(SizeChart chart);

	Optional<SizeChart> findById(UUID id);

	/** The newest reading of a garment, whatever its status. */
	Optional<SizeChart> latest(UUID garmentId);

	Optional<SizeChart> confirmed(UUID garmentId);

}
