package com.aifashion.generation.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.aifashion.platform.DomainException;

/**
 * GA1: for each look (or the cover, or a model) at most one image is selected. Choosing one releases the previous
 * choice. Domain service because the rule spans several assets.
 */
public final class AssetSelection {

	private AssetSelection() {
	}

	/** @return every asset whose state changed (the chosen one and any released one) */
	public static List<GeneratedAsset> choose(GeneratedAsset chosen, List<GeneratedAsset> lookbookAssets, Instant now) {
		if (chosen.stale()) {
			throw new DomainException("ASSET_STALE", "this image shows an earlier version of the outfit");
		}
		List<GeneratedAsset> changed = new ArrayList<>();
		for (GeneratedAsset other : lookbookAssets) {
			if (!other.id().equals(chosen.id()) && other.status() == AssetStatus.SELECTED && sameSlot(chosen, other)) {
				other.deselect(now);
				changed.add(other);
			}
		}
		chosen.select(now);
		changed.add(chosen);
		return changed;
	}

	/** Two images compete for the same place in the lookbook. */
	public static boolean sameSlot(GeneratedAsset a, GeneratedAsset b) {
		return a.kind() == b.kind() && a.lookbookId().equals(b.lookbookId()) && Objects.equals(a.outfitId(), b.outfitId())
				&& Objects.equals(a.modelProfileId(), b.modelProfileId());
	}

	public static boolean nothingSelectedFor(GeneratedAsset asset, List<GeneratedAsset> lookbookAssets) {
		return lookbookAssets.stream()
			.noneMatch(a -> a.status() == AssetStatus.SELECTED && !a.stale() && sameSlot(a, asset));
	}

}
