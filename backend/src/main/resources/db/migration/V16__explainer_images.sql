CREATE TABLE explainer_images (
    id UUID PRIMARY KEY,
    explainer_id UUID NOT NULL REFERENCES explainers (id),
    slide_id TEXT NOT NULL,
    attempt SMALLINT NOT NULL CHECK (attempt BETWEEN 1 AND 3),
    status TEXT NOT NULL CHECK (status IN ('GENERATING', 'READY', 'ACCEPTED', 'REJECTED', 'FAILED')),
    storage_key TEXT,
    sha256 CHAR(64),
    width INT NOT NULL DEFAULT 0,
    height INT NOT NULL DEFAULT 0,
    failure TEXT,
    job_id UUID REFERENCES generation_jobs (id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version INT NOT NULL DEFAULT 0,
    UNIQUE (explainer_id, slide_id, attempt)
);

CREATE INDEX explainer_images_explainer_idx ON explainer_images (explainer_id, slide_id, attempt DESC);

ALTER TABLE generation_jobs DROP CONSTRAINT generation_jobs_job_type_check;
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_job_type_check CHECK (job_type IN (
    'ANALYZE_GARMENT', 'SUGGEST_OUTFITS', 'GENERATE_MODEL_REF', 'GENERATE_OUTFIT_IMAGE',
    'GENERATE_COVER', 'GENERATE_FLATLAY', 'EVALUATE_ASSET', 'RENDER_CAROUSEL', 'RENDER_REEL', 'READ_SIZE_CHART',
    'WRITE_EXPLAINER', 'VERIFY_EXPLAINER', 'GENERATE_EXPLAINER_IMAGE'));
