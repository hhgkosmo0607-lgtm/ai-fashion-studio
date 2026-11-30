-- generation and quality modules (DATABASE.md §3.8, §3.11, §3.12)

CREATE TABLE model_profiles (
    id                  UUID PRIMARY KEY,
    lookbook_id         UUID        NOT NULL REFERENCES lookbooks (id),
    slot                TEXT        NOT NULL CHECK (slot IN ('PRIMARY', 'SECONDARY')),
    presentation        TEXT        NOT NULL CHECK (presentation IN ('MALE', 'FEMALE')),
    appearance_spec     JSONB       NOT NULL,
    reference_asset_id  UUID,
    status              TEXT        NOT NULL CHECK (status IN ('DRAFT', 'GENERATING', 'APPROVED', 'REJECTED')),
    created_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    version             INT         NOT NULL DEFAULT 0,
    UNIQUE (lookbook_id, slot),
    CHECK (status <> 'APPROVED' OR reference_asset_id IS NOT NULL)
);

CREATE TABLE generated_assets (
    id                UUID PRIMARY KEY,
    lookbook_id       UUID        NOT NULL REFERENCES lookbooks (id),
    job_id            UUID REFERENCES generation_jobs (id),
    attempt_id        UUID REFERENCES generation_attempts (id),
    candidate_index   SMALLINT    NOT NULL DEFAULT 0,
    kind              TEXT        NOT NULL CHECK (kind IN ('MODEL_REFERENCE', 'OUTFIT', 'COVER', 'FLATLAY')),
    outfit_id         UUID REFERENCES outfits (id),
    outfit_revision   INT,
    model_profile_id  UUID REFERENCES model_profiles (id),
    asset_version     INT         NOT NULL,
    supersedes_id     UUID REFERENCES generated_assets (id),
    status            TEXT        NOT NULL CHECK (status IN ('CANDIDATE', 'SELECTED', 'REJECTED')),
    is_stale          BOOLEAN     NOT NULL DEFAULT false,
    storage_key       TEXT        NOT NULL UNIQUE,
    sha256            CHAR(64)    NOT NULL,
    width             INT         NOT NULL,
    height            INT         NOT NULL,
    prompt_spec       JSONB       NOT NULL,
    auto_verdict      TEXT CHECK (auto_verdict IN ('PASS', 'WARN', 'FAIL')),
    human_verdict     TEXT CHECK (human_verdict IN ('APPROVED', 'REJECTED')),
    auto_regenerated  BOOLEAN     NOT NULL DEFAULT false,
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    UNIQUE (attempt_id, candidate_index),
    CHECK (kind <> 'OUTFIT' OR outfit_id IS NOT NULL),
    CHECK (kind <> 'MODEL_REFERENCE' OR model_profile_id IS NOT NULL)
);

-- GA1: one selected image per outfit and kind, per model profile, and one cover per lookbook
CREATE UNIQUE INDEX generated_assets_selected_outfit_uq ON generated_assets (outfit_id, kind)
    WHERE status = 'SELECTED' AND outfit_id IS NOT NULL;
CREATE UNIQUE INDEX generated_assets_selected_model_uq ON generated_assets (model_profile_id)
    WHERE status = 'SELECTED' AND kind = 'MODEL_REFERENCE';
CREATE UNIQUE INDEX generated_assets_selected_cover_uq ON generated_assets (lookbook_id)
    WHERE status = 'SELECTED' AND kind = 'COVER';
CREATE INDEX generated_assets_lookbook_idx ON generated_assets (lookbook_id, kind, created_at);

ALTER TABLE model_profiles ADD CONSTRAINT model_profiles_reference_fk
    FOREIGN KEY (reference_asset_id) REFERENCES generated_assets (id);

CREATE TABLE quality_reports (
    id                UUID PRIMARY KEY,
    subject_type      TEXT        NOT NULL CHECK (subject_type IN ('ASSET', 'SLIDE_RENDER', 'EXPORT')),
    subject_id        UUID        NOT NULL,
    evaluator         TEXT        NOT NULL CHECK (evaluator IN ('AUTO_METRIC', 'AUTO_VLM', 'HUMAN')),
    criteria_version  TEXT        NOT NULL,
    scores            JSONB       NOT NULL,
    verdict           TEXT        NOT NULL CHECK (verdict IN ('PASS', 'WARN', 'FAIL')),
    summary           TEXT,
    fix_hints         JSONB       NOT NULL DEFAULT '[]'::jsonb,
    created_at        TIMESTAMPTZ NOT NULL
);

CREATE INDEX quality_reports_subject_idx ON quality_reports (subject_type, subject_id, created_at DESC);
