package com.aifashion.lookbook.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.lookbook.domain.Lookbook;

public interface LookbookRepository {

	void insert(Lookbook lookbook);

	void update(Lookbook lookbook);

	Optional<Lookbook> findById(UUID id);

	List<Lookbook> recent(int limit);

}
