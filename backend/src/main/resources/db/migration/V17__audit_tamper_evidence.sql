-- V17: tamper-evident, append-only audit trail (PostgreSQL; Flyway runs only on the postgres profile).
-- 1. Hash chain: each row stores the previous row's hash and SHA-256(prev + content).
ALTER TABLE audit_events ADD COLUMN IF NOT EXISTS prev_hash VARCHAR(64);
ALTER TABLE audit_events ADD COLUMN IF NOT EXISTS row_hash  VARCHAR(64);

-- 2. Single-row chain head; writers lock it so inserts are chained in order.
CREATE TABLE IF NOT EXISTS audit_chain_head (
    id            SMALLINT PRIMARY KEY CHECK (id = 1),
    last_hash     VARCHAR(64) NOT NULL,
    last_event_id BIGINT,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);
INSERT INTO audit_chain_head (id, last_hash) VALUES (1, 'GENESIS') ON CONFLICT (id) DO NOTHING;

-- 3. Database-enforced append-only: no UPDATE, DELETE or TRUNCATE on audit rows,
--    whichever client connects (the application, psql, a BI tool).
CREATE OR REPLACE FUNCTION audit_events_append_only() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_events is append-only (% blocked)', TG_OP
        USING ERRCODE = 'insufficient_privilege';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_audit_events_no_update_delete ON audit_events;
CREATE TRIGGER trg_audit_events_no_update_delete
    BEFORE UPDATE OR DELETE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION audit_events_append_only();

DROP TRIGGER IF EXISTS trg_audit_events_no_truncate ON audit_events;
CREATE TRIGGER trg_audit_events_no_truncate
    BEFORE TRUNCATE ON audit_events
    FOR EACH STATEMENT EXECUTE FUNCTION audit_events_append_only();

CREATE INDEX IF NOT EXISTS idx_audit_events_action ON audit_events (action);
