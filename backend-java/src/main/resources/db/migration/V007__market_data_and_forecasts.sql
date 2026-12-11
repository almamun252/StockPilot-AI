-- Market observations are manually attested, never fabricated or automatically scraped.
CREATE TABLE market_locations (
 id TEXT PRIMARY KEY NOT NULL,name TEXT NOT NULL,location TEXT NOT NULL,district TEXT NOT NULL,
 created_by TEXT NOT NULL REFERENCES users(id),created_at TEXT NOT NULL,UNIQUE(name,location,district)
) STRICT;
-- statement
CREATE TABLE market_observations (
 id TEXT PRIMARY KEY NOT NULL,product_id TEXT NOT NULL REFERENCES products(id),market_id TEXT NOT NULL REFERENCES market_locations(id),
 price_type TEXT NOT NULL CHECK(price_type IN ('WHOLESALE','RETAIL')),provenance TEXT NOT NULL CHECK(provenance IN ('ACTUAL','SIMULATED')),
 observed_on TEXT NOT NULL,price_micro_bdt INTEGER NOT NULL CHECK(price_micro_bdt BETWEEN 1 AND 1000000000000),
 unit TEXT NOT NULL CHECK(unit='KG'),source TEXT NOT NULL,source_reference TEXT NOT NULL,verified INTEGER NOT NULL CHECK(verified IN (0,1)),
 created_by TEXT NOT NULL REFERENCES users(id),created_at TEXT NOT NULL,status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK(status IN ('ACTIVE','RETRACTED')),
 retracted_by TEXT REFERENCES users(id),retracted_at TEXT,retraction_reason TEXT,
 CHECK(provenance!='ACTUAL' OR verified=1)
) STRICT;
-- statement
CREATE UNIQUE INDEX ux_active_market_observation ON market_observations(product_id,market_id,price_type,provenance,observed_on) WHERE status='ACTIVE';
-- statement
CREATE TABLE market_imports(id TEXT PRIMARY KEY NOT NULL,created_by TEXT NOT NULL REFERENCES users(id),created_at TEXT NOT NULL,content_sha256 TEXT NOT NULL,accepted INTEGER NOT NULL,rejected INTEGER NOT NULL) STRICT;
-- statement
CREATE TABLE market_import_errors(import_id TEXT NOT NULL REFERENCES market_imports(id),row_number INTEGER NOT NULL,reason TEXT NOT NULL,PRIMARY KEY(import_id,row_number)) STRICT;
-- statement
CREATE TABLE market_forecasts (
 id TEXT PRIMARY KEY NOT NULL,product_id TEXT NOT NULL REFERENCES products(id),market_id TEXT NOT NULL REFERENCES market_locations(id),
 price_type TEXT NOT NULL CHECK(price_type IN ('WHOLESALE','RETAIL')),provenance TEXT NOT NULL CHECK(provenance IN ('ACTUAL','SIMULATED')),
 generated_at TEXT NOT NULL,cutoff_on TEXT NOT NULL,target_on TEXT NOT NULL,price_micro_bdt INTEGER NOT NULL CHECK(price_micro_bdt BETWEEN 1 AND 1000000000000),
 algorithm TEXT NOT NULL CHECK(algorithm IN ('SIMPLE_MOVING_AVERAGE','WEIGHTED_MOVING_AVERAGE','LINEAR_REGRESSION')),
 window_days INTEGER NOT NULL CHECK(window_days BETWEEN 3 AND 365),horizon_days INTEGER NOT NULL CHECK(horizon_days IN (7,14,30)),
 maximum_ratio TEXT NOT NULL,created_by TEXT NOT NULL REFERENCES users(id),evaluation_status TEXT NOT NULL CHECK(evaluation_status='NOT_EVALUATED'),
 CHECK(target_on>cutoff_on)
) STRICT;
-- statement
CREATE TABLE market_forecast_inputs(forecast_id TEXT NOT NULL REFERENCES market_forecasts(id),observation_id TEXT NOT NULL REFERENCES market_observations(id),PRIMARY KEY(forecast_id,observation_id)) STRICT;
-- statement
CREATE INDEX ix_market_forecasts_series ON market_forecasts(product_id,market_id,price_type,provenance,generated_at);
-- statement
CREATE TRIGGER observation_retraction_only BEFORE UPDATE ON market_observations BEGIN
 SELECT CASE WHEN OLD.status!='ACTIVE' OR NEW.status!='RETRACTED' OR NEW.retracted_by IS NULL OR NEW.retracted_at IS NULL OR NEW.retraction_reason IS NULL
 OR NEW.id!=OLD.id OR NEW.product_id!=OLD.product_id OR NEW.market_id!=OLD.market_id OR NEW.price_type!=OLD.price_type OR NEW.provenance!=OLD.provenance
 OR NEW.observed_on!=OLD.observed_on OR NEW.price_micro_bdt!=OLD.price_micro_bdt OR NEW.unit!=OLD.unit OR NEW.source!=OLD.source OR NEW.source_reference!=OLD.source_reference
 OR NEW.verified!=OLD.verified OR NEW.created_by!=OLD.created_by OR NEW.created_at!=OLD.created_at THEN RAISE(ABORT,'Only attributed observation retraction is permitted') END;
