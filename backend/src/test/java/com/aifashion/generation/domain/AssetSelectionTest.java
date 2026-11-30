package com.aifashion.generation.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.aifashion.platform.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssetSelectionTest {

	private static final Instant NOW = Instant.parse("2026-11-05T10:00:00Z");
	private final UUID lookbook = UUID.randomUUID();
	private final UUID outfitA = UUID.randomUUID();
	private final UUID outfitB = UUID.randomUUID();

	private GeneratedAsset look(UUID outfit, int revision, AssetStatus status) {
		return new GeneratedAsset(UUID.randomUUID(), lookbook, null, AssetKind.OUTFIT, outfit, revision, null, 1, null,
				"k/" + UUID.randomUUID(), "a".repeat(64), 1024, 1536, new PromptSpec("outfit", 1, "p", List.of(), "m"), status,
				false, null, false, NOW, NOW);
	}

	@Test
	void choosingReleasesThePreviousChoiceOfTheSameLookOnly() {
		var oldChoice = look(outfitA, 1, AssetStatus.SELECTED);
		var otherLook = look(outfitB, 1, AssetStatus.SELECTED);
		var chosen = look(outfitA, 1, AssetStatus.CANDIDATE);
		var changed = AssetSelection.choose(chosen, List.of(oldChoice, otherLook, chosen), NOW);
		assertThat(changed).containsExactlyInAnyOrder(oldChoice, chosen);
		assertThat(oldChoice.status()).isEqualTo(AssetStatus.CANDIDATE);
		assertThat(otherLook.status()).isEqualTo(AssetStatus.SELECTED);
		assertThat(chosen.status()).isEqualTo(AssetStatus.SELECTED);
	}

	@Test
	void staleImagesAreReleasedAndCannotBeChosen() {
		var selected = look(outfitA, 1, AssetStatus.SELECTED);
		assertThat(selected.markStaleIfOlderThan(2, NOW)).isTrue();
		assertThat(selected.status()).isEqualTo(AssetStatus.CANDIDATE);
		assertThat(selected.markStaleIfOlderThan(2, NOW)).isFalse();
		assertThatThrownBy(() -> AssetSelection.choose(selected, List.of(selected), NOW)).isInstanceOf(DomainException.class);
		assertThat(look(outfitA, 2, AssetStatus.SELECTED).markStaleIfOlderThan(2, NOW)).isFalse();
	}

}
