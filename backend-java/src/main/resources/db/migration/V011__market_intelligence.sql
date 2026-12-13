CREATE TABLE users_v5 (
    id TEXT PRIMARY KEY NOT NULL,
    email TEXT NOT NULL COLLATE NOCASE UNIQUE,
    display_name TEXT NOT NULL CHECK (length(trim(display_name)) BETWEEN 1 AND 120),
    password_hash TEXT NOT NULL CHECK (length(password_hash) >= 20),
    role TEXT NOT NULL CHECK (role IN ('FARMER','TRADER','WAREHOUSE_STAFF','WAREHOUSE_MANAGER','SYSTEM_ADMIN','MARKET_REPRESENTATIVE')),
    status TEXT NOT NULL CHECK (status IN ('PENDING','ACTIVE','SUSPENDED')),
    created_at TEXT NOT NULL,
    authentication_version INTEGER NOT NULL DEFAULT 0 CHECK(authentication_version>=0),
    CHECK (length(email) BETWEEN 3 AND 254)
) STRICT;

-- statement
INSERT INTO users_v5 SELECT id,email,display_name,password_hash,role,status,created_at,authentication_version FROM users;
-- statement
DROP TABLE users;
-- statement
ALTER TABLE users_v5 RENAME TO users;
-- statement
CREATE TABLE observations_v5 (
 id TEXT PRIMARY KEY NOT NULL,product_id TEXT NOT NULL REFERENCES products(id),market_id TEXT NOT NULL REFERENCES market_locations(id),
 price_type TEXT NOT NULL CHECK(price_type IN ('WHOLESALE','RETAIL')),provenance TEXT NOT NULL CHECK(provenance IN ('ACTUAL','SIMULATED')),
 observed_on TEXT NOT NULL,price_micro_bdt INTEGER NOT NULL CHECK(price_micro_bdt BETWEEN 1 AND 1000000000000),
 unit TEXT NOT NULL CHECK(unit='KG'),source TEXT NOT NULL,source_reference TEXT NOT NULL,verified INTEGER NOT NULL CHECK(verified IN (0,1)),
 created_by TEXT NOT NULL REFERENCES users(id),created_at TEXT NOT NULL,status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK(status IN ('ACTIVE','RETRACTED')),
 retracted_by TEXT REFERENCES users(id),retracted_at TEXT,retraction_reason TEXT
) STRICT;

-- statement
INSERT INTO observations_v5 SELECT * FROM market_observations;
-- statement
DROP TABLE market_observations;
-- statement
ALTER TABLE observations_v5 RENAME TO market_observations;
-- statement
CREATE UNIQUE INDEX ux_active_market_observation ON market_observations(product_id,market_id,price_type,provenance,observed_on) WHERE status='ACTIVE';
-- statement
CREATE TRIGGER observation_retraction_only BEFORE UPDATE ON market_observations BEGIN
 SELECT CASE WHEN OLD.status!='ACTIVE' OR NEW.status!='RETRACTED' OR NEW.retracted_by IS NULL OR NEW.retracted_at IS NULL OR NEW.retraction_reason IS NULL
 OR NEW.id!=OLD.id OR NEW.product_id!=OLD.product_id OR NEW.market_id!=OLD.market_id OR NEW.price_type!=OLD.price_type OR NEW.provenance!=OLD.provenance
 OR NEW.observed_on!=OLD.observed_on OR NEW.price_micro_bdt!=OLD.price_micro_bdt OR NEW.unit!=OLD.unit OR NEW.source!=OLD.source OR NEW.source_reference!=OLD.source_reference
 OR NEW.verified!=OLD.verified OR NEW.created_by!=OLD.created_by OR NEW.created_at!=OLD.created_at THEN RAISE(ABORT,'Only attributed observation retraction is permitted') END;
END;

