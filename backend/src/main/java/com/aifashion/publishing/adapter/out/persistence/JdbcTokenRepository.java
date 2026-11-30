package com.aifashion.publishing.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import com.aifashion.publishing.application.port.TokenRepository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** instagram_token (V26): a single row. */
@Repository
class JdbcTokenRepository implements TokenRepository {

	private final JdbcClient jdbc;

	JdbcTokenRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<StoredToken> find() {
		return jdbc.sql("SELECT seed_hash, access_token, refreshed_at, expires_at, first_seen_at FROM instagram_token")
			.query((rs, n) -> new StoredToken(rs.getString("seed_hash"), rs.getString("access_token"),
					instant(rs.getTimestamp("refreshed_at")), instant(rs.getTimestamp("expires_at")),
					instant(rs.getTimestamp("first_seen_at"))))
			.optional();
	}

	@Override
	public void save(StoredToken t) {
		jdbc.sql("""
				INSERT INTO instagram_token (id, seed_hash, access_token, refreshed_at, expires_at, first_seen_at)
				VALUES (TRUE, :seed, :token, :refreshed, :expires, :seen)
				ON CONFLICT (id) DO UPDATE SET seed_hash = :seed, access_token = :token, refreshed_at = :refreshed,
				       expires_at = :expires, first_seen_at = :seen""")
			.param("seed", t.seedHash()).param("token", t.accessToken()).param("refreshed", timestamp(t.refreshedAt()))
			.param("expires", timestamp(t.expiresAt())).param("seen", timestamp(t.firstSeenAt())).update();
	}

	private static Instant instant(Timestamp t) {
		return t == null ? null : t.toInstant();
	}

	private static Timestamp timestamp(Instant i) {
		return i == null ? null : Timestamp.from(i);
	}

}
