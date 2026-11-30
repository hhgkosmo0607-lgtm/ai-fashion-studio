package com.aifashion.wardrobe.domain;

import java.time.Instant;
import java.util.UUID;

import com.aifashion.platform.DomainException;
import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.GarmentStatus;
import com.aifashion.wardrobe.api.OwnershipStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GarmentTest {

	private static final Instant NOW = Instant.parse("2026-11-04T10:00:00Z");
	private static final String SHA = "a".repeat(64);

	static GarmentImage.Stored stored(String key) {
		return new GarmentImage.Stored(UUID.randomUUID(), key, SHA, "image/png", 100, 150, 1000);
	}

	static Garment newGarment() {
		return Garment.upload(UUID.randomUUID(), " 스웨이드 코트 ", OwnershipStatus.WISHLIST, null, stored("o.jpg"),
				stored("n.png"), NOW);
	}

	@Test
	void uploadKeepsOriginalAndMakesNormalizedPrimary() {
		var g = newGarment();
		assertThat(g.status()).isEqualTo(GarmentStatus.DRAFT);
		assertThat(g.snapshot().displayName()).isEqualTo("스웨이드 코트");
		assertThat(g.primaryImage().kind()).isEqualTo(ImageKind.NORMALIZED);
		assertThat(g.original().version()).isEqualTo(1);
	}

	@Test
	void cropAddsNewVersionAndBecomesPrimary() {
		var g = newGarment();
		UUID normalized = g.primaryImage().id();
		var crop = g.crop(normalized, new CropBox(0.1, 0.1, 0.9, 0.8), stored("c.png"), NOW);
		assertThat(crop.version()).isEqualTo(3);
		assertThat(crop.parentId()).isEqualTo(normalized);
		assertThat(g.primaryImage()).isEqualTo(crop);
		assertThat(g.images()).hasSize(3).filteredOn(GarmentImage::primary).hasSize(1);
	}

	@Test
	void originalCannotBeCropped() {
		var g = newGarment();
		assertThatThrownBy(() -> g.crop(g.original().id(), new CropBox(0, 0, 1, 1), stored("c.png"), NOW))
			.isInstanceOf(DomainException.class)
			.hasMessageContaining("normalized");
	}

	@Test
	void archivedGarmentCannotBeActivatedOrCropped() {
		var g = newGarment();
		g.archive(NOW);
		assertThat(g.snapshot().archivedAt()).isEqualTo(NOW);
		assertThatThrownBy(() -> g.activate(GarmentCategory.OUTER, NOW)).isInstanceOf(DomainException.class);
	}

	@Test
	void activationSetsCategory() {
		var g = newGarment();
		g.activate(GarmentCategory.OUTER, NOW);
		assertThat(g.status()).isEqualTo(GarmentStatus.ACTIVE);
		assertThat(g.snapshot().category()).isEqualTo(GarmentCategory.OUTER);
	}

	@Test
	void nameIsRequired() {
		var g = newGarment();
		assertThatThrownBy(() -> g.rename("  ", NOW)).isInstanceOf(DomainException.class);
	}

	@Test
	void cropBoxMustBeInsideAndNotTiny() {
		assertThatIllegalArgumentException().isThrownBy(() -> new CropBox(0.5, 0.1, 0.4, 0.9));
		assertThatIllegalArgumentException().isThrownBy(() -> new CropBox(0, 0, 1.2, 1));
		assertThatIllegalArgumentException().isThrownBy(() -> new CropBox(0.1, 0.1, 0.12, 0.9));
	}

}
