-- Closet looks (docs/PLAN-CLOSET.md): outfit sets from the user's own clothes and "buy this" looks, made on request,
-- every morning (TODAY: owned clothes only) and every midday (PICK: one item worth buying). Independent of lookbooks.

CREATE TABLE closet_sets (
    id                 UUID PRIMARY KEY,
    kind               TEXT        NOT NULL CHECK (kind IN ('ON_REQUEST', 'TODAY', 'PICK')),
    -- the day a TODAY or PICK set is for (local date); null for ON_REQUEST
    for_date           DATE,
    anchor_garment_id  UUID        REFERENCES garments (id),
    user_notes         TEXT,
    status             TEXT        NOT NULL CHECK (status IN ('SUGGESTING', 'READY', 'FAILED')),
    job_id             UUID,
    -- the looks as one document: they are always read and written together, ratings included
    looks              JSONB       NOT NULL DEFAULT '[]'::jsonb,
    notice             TEXT,
    failure            TEXT,
    created_at         TIMESTAMPTZ NOT NULL,
    updated_at         TIMESTAMPTZ NOT NULL,
    version            INT         NOT NULL DEFAULT 0,
    CHECK ((kind = 'ON_REQUEST') = (for_date IS NULL))
);

-- one morning set and one midday set per day, whatever restarts or retries happen
CREATE UNIQUE INDEX closet_sets_one_per_day ON closet_sets (kind, for_date) WHERE for_date IS NOT NULL;
CREATE INDEX closet_sets_recent ON closet_sets (created_at DESC);

-- what the user actually wore: one outfit per day, the last tap wins
CREATE TABLE closet_wear (
    worn_on      DATE PRIMARY KEY,
    set_id       UUID        NOT NULL REFERENCES closet_sets (id),
    position     INT         NOT NULL CHECK (position > 0),
    garment_ids  JSONB       NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL
);

ALTER TABLE generation_jobs DROP CONSTRAINT generation_jobs_job_type_check;
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_job_type_check CHECK (job_type IN (
    'ANALYZE_GARMENT', 'SUGGEST_OUTFITS', 'GENERATE_MODEL_REF', 'GENERATE_OUTFIT_IMAGE',
    'GENERATE_COVER', 'GENERATE_FLATLAY', 'EVALUATE_ASSET', 'RENDER_CAROUSEL', 'RENDER_REEL', 'READ_SIZE_CHART',
    'WRITE_EXPLAINER', 'VERIFY_EXPLAINER', 'GENERATE_EXPLAINER_IMAGE', 'TRANSLATE_EXPLAINER', 'PUBLISH_INSTAGRAM',
    'CHECK_EXPLAINER_IMAGES', 'SUGGEST_TOPICS', 'SUGGEST_CLOSET_LOOKS'));
