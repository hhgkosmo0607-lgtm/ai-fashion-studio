CREATE TABLE bot_sessions (
    id UUID PRIMARY KEY,
    chat_id BIGINT NOT NULL,
    lookbook_id UUID NOT NULL REFERENCES lookbooks(id),
    garment_id UUID NOT NULL REFERENCES garments(id),
    mode TEXT NOT NULL CHECK (mode IN ('AUTO', 'CONFIRM')),
    stage TEXT NOT NULL CHECK (stage IN ('ANALYZING', 'STYLING', 'MODEL', 'GENERATING', 'REVIEW', 'RENDERING', 'DELIVERED', 'FAILED', 'CANCELLED')),
    notes TEXT,
    last_notice TEXT,
    pending_question TEXT,
    analysis_retries INT NOT NULL DEFAULT 0 CHECK (analysis_retries BETWEEN 0 AND 1),
    final_approved BOOLEAN NOT NULL DEFAULT FALSE,
    delivered_parts TEXT[] NOT NULL DEFAULT '{}',
    failure TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX bot_sessions_one_active_per_chat ON bot_sessions(chat_id)
    WHERE stage NOT IN ('DELIVERED', 'FAILED', 'CANCELLED');
CREATE TABLE bot_chats (
    chat_id BIGINT PRIMARY KEY,
    default_mode TEXT NOT NULL CHECK (default_mode IN ('AUTO', 'CONFIRM'))
);
CREATE TABLE bot_state (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);
