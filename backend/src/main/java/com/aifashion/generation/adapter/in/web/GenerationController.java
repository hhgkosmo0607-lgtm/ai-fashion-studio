package com.aifashion.generation.adapter.in.web;

import java.util.UUID;

import com.aifashion.generation.api.GenerationView;
import com.aifashion.generation.application.AssetChoice;
import com.aifashion.generation.application.GenerationQueries;
import com.aifashion.generation.application.LookGeneration;
import com.aifashion.generation.application.ModelSelection;
import com.aifashion.platform.NotFoundException;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class GenerationController {

	private final ModelSelection models;
	private final LookGeneration looks;
	private final AssetChoice choice;
	private final GenerationQueries queries;

	GenerationController(ModelSelection models, LookGeneration looks, AssetChoice choice, GenerationQueries queries) {
		this.models = models;
		this.looks = looks;
		this.choice = choice;
		this.queries = queries;
	}

	@GetMapping("/lookbooks/{id}/generation")
	GenerationView view(@PathVariable UUID id) {
		return queries.view(id);
	}

	@PostMapping("/lookbooks/{id}/model")
	GenerationView startModel(@PathVariable UUID id) {
		return models.startModel(id);
	}

	@PostMapping("/assets/{assetId}/approve-model")
	GenerationView approveModel(@PathVariable UUID assetId) {
		return models.approveModel(assetId);
	}

	@PostMapping("/lookbooks/{id}/looks")
	GenerationView generateLooks(@PathVariable UUID id) {
		return looks.generateLooks(id);
	}

	record RegenerateRequest(String note) {
	}

	@PostMapping("/lookbooks/{id}/outfits/{outfitId}/regenerate")
	GenerationView regenerate(@PathVariable UUID id, @PathVariable UUID outfitId, @RequestBody RegenerateRequest request) {
		return looks.regenerate(id, outfitId, request.note());
	}

	@PostMapping("/assets/{assetId}/select")
	GenerationView select(@PathVariable UUID assetId) {
		return choice.select(assetId);
	}

	@GetMapping("/assets/{assetId}/image")
	ResponseEntity<InputStreamResource> image(@PathVariable UUID assetId) {
		var content = queries.imageContent(assetId).orElseThrow(() -> new NotFoundException("image", assetId));
		return ResponseEntity.ok()
			.contentType(MediaType.IMAGE_PNG)
			.cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePrivate().immutable())
			.body(new InputStreamResource(content));
	}

}
