package com.aifashion.wardrobe.adapter.in.web;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import com.aifashion.platform.NotFoundException;
import com.aifashion.wardrobe.api.GarmentCategory;
import com.aifashion.wardrobe.api.GarmentStatus;
import com.aifashion.wardrobe.api.GarmentView;
import com.aifashion.wardrobe.api.OwnershipStatus;
import com.aifashion.wardrobe.application.WardrobeService;
import com.aifashion.wardrobe.domain.CropBox;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
class GarmentController {

	private final WardrobeService wardrobe;

	GarmentController(WardrobeService wardrobe) {
		this.wardrobe = wardrobe;
	}

	record UploadResponse(GarmentView garment, boolean duplicate) {
	}

	@PostMapping(path = "/garments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ResponseEntity<UploadResponse> upload(@RequestPart("file") MultipartFile file,
			@RequestParam(required = false) String displayName,
			@RequestParam(defaultValue = "WISHLIST") OwnershipStatus ownership,
			@RequestParam(required = false) String sourceNote) throws IOException {
		var result = wardrobe.upload(file.getBytes(), displayName, ownership, sourceNote);
		return switch (result) {
			case WardrobeService.UploadResult.Created c ->
				ResponseEntity.status(HttpStatus.CREATED).body(new UploadResponse(c.garment(), false));
			case WardrobeService.UploadResult.Duplicate d -> ResponseEntity.ok(new UploadResponse(d.garment(), true));
		};
	}

	@GetMapping("/garments")
	List<GarmentView> list(@RequestParam(required = false) GarmentStatus status,
			@RequestParam(required = false) OwnershipStatus ownership,
			@RequestParam(required = false) GarmentCategory category,
			@RequestParam(defaultValue = "false") boolean includeArchived) {
		return wardrobe.list(status, ownership, category, includeArchived);
	}

	@GetMapping("/garments/{id}")
	GarmentView get(@PathVariable UUID id) {
		return wardrobe.find(id).orElseThrow(() -> new NotFoundException("garment", id));
	}

	record GarmentPatch(String displayName, OwnershipStatus ownership, String sourceNote) {
	}

	@PatchMapping("/garments/{id}")
	GarmentView update(@PathVariable UUID id, @RequestBody GarmentPatch patch) {
		return wardrobe.update(id, patch.displayName(), patch.ownership(), patch.sourceNote());
	}

	@PostMapping("/garments/{id}/archive")
	GarmentView archive(@PathVariable UUID id) {
		return wardrobe.archive(id);
	}

	record CropRequest(UUID parentImageId, double x0, double y0, double x1, double y1) {
	}

	@PostMapping("/garments/{id}/crop")
	GarmentView crop(@PathVariable UUID id, @RequestBody CropRequest request) {
		return wardrobe.crop(id, request.parentImageId(),
				new CropBox(request.x0(), request.y0(), request.x1(), request.y1()));
	}

	/** Images never change once stored, so the phone may cache them for good. */
	@GetMapping("/images/{imageId}")
	ResponseEntity<InputStreamResource> image(@PathVariable UUID imageId) {
		var ref = wardrobe.image(imageId).orElseThrow(() -> new NotFoundException("image", imageId));
		var content = wardrobe.imageContent(imageId).orElseThrow(() -> new NotFoundException("image file", imageId));
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(ref.mime()))
			.cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePrivate().immutable())
			.body(new InputStreamResource(content));
	}

}
