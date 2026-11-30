package com.aifashion.lookbook.adapter.in.web;

import java.util.List;
import java.util.UUID;

import com.aifashion.lookbook.api.GenderMode;
import com.aifashion.lookbook.api.LookbookView;
import com.aifashion.lookbook.api.StylePreset;
import com.aifashion.lookbook.application.LookbookService;
import com.aifashion.platform.NotFoundException;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class LookbookController {

	private final LookbookService lookbooks;

	LookbookController(LookbookService lookbooks) {
		this.lookbooks = lookbooks;
	}

	record CreateRequest(String title, UUID anchorGarmentId, StylePreset stylePreset, GenderMode genderMode) {
	}

	@PostMapping("/lookbooks")
	@ResponseStatus(HttpStatus.CREATED)
	LookbookView create(@RequestBody CreateRequest request) {
		return lookbooks.create(request.title(), request.anchorGarmentId(), request.stylePreset(), request.genderMode());
	}

	@GetMapping("/lookbooks")
	List<LookbookView> recent() {
		return lookbooks.recent();
	}

	@GetMapping("/lookbooks/{id}")
	LookbookView get(@PathVariable UUID id) {
		return lookbooks.find(id).orElseThrow(() -> new NotFoundException("lookbook", id));
	}

	record RenameRequest(String title) {
	}

	@PatchMapping("/lookbooks/{id}")
	LookbookView rename(@PathVariable UUID id, @RequestBody RenameRequest request) {
		return lookbooks.rename(id, request.title());
	}

	record PresetView(String key, String labelKo) {
	}

	@GetMapping("/style-presets")
	List<PresetView> presets() {
		return java.util.Arrays.stream(StylePreset.values()).map(p -> new PresetView(p.name(), p.labelKo())).toList();
	}

}
