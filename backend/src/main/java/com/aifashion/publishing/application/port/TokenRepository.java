package com.aifashion.publishing.application.port;

import java.time.Instant;
import java.util.Optional;

/** The one stored Instagram token. */
public interface TokenRepository {

	/**
	 * @param seedHash hash of the configured token this one descends from
	 * @param refreshedAt null until the first refresh
	 * @param expiresAt null until the first refresh: the age of a configured token is not known
	 */
	record StoredToken(String seedHash, String accessToken, Instant refreshedAt, Instant expiresAt, Instant firstSeenAt) {
	}

	Optional<StoredToken> find();

	void save(StoredToken token);

}
