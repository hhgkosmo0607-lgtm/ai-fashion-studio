-- F11 explainer content (docs/EXPLAINER.md §8). Export ownership and the bot table come with their own units.

CREATE TABLE explainers (
    id               UUID PRIMARY KEY,
    garment_id       UUID        REFERENCES garments (id),
    topic            TEXT        NOT NULL CHECK (length(topic) BETWEEN 1 AND 200),
    status           TEXT        NOT NULL CHECK (status IN ('DRAFT', 'WRITING', 'VERIFYING', 'REVIEW', 'APPROVED', 'FAILED')),
    manuscript       JSONB,
    manuscript_hash  CHAR(64),
    -- the report keeps the manuscript hash it checked; a different current hash means stale
    verification     JSONB,
    -- item id -> text hash at verification time
    verified_items   JSONB       NOT NULL DEFAULT '{}',
    -- item id -> {itemId, textHash, choice}
    decisions        JSONB       NOT NULL DEFAULT '{}',
    failure          TEXT,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          INT         NOT NULL DEFAULT 0,
    CHECK ((manuscript IS NULL) = (manuscript_hash IS NULL)),
    CHECK (status NOT IN ('REVIEW', 'APPROVED') OR (manuscript IS NOT NULL AND verification IS NOT NULL))
);

CREATE INDEX explainers_recent_idx ON explainers (updated_at DESC);

ALTER TABLE generation_jobs DROP CONSTRAINT generation_jobs_job_type_check;
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_job_type_check CHECK (job_type IN (
    'ANALYZE_GARMENT', 'SUGGEST_OUTFITS', 'GENERATE_MODEL_REF', 'GENERATE_OUTFIT_IMAGE',
    'GENERATE_COVER', 'GENERATE_FLATLAY', 'EVALUATE_ASSET', 'RENDER_CAROUSEL', 'RENDER_REEL', 'READ_SIZE_CHART',
    'WRITE_EXPLAINER', 'VERIFY_EXPLAINER'));
