package com.aifashion.platform.codex;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class CodexUsageTest {

	@Test
	void readsTheLastReportedLimitsAndSkipsSessionsWithoutOne(@TempDir Path sessions) throws Exception {
		Path day = Files.createDirectories(sessions.resolve("2026/11/04"));
		Files.writeString(day.resolve("old.jsonl"), """
				{"type":"event_msg","payload":{"type":"token_count","rate_limits":{"primary":{"used_percent":40.0,"window_minutes":300,"resets_at":1793804951},"secondary":{"used_percent":6.0,"window_minutes":10080,"resets_at":1794391751}}}}
				{"type":"event_msg","payload":{"type":"token_count","rate_limits":{"primary":{"used_percent":62.0,"window_minutes":300,"resets_at":1793804951},"secondary":{"used_percent":10.0,"window_minutes":10080,"resets_at":1794391751}}}}
				""");
		Thread.sleep(20);
		Files.writeString(day.resolve("running.jsonl"), "{\"type\":\"session_meta\",\"payload\":{}}\n");
		Thread.sleep(20);
		// a run refused at the limit reports a "premium" bucket without windows; it must not read as 0%
		Files.writeString(day.resolve("refused.jsonl"), """
				{"type":"event_msg","payload":{"type":"token_count","rate_limits":{"limit_id":"premium","primary":null,"secondary":null}}}
				""");
		var usage = new CodexUsage(sessions, JsonMapper.builder().build()).latest().orElseThrow();
		assertThat(usage.fiveHourPercent()).isEqualTo(62.0);
		assertThat(usage.weeklyPercent()).isEqualTo(10.0);
		assertThat(usage.fiveHourResetsAt()).isEqualTo(Instant.ofEpochSecond(1793804951));
	}

	@Test
	void emptyWithoutSessions(@TempDir Path sessions) {
		assertThat(new CodexUsage(sessions.resolve("none"), JsonMapper.builder().build()).latest()).isEmpty();
	}

}
