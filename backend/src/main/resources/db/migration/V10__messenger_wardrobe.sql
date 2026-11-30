-- F3.4 over Telegram: which garment a chat talked about last, and who asked for which size chart

CREATE TABLE bot_chat_garments (
    chat_id     BIGINT      PRIMARY KEY,
    garment_id  UUID        NOT NULL REFERENCES garments (id),
    updated_at  TIMESTAMPTZ NOT NULL
);

CREATE TABLE bot_size_requests (
    size_chart_id  UUID        PRIMARY KEY REFERENCES size_charts (id),
    chat_id        BIGINT      NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL
);
