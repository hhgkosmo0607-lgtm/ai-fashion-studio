-- analysis module (DATABASE.md §3.3)

CREATE TABLE garment_analyses (
    id                UUID PRIMARY KEY,
    garment_id        UUID        NOT NULL REFERENCES garments (id),
    source_image_id   UUID        NOT NULL REFERENCES garment_images (id),
    analysis_version  INT         NOT NULL CHECK (analysis_version > 0),
    status            TEXT        NOT NULL CHECK (status IN ('PENDING', 'DRAFT', 'CONFIRMED', 'SUPERSEDED', 'FAILED')),
    attributes        JSONB,
    detection         JSONB,
    ai_raw            JSONB,
    user_edited       BOOLEAN     NOT NULL DEFAULT false,
    provider          TEXT,
    model             TEXT,
    prompt_version    TEXT,
    job_id            UUID REFERENCES generation_jobs (id),
    error_code        TEXT,
    confirmed_at      TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    version           INT         NOT NULL DEFAULT 0,
    UNIQUE (garment_id, analysis_version),
    CHECK (status NOT IN ('DRAFT', 'CONFIRMED') OR attributes IS NOT NULL),
    CHECK ((status = 'CONFIRMED') = (confirmed_at IS NOT NULL) OR status = 'SUPERSEDED')
);

-- A1: at most one confirmed analysis per garment
CREATE UNIQUE INDEX garment_analyses_confirmed_uq ON garment_analyses (garment_id) WHERE status = 'CONFIRMED';
