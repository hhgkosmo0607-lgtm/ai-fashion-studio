-- The Instagram token after its last refresh (docs/TRACKS.md §8). The token in .env is only the seed: a long-lived
-- token lasts 60 days and every refresh returns the one to use from then on. seed_hash tells a new seed from the old.
CREATE TABLE instagram_token (
    id           BOOLEAN     PRIMARY KEY DEFAULT TRUE CHECK (id),
    seed_hash    TEXT        NOT NULL,
    access_token TEXT        NOT NULL,
    refreshed_at TIMESTAMPTZ,
    expires_at   TIMESTAMPTZ,
    first_seen_at TIMESTAMPTZ NOT NULL
);
