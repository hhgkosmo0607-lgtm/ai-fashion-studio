package com.aifashion.explainer.domain;

import java.time.Clock;
import java.util.UUID;

import com.aifashion.platform.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExplainerImageTest {
	private final Clock clock = Clock.systemUTC();

	@Test
	void readyAcceptAndRejectPreviousOnNewAttempt() {
		UUID explainer = UUID.randomUUID();
		ExplainerImage first = ExplainerImage.start(explainer, "photo", 1, clock);
		first.ready("explainers/a/b.png", "hash", 1024, 1536);
		first.accept();
		ExplainerImage next = ExplainerImage.start(explainer, "photo", 2, clock);
		first.reject();
		assertThat(first.status()).isEqualTo(ExplainerImage.Status.REJECTED);
		assertThat(next.status()).isEqualTo(ExplainerImage.Status.GENERATING);
		assertThatThrownBy(first::accept).isInstanceOf(DomainException.class);
	}

	@Test
	void failedAttemptCannotBecomeReady() {
		ExplainerImage image = ExplainerImage.start(UUID.randomUUID(), "photo", 3, clock);
		image.fail("REFUSED");
		assertThat(image.snapshot().failure()).isEqualTo("REFUSED");
		assertThatThrownBy(() -> image.ready("key", "hash", 1, 1)).isInstanceOf(DomainException.class);
		assertThatThrownBy(() -> ExplainerImage.start(UUID.randomUUID(), "photo", 4, clock))
				.isInstanceOf(DomainException.class).hasMessageContaining("attempt");
	}
}
