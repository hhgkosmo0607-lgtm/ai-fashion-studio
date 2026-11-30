package com.aifashion.export.adapter.in.web;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.aifashion.export.api.ExportView;
import com.aifashion.export.api.SlideView;
import com.aifashion.export.application.MediaExports;
import com.aifashion.export.application.SlideComposition;
import com.aifashion.export.domain.MediaExport;
import com.aifashion.platform.NotFoundException;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class ExportController {

	private final SlideComposition slides;
	private final MediaExports exports;
	private final com.aifashion.export.application.ExplainerSlideComposition explainers;

	ExportController(SlideComposition slides, MediaExports exports,
			com.aifashion.export.application.ExplainerSlideComposition explainers) {
		this.slides = slides;
		this.exports = exports;
		this.explainers = explainers;
	}

	@PostMapping("/lookbooks/{id}/slides")
	List<SlideView> compose(@PathVariable UUID id) {
		return slides.compose(id);
	}

	@GetMapping("/lookbooks/{id}/slides")
	List<SlideView> slides(@PathVariable UUID id) {
		return slides.slides(id);
	}

	@PostMapping("/explainers/{id}/slides")
	List<SlideView> composeExplainer(@PathVariable UUID id) { return explainers.compose(id); }

	@GetMapping("/explainers/{id}/slides")
	List<SlideView> explainerSlides(@PathVariable UUID id) { return explainers.slides(id); }

	record SlideEdit(Map<String, String> text, Double cropX, Double cropY) {
	}

	@PatchMapping("/slides/{slideId}")
	SlideView edit(@PathVariable UUID slideId, @RequestBody SlideEdit edit) {
		return slides.edit(slideId, edit.text(), edit.cropX(), edit.cropY());
	}

	/** The real slide HTML, shown in an iframe so the preview is exactly what gets rendered. */
	@GetMapping(path = "/slides/{slideId}/preview.html", produces = MediaType.TEXT_HTML_VALUE)
	String preview(@PathVariable UUID slideId) {
		return slides.previewHtml(slideId);
	}

	/** Fonts and CSS for previews (the renderer serves the same files to Chromium). */
	@GetMapping("/render/**")
	ResponseEntity<byte[]> renderResource(HttpServletRequest request) throws IOException {
		String path = request.getRequestURI().substring(request.getRequestURI().indexOf("/render/") + "/render/".length());
		if (path.contains("..") || !(path.endsWith(".css") || path.endsWith(".woff2"))) {
			throw new NotFoundException("render resource", path);
		}
		var resource = new ClassPathResource("render/" + path);
		if (!resource.exists()) {
			throw new NotFoundException("render resource", path);
		}
		return ResponseEntity.ok()
			.contentType(path.endsWith(".css") ? MediaType.valueOf("text/css") : MediaType.valueOf("font/woff2"))
			.cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(30)))
			.body(resource.getContentAsByteArray());
	}

	record ExportRequest(MediaExport.Kind kind) {
	}

	@PostMapping("/lookbooks/{id}/exports")
	ExportView export(@PathVariable UUID id, @RequestBody ExportRequest request) {
		return exports.requestExport(id, request.kind());
	}

	@GetMapping("/lookbooks/{id}/exports")
	List<ExportView> list(@PathVariable UUID id) {
		return exports.exports(id);
	}

	@PostMapping("/explainers/{id}/exports")
	ExportView explainerExport(@PathVariable UUID id, @RequestBody ExportRequest request) {
		return exports.requestExplainerExport(id, request.kind());
	}

	@GetMapping("/explainers/{id}/exports")
	List<ExportView> explainerExports(@PathVariable UUID id) { return exports.explainerExports(id); }

	@GetMapping("/exports/{exportId}/files/{name}")
	ResponseEntity<InputStreamResource> file(@PathVariable UUID exportId, @PathVariable String name) {
		var in = exports.file(exportId, name).orElseThrow(() -> new NotFoundException("file", name));
		MediaType type = name.endsWith(".jpg") ? MediaType.IMAGE_JPEG
				: name.endsWith(".mp4") ? MediaType.valueOf("video/mp4") : MediaType.APPLICATION_OCTET_STREAM;
		return ResponseEntity.ok()
			.contentType(type)
			.header("Content-Disposition", ContentDisposition.inline().filename(name).build().toString())
			.body(new InputStreamResource(in));
	}

}