END;
-- statement
CREATE TRIGGER market_input_series_guard BEFORE INSERT ON market_forecast_inputs BEGIN
 SELECT CASE WHEN NOT EXISTS(SELECT 1 FROM market_forecasts f JOIN market_observations o ON o.id=NEW.observation_id WHERE f.id=NEW.forecast_id AND o.product_id=f.product_id AND o.market_id=f.market_id AND o.price_type=f.price_type AND o.provenance=f.provenance AND o.observed_on<=f.cutoff_on AND o.status='ACTIVE')
 THEN RAISE(ABORT,'Forecast input series mismatch') END;
END;
-- statement
CREATE TRIGGER market_locations_no_delete BEFORE DELETE ON market_locations BEGIN SELECT RAISE(ABORT,'Retained market history'); END;
-- statement
CREATE TRIGGER market_observations_no_delete BEFORE DELETE ON market_observations BEGIN SELECT RAISE(ABORT,'Retained market history'); END;
-- statement
CREATE TRIGGER market_imports_no_delete BEFORE DELETE ON market_imports BEGIN SELECT RAISE(ABORT,'Retained market history'); END;
-- statement
CREATE TRIGGER market_import_errors_no_delete BEFORE DELETE ON market_import_errors BEGIN SELECT RAISE(ABORT,'Retained market history'); END;
-- statement
CREATE TRIGGER market_forecasts_no_delete BEFORE DELETE ON market_forecasts BEGIN SELECT RAISE(ABORT,'Retained market history'); END;
-- statement
CREATE TRIGGER market_forecast_inputs_no_delete BEFORE DELETE ON market_forecast_inputs BEGIN SELECT RAISE(ABORT,'Retained market history'); END;
-- statement
CREATE TRIGGER market_locations_no_update BEFORE UPDATE ON market_locations BEGIN SELECT RAISE(ABORT,'Immutable market history'); END;
-- statement
CREATE TRIGGER market_imports_no_update BEFORE UPDATE ON market_imports BEGIN SELECT RAISE(ABORT,'Immutable market history'); END;
-- statement
CREATE TRIGGER market_import_errors_no_update BEFORE UPDATE ON market_import_errors BEGIN SELECT RAISE(ABORT,'Immutable market history'); END;
-- statement
CREATE TRIGGER market_forecasts_no_update BEFORE UPDATE ON market_forecasts BEGIN SELECT RAISE(ABORT,'Immutable market history'); END;
-- statement
CREATE TRIGGER market_forecast_inputs_no_update BEFORE UPDATE ON market_forecast_inputs BEGIN SELECT RAISE(ABORT,'Immutable market history'); END;
