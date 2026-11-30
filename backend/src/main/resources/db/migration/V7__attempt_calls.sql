-- One job attempt may call a provider more than once (e.g. outfit suggestions retried after a rule check);
-- every call is a ledger row.
ALTER TABLE generation_attempts ADD COLUMN call_no SMALLINT NOT NULL DEFAULT 0;
ALTER TABLE generation_attempts DROP CONSTRAINT generation_attempts_job_id_attempt_no_key;
ALTER TABLE generation_attempts ADD CONSTRAINT generation_attempts_call_uq UNIQUE (job_id, attempt_no, call_no);
