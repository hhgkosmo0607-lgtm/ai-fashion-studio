package com.aifashion.styling.adapter.in.web;

import java.util.List;
import java.util.UUID;

import com.aifashion.platform.NotFoundException;
import com.aifashion.styling.api.StylingView;
import com.aifashion.styling.application.StylingService;
import com.aifashion.styling.domain.OutfitItem;
import com.aifashion.styling.domain.Slot;
import com.aifashion.styling.domain.StylingMode;
import com.aifashion.styling.domain.SuggestedItem;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/lookbooks/{lookbookId}")
class StylingController {

	private final StylingService styling;

	StylingController(StylingService styling) {
		this.styling = styling;
	}

	record StartRequest(StylingMode mode, boolean includeWishlist, String userNotes) {
	}

	@PostMapping("/styling")
	StylingView start(@PathVariable UUID lookbookId, @RequestBody StartRequest request) {
		return styling.start(lookbookId, request.mode() == null ? StylingMode.AI_FREE : request.mode(),
				request.includeWishlist(), request.userNotes());
	}

	@GetMapping("/styling")
	StylingView current(@PathVariable UUID lookbookId) {
		return styling.current(lookbookId).orElseThrow(() -> new NotFoundException("styling of lookbook", lookbookId));
	}

	/** Either garmentId (wardrobe) or descriptionKo (a described suggestion). */
	record ItemInput(Slot slot, UUID garmentId, boolean anchor, String descriptionKo, String descriptionEn,
			String colorNameKo, String hex, String material) {

		OutfitItem toItem() {
			return garmentId != null ? OutfitItem.wardrobe(slot, garmentId, anchor)
					: OutfitItem.suggested(slot, new SuggestedItem(descriptionKo, descriptionEn, colorNameKo, hex, material));
		}

	}

	@PutMapping("/outfits/{position}")
	StylingView revise(@PathVariable UUID lookbookId, @PathVariable int position, @RequestBody List<ItemInput> items) {
		return styling.revise(lookbookId, position, items.stream().map(ItemInput::toItem).toList());
	}

	record ApproveRequest(List<Integer> positions) {
	}

	@PostMapping("/outfits/approve")
	StylingView approve(@PathVariable UUID lookbookId, @RequestBody ApproveRequest request) {
		return styling.approve(lookbookId, request.positions());
	}

}
