CREATE TABLE users_v6 (
    id TEXT PRIMARY KEY NOT NULL,
    email TEXT NOT NULL COLLATE NOCASE UNIQUE,
    display_name TEXT NOT NULL CHECK (length(trim(display_name)) BETWEEN 1 AND 120),
    password_hash TEXT NOT NULL CHECK (length(password_hash) >= 20),
    role TEXT NOT NULL CHECK (role IN ('FARMER','TRADER','WAREHOUSE_STAFF','WAREHOUSE_MANAGER','SYSTEM_ADMIN','MARKET_REPRESENTATIVE','MARKET_ADMIN')),
    status TEXT NOT NULL CHECK (status IN ('PENDING','ACTIVE','SUSPENDED')),
    created_at TEXT NOT NULL,
    authentication_version INTEGER NOT NULL DEFAULT 0 CHECK(authentication_version>=0),
    CHECK (length(email) BETWEEN 3 AND 254)
) STRICT;

-- statement
INSERT INTO users_v6 SELECT id,email,display_name,password_hash,role,status,created_at,authentication_version FROM users;
-- statement
DROP TABLE users;
-- statement
ALTER TABLE users_v6 RENAME TO users;
-- statement
CREATE TABLE local_maintenance_runs(version INTEGER PRIMARY KEY,applied_at TEXT NOT NULL,backup_path TEXT NOT NULL,removed_json TEXT NOT NULL,retained_json TEXT NOT NULL,operation_origin TEXT NOT NULL);
-- statement
CREATE TABLE demo_seed_policy(id INTEGER PRIMARY KEY CHECK(id=1),policy TEXT NOT NULL);
