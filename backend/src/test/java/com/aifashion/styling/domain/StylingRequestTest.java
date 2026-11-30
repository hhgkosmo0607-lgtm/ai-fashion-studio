package com.aifashion.styling.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.aifashion.platform.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StylingRequestTest {

	private static final Instant NOW = Instant.parse("2026-11-04T10:00:00Z");
	private final UUID coat = UUID.randomUUID();

	private OutfitDraft draft(int position, String top) {
		return new OutfitDraft(position, "룩", "Look", "", ModelSlot.PRIMARY,
				List.of(OutfitItem.wardrobe(Slot.OUTER, coat, true),
						OutfitItem.suggested(Slot.TOP, new SuggestedItem(top, top, "", null, "")),
						OutfitItem.suggested(Slot.BOTTOM, new SuggestedItem("바지", "trousers", "", null, ""))),
				List.of(), "");
	}

	private StylingRequest proposed() {
		var r = StylingRequest.open(UUID.randomUUID(), UUID.randomUUID(), 1, StylingMode.AI_FREE, coat, UUID.randomUUID(),
				false, null, NOW);
		r.accept(List.of(draft(1, "니트"), draft(2, "셔츠")), null, UUID::randomUUID, NOW);
		return r;
	}

	@Test
	void acceptStoresOutfitsInPositionOrder() {
		var r = proposed();
		assertThat(r.status()).isEqualTo(StylingRequest.Status.PROPOSED);
		assertThat(r.outfits()).extracting(Outfit::position).containsExactly(1, 2);
	}

	@Test
	void o1TwoOutfitsCannotShareAPosition() {
		var r = StylingRequest.open(UUID.randomUUID(), UUID.randomUUID(), 1, StylingMode.AI_FREE, coat, UUID.randomUUID(),
				false, null, NOW);
		assertThatThrownBy(() -> r.accept(List.of(draft(1, "a"), draft(1, "b")), null, UUID::randomUUID, NOW))
			.isInstanceOf(DomainException.class);
	}

	@Test
	void o2RevisingAnApprovedOutfitMarksImagesStaleAndKeepsTheId() {
		var r = proposed();
		r.approve(1, NOW);
		UUID id = r.outfits().getFirst().id();
		var outfit = r.revise(1, draft(1, "터틀넥"), NOW);
		assertThat(outfit.id()).isEqualTo(id);
		assertThat(outfit.status()).isEqualTo(OutfitStatus.PROPOSED);
		assertThat(outfit.assetsStale()).isTrue();
		assertThat(outfit.revision()).isEqualTo(2);
	}

	@Test
	void allApprovedOnlyWhenEveryOutfitIs() {
		var r = proposed();
		r.approve(1, NOW);
		assertThat(r.allApproved()).isFalse();
		r.approve(2, NOW);
		assertThat(r.allApproved()).isTrue();
	}

	@Test
	void retiredRequestIsReadOnly() {
		var r = proposed();
		r.retire(NOW);
		assertThatThrownBy(() -> r.approve(1, NOW)).isInstanceOf(DomainException.class);
	}

}
