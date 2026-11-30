-- The Chinese (Xiaohongshu) edition of an explainer (docs/CLOSET-ARCHIVE.md §5): one translated manuscript per piece,
-- tied to the hash of the Korean manuscript it was made from. Rendering it is a third export kind.
CREATE TABLE explainer_translations (
    explainer_id UUID        PRIMARY KEY REFERENCES explainers (id) ON DELETE CASCADE,
    lang         TEXT        NOT NULL CHECK (lang IN ('zh-CN')),
    source_hash  TEXT        NOT NULL,
    status       TEXT        NOT NULL CHECK (status IN ('PENDING', 'READY', 'FAILED')),
    manuscript   JSONB,
    failure      TEXT,
    updated_at   TIMESTAMPTZ NOT NULL
);

ALTER TABLE generation_jobs DROP CONSTRAINT generation_jobs_job_type_check;
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_job_type_check CHECK (job_type IN (
    'ANALYZE_GARMENT', 'SUGGEST_OUTFITS', 'GENERATE_MODEL_REF', 'GENERATE_OUTFIT_IMAGE',
    'GENERATE_COVER', 'GENERATE_FLATLAY', 'EVALUATE_ASSET', 'RENDER_CAROUSEL', 'RENDER_REEL', 'READ_SIZE_CHART',
    'WRITE_EXPLAINER', 'VERIFY_EXPLAINER', 'GENERATE_EXPLAINER_IMAGE', 'TRANSLATE_EXPLAINER'));

ALTER TABLE media_exports DROP CONSTRAINT media_exports_kind_check;
ALTER TABLE media_exports ADD CONSTRAINT media_exports_kind_check CHECK (kind IN ('CAROUSEL', 'REEL', 'CAROUSEL_ZH'));
