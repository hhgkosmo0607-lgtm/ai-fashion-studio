-- jobs module: durable job queue and the cost ledger (DATABASE.md §3.9, §3.10)

CREATE TABLE generation_jobs (
    id                  UUID PRIMARY KEY,
    job_type            TEXT        NOT NULL CHECK (job_type IN (
                            'ANALYZE_GARMENT', 'SUGGEST_OUTFITS', 'GENERATE_MODEL_REF', 'GENERATE_OUTFIT_IMAGE',
                            'GENERATE_COVER', 'GENERATE_FLATLAY', 'EVALUATE_ASSET', 'RENDER_CAROUSEL', 'RENDER_REEL')),
    lookbook_id         UUID,
    target_type         TEXT,
    target_id           UUID,
    idempotency_key     TEXT        NOT NULL UNIQUE,
    input               JSONB       NOT NULL DEFAULT '{}'::jsonb,
    status              TEXT        NOT NULL CHECK (status IN (
                            'QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED', 'CANCELLED', 'BLOCKED_BUDGET', 'BLOCKED_QUOTA')),
    priority            SMALLINT    NOT NULL DEFAULT 0,
    attempt_count       SMALLINT    NOT NULL DEFAULT 0,
    max_attempts        SMALLINT    NOT NULL CHECK (max_attempts > 0),
    next_run_at         TIMESTAMPTZ NOT NULL,
    locked_by           TEXT,
    locked_until        TIMESTAMPTZ,
    is_billable         BOOLEAN     NOT NULL,
    estimated_cost_usd  NUMERIC(12, 6) NOT NULL DEFAULT 0,
    actual_cost_usd     NUMERIC(12, 6) NOT NULL DEFAULT 0,
    last_error_code     TEXT,
    last_error_message  TEXT,
    started_at          TIMESTAMPTZ,
    finished_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    version             INT         NOT NULL DEFAULT 0,
    CHECK (attempt_count <= max_attempts),
    CHECK (status <> 'RUNNING' OR (locked_by IS NOT NULL AND locked_until IS NOT NULL))
);

CREATE INDEX generation_jobs_poll_idx ON generation_jobs (status, next_run_at, priority) WHERE status = 'QUEUED';
CREATE INDEX generation_jobs_lookbook_idx ON generation_jobs (lookbook_id, created_at);
-- one active job per (type, target): a second request for the same image must not run in parallel
CREATE UNIQUE INDEX generation_jobs_active_target_uq ON generation_jobs (job_type, target_id)
    WHERE status IN ('QUEUED', 'RUNNING') AND target_id IS NOT NULL;

CREATE TABLE generation_attempts (
    id                   UUID PRIMARY KEY,
    job_id               UUID        NOT NULL REFERENCES generation_jobs (id),
    attempt_no           SMALLINT    NOT NULL,
    provider             TEXT        NOT NULL,
    model                TEXT        NOT NULL,
    operation            TEXT        NOT NULL CHECK (operation IN ('generate', 'edit', 'judge', 'chat', 'render')),
    request_hash         CHAR(64),
    provider_request_id  TEXT,
    status               TEXT        NOT NULL CHECK (status IN ('SUCCEEDED', 'FAILED', 'TIMEOUT', 'REJECTED_POLICY', 'QUOTA_EXHAUSTED')),
    input_tokens         INT,
    output_tokens        INT,
    image_count          INT         NOT NULL DEFAULT 0,
    cost_usd             NUMERIC(12, 6) NOT NULL DEFAULT 0,
    cost_source          TEXT        NOT NULL CHECK (cost_source IN ('PROVIDER_REPORTED', 'ESTIMATED_FROM_PRICE_TABLE', 'SUBSCRIPTION')),
    latency_ms           INT,
    error_code           TEXT,
    error_detail         TEXT,
    lookbook_id          UUID,
    started_at           TIMESTAMPTZ NOT NULL,
    finished_at          TIMESTAMPTZ NOT NULL,
    UNIQUE (job_id, attempt_no)
);

CREATE INDEX generation_attempts_started_idx ON generation_attempts (started_at);
CREATE INDEX generation_attempts_lookbook_idx ON generation_attempts (lookbook_id);

-- Spring Modulith event publication registry (library schema v2, managed here instead of auto-init)
CREATE TABLE event_publication (
    id                     UUID NOT NULL PRIMARY KEY,
    listener_id            TEXT NOT NULL,
    event_type             TEXT NOT NULL,
    serialized_event       TEXT NOT NULL,
    publication_date       TIMESTAMPTZ NOT NULL,
    completion_date        TIMESTAMPTZ,
    status                 TEXT,
    completion_attempts    INT,
    last_resubmission_date TIMESTAMPTZ
);
CREATE INDEX event_publication_serialized_event_hash_idx ON event_publication USING hash (serialized_event);
CREATE INDEX event_publication_by_completion_date_idx ON event_publication (completion_date);
