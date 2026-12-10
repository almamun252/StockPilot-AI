-- Approved account-only schema subset. No seed data.
CREATE TABLE users (
    id TEXT PRIMARY KEY NOT NULL,
    email TEXT NOT NULL COLLATE NOCASE UNIQUE,
    display_name TEXT NOT NULL CHECK (length(trim(display_name)) BETWEEN 1 AND 120),
    password_hash TEXT NOT NULL CHECK (length(password_hash) >= 20),
    role TEXT NOT NULL CHECK (role IN ('FARMER','TRADER','WAREHOUSE_STAFF','WAREHOUSE_MANAGER','SYSTEM_ADMIN')),
    status TEXT NOT NULL CHECK (status IN ('PENDING','ACTIVE','SUSPENDED')),
    created_at TEXT NOT NULL,
    CHECK (length(email) BETWEEN 3 AND 254)
) STRICT;
-- statement
CREATE TABLE customer_profiles (
    user_id TEXT PRIMARY KEY NOT NULL REFERENCES users(id),
    phone TEXT NOT NULL,
    address TEXT NOT NULL
) STRICT;
-- statement
CREATE TABLE idempotency_requests (
    id TEXT PRIMARY KEY NOT NULL,
    actor_id TEXT NOT NULL REFERENCES users(id),
    operation TEXT NOT NULL,
    request_key TEXT NOT NULL,
    request_hash TEXT NOT NULL,
    result_type TEXT NOT NULL,
    result_id TEXT NOT NULL,
    created_at TEXT NOT NULL,
    UNIQUE (actor_id,operation,request_key)
) STRICT;
-- statement
CREATE TABLE audit_events (
    id TEXT PRIMARY KEY NOT NULL,
    actor_id TEXT NOT NULL REFERENCES users(id),
    operation TEXT NOT NULL,
    entity_type TEXT NOT NULL,
    entity_id TEXT NOT NULL,
    occurred_at TEXT NOT NULL,
    correlation_id TEXT NOT NULL,
    summary TEXT NOT NULL
) STRICT;
-- statement
CREATE INDEX ix_audit_actor_time ON audit_events(actor_id,occurred_at);
-- statement
CREATE INDEX ix_audit_entity ON audit_events(entity_type,entity_id,occurred_at);
-- statement
CREATE TRIGGER audit_no_update BEFORE UPDATE ON audit_events
BEGIN SELECT RAISE(ABORT,'Audit events are immutable'); END;
-- statement
CREATE TRIGGER audit_no_delete BEFORE DELETE ON audit_events
BEGIN SELECT RAISE(ABORT,'Audit events are retained'); END;
