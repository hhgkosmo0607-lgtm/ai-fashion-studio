package com.aifashion.lookbook.domain;

import java.time.Instant;
import java.util.UUID;

import com.aifashion.lookbook.api.GenderMode;
import com.aifashion.lookbook.api.LookbookStatus;
import com.aifashion.lookbook.api.StylePreset;
import com.aifashion.platform.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LookbookTest {

	private static final Instant NOW = Instant.parse("2026-11-04T10:00:00Z");

	private Lookbook lookbook() {
		return Lookbook.start(UUID.randomUUID(), "브라운 코트", UUID.randomUUID(), StylePreset.CLASSIC_HERITAGE,
				GenderMode.MALE, NOW);
	}

	@Test
	void walksTheHappyPath() {
		var l = lookbook();
		for (var s : new LookbookStatus[] { LookbookStatus.STYLING, LookbookStatus.OUTFITS_APPROVED, LookbookStatus.MODEL_READY,
				LookbookStatus.GENERATING, LookbookStatus.REVIEW, LookbookStatus.COMPOSED, LookbookStatus.EXPORTED }) {
			l.advanceTo(s, NOW);
		}
		assertThat(l.status()).isEqualTo(LookbookStatus.EXPORTED);
	}

	@Test
	void cannotSkipAhead() {
		var l = lookbook();
		assertThatThrownBy(() -> l.advanceTo(LookbookStatus.GENERATING, NOW)).isInstanceOf(DomainException.class);
	}

	@Test
	void reviewCanGoBackToRegenerateOrRestyle() {
		var l = lookbook();
		l.advanceTo(LookbookStatus.STYLING, NOW);
		l.advanceTo(LookbookStatus.OUTFITS_APPROVED, NOW);
		l.advanceTo(LookbookStatus.MODEL_READY, NOW);
		l.advanceTo(LookbookStatus.GENERATING, NOW);
		l.advanceTo(LookbookStatus.REVIEW, NOW);
		l.advanceTo(LookbookStatus.GENERATING, NOW);
		assertThat(l.status()).isEqualTo(LookbookStatus.GENERATING);
		assertThatThrownBy(() -> l.advanceTo(LookbookStatus.STYLING, NOW)).isInstanceOf(DomainException.class);
	}

}
