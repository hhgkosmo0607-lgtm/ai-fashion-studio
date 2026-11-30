package com.aifashion.wardrobe.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.GarmentStatus;
import com.aifashion.wardrobe.api.OwnershipStatus;
import com.aifashion.wardrobe.domain.Garment;

public interface GarmentRepository {

	void insert(Garment garment);

	/** Optimistic; also inserts images added since the garment was loaded (images are never changed in place). */
	void update(Garment garment);

	Optional<Garment> findById(UUID id);

	Optional<Garment> findByImageId(UUID imageId);

	/** G3: an earlier upload with byte-identical original. */
	Optional<UUID> findGarmentIdByOriginalSha256(String sha256);

	List<Garment> list(Filter filter);

	record Filter(GarmentStatus status, OwnershipStatus ownership, GarmentCategory category, boolean includeArchived) {

		public static Filter active() {
			return new Filter(GarmentStatus.ACTIVE, null, null, false);
		}

	}

}
