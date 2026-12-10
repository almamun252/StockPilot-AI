-- A persistent session revision prevents stale sessions after password/status changes.
ALTER TABLE users ADD COLUMN authentication_version INTEGER NOT NULL DEFAULT 0 CHECK (authentication_version >= 0);