-- statement
CREATE TRIGGER market_observations_no_delete BEFORE DELETE ON market_observations BEGIN SELECT RAISE(ABORT,'Retained market history');END;
-- statement
CREATE TABLE catalog_localizations(kind TEXT NOT NULL,record_id TEXT NOT NULL,name_en TEXT NOT NULL,name_bn TEXT,region_en TEXT,region_bn TEXT,active INTEGER NOT NULL DEFAULT 1 CHECK(active IN(0,1)),PRIMARY KEY(kind,record_id));
-- statement
CREATE TABLE market_assignments(representative_id TEXT NOT NULL REFERENCES users(id),market_id TEXT NOT NULL REFERENCES market_locations(id),assigned_by TEXT NOT NULL REFERENCES users(id),assigned_at TEXT NOT NULL,active INTEGER NOT NULL CHECK(active IN(0,1)),PRIMARY KEY(representative_id,market_id));
-- statement
CREATE TABLE market_reports(id TEXT PRIMARY KEY,market_id TEXT NOT NULL REFERENCES market_locations(id),product_id TEXT NOT NULL REFERENCES products(id),price_type TEXT NOT NULL CHECK(price_type IN('WHOLESALE','RETAIL')),observed_on TEXT NOT NULL,price_micro INTEGER CHECK(price_micro>0),availability TEXT NOT NULL CHECK(availability IN('AVAILABLE','UNAVAILABLE')),source_note TEXT NOT NULL,submitted_by TEXT NOT NULL REFERENCES users(id),submitted_at TEXT NOT NULL,state TEXT NOT NULL CHECK(state IN('DRAFT','PUBLISHED','CONFLICT','SUPERSEDED','REJECTED')),verification TEXT NOT NULL CHECK(verification IN('UNREVIEWED','VERIFIED','REJECTED')),demo_environment INTEGER NOT NULL CHECK(demo_environment IN(0,1)),observation_id TEXT REFERENCES market_observations(id),corrects TEXT REFERENCES market_observations(id),reason TEXT NOT NULL,reviewed_by TEXT REFERENCES users(id),reviewed_at TEXT);
-- statement
CREATE INDEX ix_report_market_day ON market_reports(market_id,observed_on,state);
-- statement
CREATE TABLE market_report_events(id TEXT PRIMARY KEY,record_id TEXT NOT NULL,actor_id TEXT NOT NULL REFERENCES users(id),action TEXT NOT NULL,at TEXT NOT NULL,details TEXT NOT NULL);
-- statement
CREATE TRIGGER market_report_events_no_update BEFORE UPDATE ON market_report_events BEGIN SELECT RAISE(ABORT,'Retained reporting audit');END;
-- statement
CREATE TRIGGER market_report_events_no_delete BEFORE DELETE ON market_report_events BEGIN SELECT RAISE(ABORT,'Retained reporting audit');END;
-- statement
CREATE TABLE market_reporting_receipts(actor_id TEXT REFERENCES users(id),request_key TEXT NOT NULL,fingerprint TEXT NOT NULL,result_json TEXT NOT NULL,PRIMARY KEY(actor_id,request_key));
-- statement
CREATE TABLE market_seed_members(kind TEXT NOT NULL,record_id TEXT NOT NULL,code TEXT NOT NULL,PRIMARY KEY(kind,record_id),UNIQUE(kind,code));
-- statement
CREATE TABLE market_seed_versions(version INTEGER PRIMARY KEY,completed_at TEXT NOT NULL,start_on TEXT NOT NULL,end_on TEXT NOT NULL,observation_count INTEGER NOT NULL);
-- statement
CREATE INDEX ix_market_series_latest ON market_observations(market_id,product_id,price_type,provenance,status,observed_on DESC);

-- statement
CREATE TRIGGER market_report_value_retained BEFORE UPDATE ON market_reports WHEN OLD.state!='DRAFT' AND (NEW.price_micro IS NOT OLD.price_micro OR NEW.market_id IS NOT OLD.market_id OR NEW.product_id IS NOT OLD.product_id OR NEW.price_type IS NOT OLD.price_type OR NEW.observed_on IS NOT OLD.observed_on OR NEW.submitted_by IS NOT OLD.submitted_by OR NEW.submitted_at IS NOT OLD.submitted_at OR NEW.source_note IS NOT OLD.source_note OR NEW.availability IS NOT OLD.availability OR NEW.demo_environment IS NOT OLD.demo_environment OR NEW.corrects IS NOT OLD.corrects) BEGIN SELECT RAISE(ABORT,'Published reporting value retained');END;
