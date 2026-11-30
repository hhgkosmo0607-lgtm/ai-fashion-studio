-- F3.4 size charts (docs/SIZE-CHART.md §4)

ALTER TABLE garment_images DROP CONSTRAINT garment_images_kind_check;
ALTER TABLE garment_images ADD CONSTRAINT garment_images_kind_check
    CHECK (kind IN ('ORIGINAL', 'NORMALIZED', 'GARMENT_CROP', 'SIZE_CHART'));

ALTER TABLE generation_jobs DROP CONSTRAINT generation_jobs_job_type_check;
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_job_type_check CHECK (job_type IN (
    'ANALYZE_GARMENT', 'SUGGEST_OUTFITS', 'GENERATE_MODEL_REF', 'GENERATE_OUTFIT_IMAGE',
    'GENERATE_COVER', 'GENERATE_FLATLAY', 'EVALUATE_ASSET', 'RENDER_CAROUSEL', 'RENDER_REEL', 'READ_SIZE_CHART'));

CREATE TABLE size_charts (
    id               UUID PRIMARY KEY,
    garment_id       UUID        NOT NULL REFERENCES garments (id),
    source_image_id  UUID        NOT NULL REFERENCES garment_images (id),
    status           TEXT        NOT NULL CHECK (status IN ('PENDING', 'READY', 'NEEDS_REVIEW', 'CONFIRMED', 'SUPERSEDED', 'FAILED')),
    -- [{"label": "M", "cm": {"LENGTH": 70.0, "CHEST": 54.5}}], widths flat (half)
    rows             JSONB       NOT NULL DEFAULT '[]',
    owned_size       TEXT,
    warnings         TEXT[]      NOT NULL DEFAULT '{}',
    ai_raw           JSONB,
    user_edited      BOOLEAN     NOT NULL DEFAULT false,
    model            TEXT,
    prompt_version   TEXT,
    job_id           UUID,
    error_code       TEXT,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          INT         NOT NULL DEFAULT 0,
    CHECK (status <> 'CONFIRMED' OR owned_size IS NOT NULL)
);

-- one confirmed chart per garment; older ones become SUPERSEDED
CREATE UNIQUE INDEX size_charts_one_confirmed_uq ON size_charts (garment_id) WHERE status = 'CONFIRMED';
CREATE INDEX size_charts_garment_idx ON size_charts (garment_id, created_at DESC);
