package com.aifashion.platform.codex;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CodexUsageController {

	private final CodexUsage usage;

	CodexUsageController(CodexUsage usage) {
		this.usage = usage;
	}

	/** ChatGPT plan usage as Codex last saw it; 204 before the first run. */
	@GetMapping("/api/v1/codex/usage")
	ResponseEntity<CodexUsage.Usage> usage() {
		return usage.latest().map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
	}

}
