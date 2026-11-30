-- F11 over Telegram: which chat asked for which explainer, and the last status it was told about
CREATE TABLE bot_explainer_requests (
    explainer_id  UUID        PRIMARY KEY REFERENCES explainers (id),
    chat_id       BIGINT      NOT NULL,
    last_status   TEXT,
    updated_at    TIMESTAMPTZ NOT NULL
);
CREATE INDEX bot_explainer_requests_open_idx ON bot_explainer_requests (last_status);
