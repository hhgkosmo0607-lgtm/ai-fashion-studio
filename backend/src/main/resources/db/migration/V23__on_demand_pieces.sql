-- 2026-11-20 (user: "매일 말고 텔레그램으로 요청하면 오게"): pieces are made on request, not once a day.
-- The topic pool stays; the one-run-per-day ledger is replaced by a list of the pieces made automatically.
DROP TABLE daily_runs;

CREATE TABLE auto_pieces (
    explainer_id UUID        PRIMARY KEY REFERENCES explainers (id) ON DELETE CASCADE,
    lane         TEXT        CHECK (lane IN ('OUTFIT', 'HISTORY', 'CURIOSITY')),
    created_at   TIMESTAMPTZ NOT NULL
);
