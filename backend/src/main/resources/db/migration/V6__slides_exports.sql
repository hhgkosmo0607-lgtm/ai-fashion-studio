-- export module: slides and rendered outputs (DATABASE.md §3.13, §3.14)
-- Slides live with export, not lookbook: composing them needs generation and styling, which already depend on
-- lookbook, so keeping them in lookbook would create a module cycle.

CREATE TABLE lookbook_slides (
    id                UUID PRIMARY KEY,
    lookbook_id       UUID        NOT NULL REFERENCES lookbooks (id) ON DELETE CASCADE,
    format            TEXT        NOT NULL CHECK (format IN ('CAROUSEL_4x5', 'REEL_9x16')),
    position          SMALLINT    NOT NULL CHECK (position BETWEEN 1 AND 9),
    slide_type        TEXT        NOT NULL CHECK (slide_type IN ('COVER', 'OUTFIT', 'COLOR_GUIDE', 'LAYERING_GUIDE')),
    template_key      TEXT        NOT NULL,
    outfit_id         UUID REFERENCES outfits (id),
    asset_id          UUID REFERENCES generated_assets (id),
    crop_x            REAL        NOT NULL DEFAULT 50 CHECK (crop_x BETWEEN 0 AND 100),
    crop_y            REAL        NOT NULL DEFAULT 50 CHECK (crop_y BETWEEN 0 AND 100),
    content           JSONB       NOT NULL,
    content_revision  INT         NOT NULL DEFAULT 1,
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    UNIQUE (lookbook_id, format, position)
);

CREATE TABLE media_exports (
    id           UUID PRIMARY KEY,
    lookbook_id  UUID        NOT NULL REFERENCES lookbooks (id),
    kind         TEXT        NOT NULL CHECK (kind IN ('CAROUSEL', 'REEL')),
    status       TEXT        NOT NULL CHECK (status IN ('QUEUED', 'RENDERING', 'READY', 'FAILED')),
    job_id       UUID REFERENCES generation_jobs (id),
    input_hash   CHAR(64)    NOT NULL,
    files        JSONB       NOT NULL DEFAULT '[]'::jsonb,
    probe        JSONB       NOT NULL DEFAULT '{}'::jsonb,
    error        TEXT,
    created_at   TIMESTAMPTZ NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL
);

CREATE INDEX media_exports_lookbook_idx ON media_exports (lookbook_id, kind, created_at DESC);
