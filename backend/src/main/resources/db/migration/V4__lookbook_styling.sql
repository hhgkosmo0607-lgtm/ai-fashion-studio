-- lookbook and styling modules (DATABASE.md §3.4–§3.7)

CREATE TABLE lookbooks (
    id                 UUID PRIMARY KEY,
    title              TEXT        NOT NULL CHECK (length(title) BETWEEN 1 AND 80),
    anchor_garment_id  UUID        NOT NULL REFERENCES garments (id),
    status             TEXT        NOT NULL CHECK (status IN ('DRAFT', 'ANALYZING', 'STYLING', 'OUTFITS_APPROVED',
                           'MODEL_READY', 'GENERATING', 'REVIEW', 'COMPOSED', 'EXPORTED')),
    style_preset       TEXT        NOT NULL,
    gender_mode        TEXT        NOT NULL CHECK (gender_mode IN ('MALE', 'FEMALE', 'UNISEX')),
    theme              JSONB       NOT NULL DEFAULT '{}'::jsonb,
    ai_disclosure      BOOLEAN     NOT NULL DEFAULT true,
    budget_cap_usd     NUMERIC(12, 6),
    archived_at        TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL,
    updated_at         TIMESTAMPTZ NOT NULL,
    version            INT         NOT NULL DEFAULT 0
);

CREATE INDEX lookbooks_recent_idx ON lookbooks (created_at DESC) WHERE archived_at IS NULL;

CREATE TABLE styling_requests (
    id                  UUID PRIMARY KEY,
    lookbook_id         UUID        NOT NULL REFERENCES lookbooks (id),
    revision            INT         NOT NULL CHECK (revision > 0),
    mode                TEXT        NOT NULL CHECK (mode IN ('AI_FREE', 'WARDROBE')),
    anchor_garment_id   UUID        NOT NULL REFERENCES garments (id),
    anchor_analysis_id  UUID        NOT NULL REFERENCES garment_analyses (id),
    include_wishlist    BOOLEAN     NOT NULL DEFAULT false,
    user_notes          TEXT,
    status              TEXT        NOT NULL CHECK (status IN ('SUGGESTING', 'PROPOSED', 'FAILED')),
    is_active           BOOLEAN     NOT NULL DEFAULT true,
    notice              TEXT,
    job_id              UUID REFERENCES generation_jobs (id),
    created_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    version             INT         NOT NULL DEFAULT 0,
    UNIQUE (lookbook_id, revision)
);

CREATE UNIQUE INDEX styling_requests_active_uq ON styling_requests (lookbook_id) WHERE is_active;

CREATE TABLE outfits (
    id                  UUID PRIMARY KEY,
    styling_request_id  UUID        NOT NULL REFERENCES styling_requests (id),
    position            SMALLINT    NOT NULL CHECK (position BETWEEN 1 AND 6),
    title_ko            TEXT        NOT NULL,
    title_en            TEXT        NOT NULL,
    concept             TEXT        NOT NULL,
    palette             JSONB       NOT NULL,
    rationale           TEXT        NOT NULL,
    model_slot          TEXT        NOT NULL CHECK (model_slot IN ('PRIMARY', 'SECONDARY')),
    status              TEXT        NOT NULL CHECK (status IN ('PROPOSED', 'APPROVED', 'REJECTED')),
    revision            INT         NOT NULL DEFAULT 1,
    assets_stale        BOOLEAN     NOT NULL DEFAULT false,
    created_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    UNIQUE (styling_request_id, position)
);

CREATE TABLE outfit_items (
    id           UUID PRIMARY KEY,
    outfit_id    UUID     NOT NULL REFERENCES outfits (id) ON DELETE CASCADE,
    slot         TEXT     NOT NULL CHECK (slot IN ('OUTER', 'TOP', 'MID_LAYER', 'BOTTOM', 'DRESS', 'SHOES', 'BAG',
                     'ACCESSORY', 'SCARF', 'EYEWEAR')),
    sort_order   SMALLINT NOT NULL,
    source       TEXT     NOT NULL CHECK (source IN ('WARDROBE', 'SUGGESTED')),
    garment_id   UUID REFERENCES garments (id),
    suggestion   JSONB,
    is_anchor    BOOLEAN  NOT NULL DEFAULT false,
    CHECK ((source = 'WARDROBE' AND garment_id IS NOT NULL AND suggestion IS NULL)
        OR (source = 'SUGGESTED' AND garment_id IS NULL AND suggestion IS NOT NULL)),
    CHECK (NOT is_anchor OR source = 'WARDROBE')
);

CREATE UNIQUE INDEX outfit_items_one_anchor_uq ON outfit_items (outfit_id) WHERE is_anchor;
