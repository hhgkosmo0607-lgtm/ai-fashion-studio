-- Posts put on Instagram on request (docs/TRACKS.md §4, stage B). The partial unique index is what keeps a piece from
-- being posted twice: one pending or published post per piece and kind; a failed one may be tried again.
CREATE TABLE instagram_posts (
    id           UUID        PRIMARY KEY,
    explainer_id UUID        NOT NULL REFERENCES explainers (id) ON DELETE CASCADE,
    kind         TEXT        NOT NULL CHECK (kind IN ('CAROUSEL', 'REEL')),
    status       TEXT        NOT NULL CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED')),
    export_id    UUID        NOT NULL,
    job_id       UUID,
    container_id TEXT,
    media_id     TEXT,
    permalink    TEXT,
    failure      TEXT,
    announced_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL
);
CREATE UNIQUE INDEX instagram_posts_one_live ON instagram_posts (explainer_id, kind) WHERE status <> 'FAILED';
CREATE INDEX instagram_posts_unannounced ON instagram_posts (updated_at) WHERE announced_at IS NULL AND status <> 'PENDING';

ALTER TABLE generation_jobs DROP CONSTRAINT generation_jobs_job_type_check;
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_job_type_check CHECK (job_type IN (
    'ANALYZE_GARMENT', 'SUGGEST_OUTFITS', 'GENERATE_MODEL_REF', 'GENERATE_OUTFIT_IMAGE',
    'GENERATE_COVER', 'GENERATE_FLATLAY', 'EVALUATE_ASSET', 'RENDER_CAROUSEL', 'RENDER_REEL', 'READ_SIZE_CHART',
    'WRITE_EXPLAINER', 'VERIFY_EXPLAINER', 'GENERATE_EXPLAINER_IMAGE', 'TRANSLATE_EXPLAINER', 'PUBLISH_INSTAGRAM'));
