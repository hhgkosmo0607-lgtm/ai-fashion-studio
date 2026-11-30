package com.aifashion.publishing.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import com.aifashion.platform.Hashes;
import com.aifashion.publishing.application.port.InstagramGateway;
import com.aifashion.publishing.application.port.TokenRepository;
import com.aifashion.publishing.application.port.TokenRepository.StoredToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the Instagram token alive (docs/TRACKS.md §8). A long-lived token lasts 60 days and may be refreshed once it
 * is a day old; a refresh gives 60 more days. The token in .env is the seed: it is used until the first refresh, and
 * after that the stored one is. Putting a different token in .env starts over from that one.
 */
public class InstagramTokens {

	private static final Logger log = LoggerFactory.getLogger(InstagramTokens.class);

	/** The documentation refuses a token younger than this. */
	static final Duration MIN_AGE = Duration.ofHours(24);

	/** Refreshed again once fewer days than this are left, i.e. about every ten days. */
	static final Duration REFRESH_BELOW = Duration.ofDays(50);

	private final String seed;
	private final String seedHash;
	private final TokenRepository repository;
	private final Clock clock;
	private StoredToken current;

	public InstagramTokens(String seed, TokenRepository repository, Clock clock) {
		this.seed = seed;
		this.seedHash = Hashes.sha256(seed.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		this.repository = repository;
		this.clock = clock;
	}

	/** The token to send with a request. */
	public synchronized String current() {
		return stored().accessToken();
	}

	/** @return true when a new token was stored */
	public synchronized boolean refreshIfDue(InstagramGateway gateway) {
		StoredToken token = stored();
		Instant now = clock.instant();
		Instant since = token.refreshedAt() == null ? token.firstSeenAt() : token.refreshedAt();
		boolean due = token.expiresAt() == null || Duration.between(now, token.expiresAt()).compareTo(REFRESH_BELOW) < 0;
		if (!due || Duration.between(since, now).compareTo(MIN_AGE) < 0) {
			return false;
		}
		InstagramGateway.RefreshedToken fresh = gateway.refreshToken();
		current = new StoredToken(seedHash, fresh.accessToken(), now, now.plus(fresh.expiresIn()), token.firstSeenAt());
		repository.save(current);
		log.info("Instagram token refreshed; valid until {}", current.expiresAt());
		return true;
	}

	/** Days left, when known: after the first refresh. */
	public synchronized java.util.Optional<Instant> expiresAt() {
		return java.util.Optional.ofNullable(stored().expiresAt());
	}

	private StoredToken stored() {
		if (current == null) {
			current = repository.find().filter(t -> t.seedHash().equals(seedHash)).orElseGet(() -> {
				StoredToken first = new StoredToken(seedHash, seed, null, null, clock.instant());
				repository.save(first);
				return first;
			});
		}
		return current;
	}

}
