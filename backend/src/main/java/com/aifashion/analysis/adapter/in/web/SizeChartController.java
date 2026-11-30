package com.aifashion.analysis.adapter.in.web;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import com.aifashion.analysis.api.SizeChartView;
import com.aifashion.analysis.application.SizeChartService;
import com.aifashion.platform.NotFoundException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** F3.4 screens: upload a size chart, pick the bought size, fix and confirm the table. */
@RestController
@RequestMapping("/api/v1")
class SizeChartController {

	private final SizeChartService sizeCharts;

	SizeChartController(SizeChartService sizeCharts) {
		this.sizeCharts = sizeCharts;
	}

	@GetMapping("/garments/{garmentId}/size-chart")
	SizeChartView latest(@PathVariable UUID garmentId) {
		return sizeCharts.latest(garmentId).orElseThrow(() -> new NotFoundException("size chart of garment", garmentId));
	}

	@PostMapping(path = "/garments/{garmentId}/size-chart", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.ACCEPTED)
	SizeChartView read(@PathVariable UUID garmentId, @RequestPart("file") MultipartFile file,
			@RequestPart(name = "ownedSize", required = false) String ownedSize) throws IOException {
		return sizeCharts.read(garmentId, file.getBytes(), ownedSize);
	}

	record ChooseSizeRequest(String label) {
	}

	@PostMapping("/size-charts/{id}/size")
	SizeChartView chooseSize(@PathVariable UUID id, @RequestBody ChooseSizeRequest request) {
		return sizeCharts.chooseSize(id, request.label());
	}

	record ConfirmRequest(List<SizeChartView.MeasuredSize> rows, String ownedSize) {
	}

	@PostMapping("/size-charts/{id}/confirm")
	SizeChartView confirm(@PathVariable UUID id, @RequestBody ConfirmRequest request) {
		return sizeCharts.confirm(id, request.rows(), request.ownedSize());
	}

}
