package com.aifashion.publishing.application;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.aifashion.publishing.application.port.InstagramGateway;
import com.aifashion.publishing.application.port.TokenRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InstagramTokensTest {

	private static final Instant START = Instant.parse("2026-11-27T00:00:00Z");

	private Instant now = START;
	private final Clock clock = new Clock() {
		@Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
		@Override public Clock withZone(java.time.ZoneId zone) { return this; }
		@Override public Instant instant() { return now; }
	};
	private final Memory memory = new Memory();
	private final Refreshing gateway = new Refreshing();

	@Test
	void theSeedIsUsedUntilItIsADayOldThenRefreshedAboutEveryTenDays() {
		InstagramTokens tokens = new InstagramTokens("SEED", memory, clock);
		assertThat(tokens.current()).isEqualTo("SEED");
		assertThat(tokens.expiresAt()).isEmpty();

		// the documentation refuses a token younger than 24 hours
		now = START.plus(Duration.ofHours(23));
		assertThat(tokens.refreshIfDue(gateway)).isFalse();

		now = START.plus(Duration.ofHours(25));
		assertThat(tokens.refreshIfDue(gateway)).isTrue();
		assertThat(tokens.current()).isEqualTo("FRESH-1");
		assertThat(tokens.expiresAt()).contains(now.plus(Duration.ofDays(60)));

		now = now.plus(Duration.ofDays(9));
		assertThat(tokens.refreshIfDue(gateway)).isFalse();
		now = now.plus(Duration.ofDays(2));
		assertThat(tokens.refreshIfDue(gateway)).isTrue();
		assertThat(tokens.current()).isEqualTo("FRESH-2");
		assertThat(gateway.refreshes).isEqualTo(2);
	}

	@Test
	void theStoredTokenSurvivesARestartAndANewSeedStartsOver() {
		InstagramTokens first = new InstagramTokens("SEED", memory, clock);
		first.current();
		now = START.plus(Duration.ofDays(2));
		first.refreshIfDue(gateway);

		// after a restart .env still holds the old seed: the refreshed token is the one in use
		assertThat(new InstagramTokens("SEED", memory, clock).current()).isEqualTo("FRESH-1");

		// the user put a new token in .env: it wins, and its day of waiting starts now
		InstagramTokens replaced = new InstagramTokens("NEW-SEED", memory, clock);
		assertThat(replaced.current()).isEqualTo("NEW-SEED");
		assertThat(replaced.refreshIfDue(gateway)).isFalse();
		assertThat(memory.stored.accessToken()).isEqualTo("NEW-SEED");
		assertThat(memory.stored.seedHash()).doesNotContain("SEED");
	}

	static class Memory implements TokenRepository {
		StoredToken stored;

		@Override public Optional<StoredToken> find() { return Optional.ofNullable(stored); }
		@Override public void save(StoredToken token) { stored = token; }
	}

	static class Refreshing implements InstagramGateway {
		int refreshes;

		@Override public RefreshedToken refreshToken() {
			return new RefreshedToken("FRESH-" + ++refreshes, Duration.ofDays(60));
		}
		@Override public String carouselItem(URI image) { throw new UnsupportedOperationException(); }
		@Override public String carousel(List<String> items, String caption) { throw new UnsupportedOperationException(); }
		@Override public String reel(URI video, String caption) { throw new UnsupportedOperationException(); }
		@Override public ContainerStatus status(String containerId) { throw new UnsupportedOperationException(); }
		@Override public String publish(String containerId) { throw new UnsupportedOperationException(); }
		@Override public Optional<String> permalink(String mediaId) { throw new UnsupportedOperationException(); }
	}

}
