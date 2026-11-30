package com.aifashion.platform.id;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IdsTest {

	@Test
	void isVersion7WithRfcVariant() {
		UUID id = Ids.newId();
		assertThat(id.version()).isEqualTo(7);
		assertThat(id.variant()).isEqualTo(2);
	}

	@Test
	void ordersByCreationTime() {
		UUID earlier = Ids.newId(Clock.fixed(Instant.parse("2026-11-04T00:00:00Z"), ZoneOffset.UTC));
		UUID later = Ids.newId(Clock.fixed(Instant.parse("2026-11-04T00:00:01Z"), ZoneOffset.UTC));
		assertThat(earlier.toString()).isLessThan(later.toString());
	}

	@Test
	void embedsTheTimestamp() {
		Instant at = Instant.parse("2026-11-04T10:20:30.456Z");
		UUID id = Ids.newId(Clock.fixed(at, ZoneOffset.UTC));
		assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(at.toEpochMilli());
	}

}
