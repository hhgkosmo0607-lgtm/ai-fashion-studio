package com.aifashion.analysis.adapter.in.web;

import java.util.UUID;

import com.aifashion.analysis.api.AnalysisView;
import com.aifashion.analysis.api.GarmentAttributes;
import com.aifashion.analysis.application.AnalysisService;
import com.aifashion.platform.NotFoundException;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class AnalysisController {

	private final AnalysisService analysis;

	AnalysisController(AnalysisService analysis) {
		this.analysis = analysis;
	}

	@GetMapping("/garments/{garmentId}/analysis")
	AnalysisView latest(@PathVariable UUID garmentId) {
		return analysis.latest(garmentId).orElseThrow(() -> new NotFoundException("analysis of garment", garmentId));
	}

	record ReanalyzeRequest(UUID imageId) {
	}

	@PostMapping("/garments/{garmentId}/analysis")
	AnalysisView reanalyze(@PathVariable UUID garmentId, @RequestBody ReanalyzeRequest request) {
		return analysis.requestAnalysis(garmentId, request.imageId());
	}

	record ConfirmRequest(GarmentAttributes attributes) {
	}

	@PostMapping("/analyses/{id}/confirm")
	AnalysisView confirm(@PathVariable UUID id, @RequestBody ConfirmRequest request) {
		return analysis.confirm(id, request.attributes());
	}

}
