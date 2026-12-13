CREATE TABLE catalog_localizations(kind TEXT NOT NULL,record_id TEXT NOT NULL,name_en TEXT NOT NULL,name_bn TEXT,region_en TEXT,region_bn TEXT,active INTEGER NOT NULL DEFAULT 1 CHECK(active IN(0,1)),PRIMARY KEY(kind,record_id));
-- statement
CREATE TABLE market_assignments(representative_id TEXT NOT NULL REFERENCES users(id),market_id TEXT NOT NULL REFERENCES entities(id),assigned_by TEXT NOT NULL REFERENCES users(id),assigned_at TEXT NOT NULL,active INTEGER NOT NULL CHECK(active IN(0,1)),PRIMARY KEY(representative_id,market_id));
-- statement
CREATE TABLE market_reports(id TEXT PRIMARY KEY,market_id TEXT NOT NULL REFERENCES entities(id),product_id TEXT NOT NULL REFERENCES entities(id),price_type TEXT NOT NULL CHECK(price_type IN('WHOLESALE','RETAIL')),observed_on TEXT NOT NULL,price_micro INTEGER CHECK(price_micro>0),availability TEXT NOT NULL CHECK(availability IN('AVAILABLE','UNAVAILABLE')),source_note TEXT NOT NULL,submitted_by TEXT NOT NULL REFERENCES users(id),submitted_at TEXT NOT NULL,state TEXT NOT NULL CHECK(state IN('DRAFT','PUBLISHED','CONFLICT','SUPERSEDED','REJECTED')),verification TEXT NOT NULL CHECK(verification IN('UNREVIEWED','VERIFIED','REJECTED')),demo_environment INTEGER NOT NULL CHECK(demo_environment IN(0,1)),observation_id TEXT REFERENCES market_observations(id),corrects TEXT REFERENCES market_observations(id),reason TEXT NOT NULL,reviewed_by TEXT REFERENCES users(id),reviewed_at TEXT);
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
