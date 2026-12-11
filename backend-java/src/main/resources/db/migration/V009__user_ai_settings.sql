CREATE TABLE user_ai_settings(user_id TEXT PRIMARY KEY NOT NULL REFERENCES users(id),encrypted_key TEXT,revision INTEGER NOT NULL CHECK(revision>0),updated_at TEXT NOT NULL,last_success_at TEXT,last_status TEXT NOT NULL DEFAULT 'NOT_TESTED') STRICT;
-- statement
CREATE TABLE credential_key_metadata(id INTEGER PRIMARY KEY CHECK(id=1),fingerprint TEXT NOT NULL) STRICT;
-- statement
CREATE TABLE user_ai_connection_tests(id TEXT PRIMARY KEY NOT NULL,user_id TEXT NOT NULL REFERENCES users(id),credential_revision INTEGER NOT NULL,requested_at TEXT NOT NULL,status TEXT NOT NULL) STRICT;
-- statement
CREATE INDEX ix_ai_connection_user_time ON user_ai_connection_tests(user_id,requested_at);
-- statement
CREATE TRIGGER credential_master_no_update BEFORE UPDATE ON credential_key_metadata BEGIN SELECT RAISE(ABORT,'Restore the original master key; automatic rotation is prohibited'); END;
-- statement
CREATE TRIGGER credential_master_no_delete BEFORE DELETE ON credential_key_metadata BEGIN SELECT RAISE(ABORT,'Master key identity is retained'); END;
-- statement
CREATE TRIGGER personal_ai_no_delete BEFORE DELETE ON user_ai_settings BEGIN SELECT RAISE(ABORT,'Use an attributed credential removal'); END;
