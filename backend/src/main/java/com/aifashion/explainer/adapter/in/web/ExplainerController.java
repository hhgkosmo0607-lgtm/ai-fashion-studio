package com.aifashion.explainer.adapter.in.web;

import java.util.List;
import java.util.UUID;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;

import com.aifashion.explainer.api.ExplainerView;
import com.aifashion.explainer.api.ManuscriptView;
import com.aifashion.explainer.application.ExplainerService;
import com.aifashion.explainer.domain.Explainer;
import com.aifashion.platform.NotFoundException;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** F11 screen: create, write and check, edit, decide on flagged items, approve. */
@RestController
@RequestMapping("/api/v1/explainers")
class ExplainerController {

	private final ExplainerService explainers;

	ExplainerController(ExplainerService explainers) {
		this.explainers = explainers;
	}

	/** photos: 0..2 generated fabric photos; omitted means 2 (user decision 2026-11-11: diagram + photo) */
	record CreateRequest(String topic, UUID garmentId, boolean write, Integer photos) {
	}

	/** {@code write=true} starts writing right away (the usual case). */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ExplainerView create(@RequestBody CreateRequest request) {
		ExplainerView created = explainers.create(request.topic(), request.garmentId(),
				request.photos() == null ? Explainer.MAX_PHOTOS : request.photos());
		return request.write() ? explainers.requestWriting(created.id()) : created;
	}

	@GetMapping
	List<ExplainerView> recent(@RequestParam(defaultValue = "20") int limit) {
		return explainers.recent(limit);
	}

	@GetMapping("/{id}")
	ExplainerView find(@PathVariable UUID id) {
		return explainers.find(id).orElseThrow(() -> new NotFoundException("explainer", id));
	}

	@PostMapping("/{id}/write")
	ExplainerView write(@PathVariable UUID id) {
		return explainers.requestWriting(id);
	}

	@PostMapping("/{id}/verify")
	ExplainerView verify(@PathVariable UUID id) {
		return explainers.requestVerification(id);
	}

	@PutMapping("/{id}/manuscript")
	ExplainerView edit(@PathVariable UUID id, @RequestBody ManuscriptView manuscript) {
		return explainers.edit(id, manuscript);
	}

	record DecisionRequest(String itemId, String choice) {
	}

	@PostMapping("/{id}/decisions")
	ExplainerView decide(@PathVariable UUID id, @RequestBody DecisionRequest request) {
		return explainers.decide(id, request.itemId(), request.choice());
	}

	record ApproveRequest(boolean confirmWrong) {
	}

	@PostMapping("/{id}/approve")
	ExplainerView approve(@PathVariable UUID id, @RequestBody(required = false) ApproveRequest request) {
		return explainers.approve(id, request != null && request.confirmWrong());
	}

	/** The Chinese (Xiaohongshu) edition: its status and, when ready, the translated manuscript. */
	@GetMapping("/{id}/translation")
	com.aifashion.explainer.api.TranslationView translation(@PathVariable UUID id) {
		return explainers.translation(id);
	}

	@PostMapping("/{id}/translation")
	com.aifashion.explainer.api.TranslationView translate(@PathVariable UUID id) {
		return explainers.requestTranslation(id);
	}

	@GetMapping("/{id}/images/{imageId}")
	ResponseEntity<byte[]> image(@PathVariable UUID id, @PathVariable UUID imageId) throws IOException {
		if (explainers.find(id).isEmpty() || !explainers.ownsImage(id, imageId)) {
			throw new NotFoundException("explainer image", imageId);
		}
		try (var input = explainers.imageContent(imageId).orElseThrow(() -> new NotFoundException("explainer image", imageId))) {
			return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(input.readAllBytes());
		}
	}

	@PostMapping("/{id}/images/{imageId}/accept")
	ExplainerView acceptImage(@PathVariable UUID id, @PathVariable UUID imageId) {
		return explainers.acceptImage(id, imageId);
	}

	@PostMapping("/{id}/slides/{slideId}/photo")
	ExplainerView regenerateImage(@PathVariable UUID id, @PathVariable String slideId) {
		return explainers.regenerateImage(id, slideId);
	}

	@DeleteMapping("/{id}/slides/{slideId}")
	ExplainerView removePhotoSlide(@PathVariable UUID id, @PathVariable String slideId) {
		return explainers.removePhotoSlide(id, slideId);
	}

}
