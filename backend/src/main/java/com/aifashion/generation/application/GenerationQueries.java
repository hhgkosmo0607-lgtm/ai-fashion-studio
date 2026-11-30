package com.aifashion.generation.application;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.aifashion.generation.api.AssetView;
import com.aifashion.generation.api.Generation;
import com.aifashion.generation.api.GenerationView;
import com.aifashion.generation.application.port.GenerationRepository;
import com.aifashion.generation.domain.AssetKind;
import com.aifashion.generation.domain.AssetStatus;
import com.aifashion.generation.domain.GeneratedAsset;
import com.aifashion.platform.storage.FileStorage;
import com.aifashion.platform.storage.StorageKey;
import com.aifashion.quality.api.Quality;
import com.aifashion.styling.api.Stylings;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read side: the generation screen (S6) and image files for later steps. */
@Service
public class GenerationQueries implements Generation {

	private final GenerationRepository repo;
	private final GenerationInputs inputs;
	private final Stylings stylings;
	private final Quality quality;
	private final FileStorage storage;

	GenerationQueries(GenerationRepository repo, GenerationInputs inputs, Stylings stylings, Quality quality,
			FileStorage storage) {
		this.repo = repo;
		this.inputs = inputs;
		this.stylings = stylings;
		this.quality = quality;
		this.storage = storage;
	}

	@Override
	@Transactional(readOnly = true)
	public GenerationView view(UUID lookbookId) {
		var lookbook = inputs.lookbook(lookbookId);
		List<GeneratedAsset> assets = repo.assets(lookbookId);
		List<GenerationView.Model> models = repo.profiles(lookbookId).stream()
			.map(p -> new GenerationView.Model(p.id(), p.slot().name(), p.status().name(), p.appearance().describe(),
					p.referenceAssetId(),
					assets.stream().filter(a -> p.id().equals(a.modelProfileId())).map(this::assetView).toList()))
			.toList();
		List<GenerationView.Look> looks = stylings.approvedOutfits(lookbookId).stream().map(o -> {
			List<GeneratedAsset> mine = assets.stream().filter(a -> o.id().equals(a.outfitId())).toList();
			// a stale image shows an earlier version of the outfit and never counts as the choice
			UUID selected = mine.stream().filter(a -> a.status() == AssetStatus.SELECTED && !a.stale())
				.map(GeneratedAsset::id).findFirst().orElse(null);
			return new GenerationView.Look(o.id(), o.position(), o.titleKo(), o.modelSlot(), selected,
					mine.stream().sorted(Comparator.comparing(GeneratedAsset::createdAt).reversed()).map(this::assetView).toList());
		}).toList();
		List<AssetView> cover = assets.stream().filter(a -> a.kind() == AssetKind.COVER).map(this::assetView).toList();
		return new GenerationView(lookbookId, lookbook.status().name(), models, looks, cover,
				(int) inputs.picturesOnTheWay(lookbookId, null, GenerationInputs.PICTURE_JOBS));
	}

	@Override
	public Optional<Path> imageFile(UUID assetId, Path targetDir) {
		return repo.asset(assetId).map(a -> inputs.work().fetch(a.storageKey(), targetDir.resolve(a.id() + ".png")));
	}

	public Optional<InputStream> imageContent(UUID assetId) {
		return repo.asset(assetId).flatMap(a -> storage.read(new StorageKey(a.storageKey())));
	}

	private AssetView assetView(GeneratedAsset a) {
		return new AssetView(a.id(), a.kind().name(), a.status().name(), a.autoVerdict() == null ? null : a.autoVerdict().name(),
				a.stale(), a.outfitId(), a.modelProfileId(), a.width(), a.height(), a.autoRegenerated(),
				quality.latest(a.id()).orElse(null), a.createdAt());
	}

}
