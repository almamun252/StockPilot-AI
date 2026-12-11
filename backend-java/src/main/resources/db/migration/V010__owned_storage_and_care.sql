-- V3 incremental extension: existing account, warehouse and release records are untouched.
CREATE TABLE warehouse_ownership(warehouse_id TEXT PRIMARY KEY REFERENCES warehouses(id),owner_id TEXT NOT NULL REFERENCES users(id),granted_by TEXT NOT NULL REFERENCES users(id),granted_at TEXT NOT NULL) STRICT;
-- statement
CREATE TABLE personal_locations(id TEXT PRIMARY KEY,owner_id TEXT NOT NULL REFERENCES users(id),name TEXT NOT NULL,storage_type TEXT NOT NULL,description TEXT,environment TEXT NOT NULL,capacity_grams INTEGER CHECK(capacity_grams IS NULL OR capacity_grams>0),temperature_centi INTEGER,humidity_centi INTEGER CHECK(humidity_centi IS NULL OR humidity_centi BETWEEN 0 AND 10000),ventilation TEXT NOT NULL,daily_paisa INTEGER CHECK(daily_paisa IS NULL OR daily_paisa>=0),active INTEGER NOT NULL CHECK(active IN(0,1)),version INTEGER NOT NULL DEFAULT 0) STRICT;
-- statement
CREATE TABLE owned_inventory(id TEXT PRIMARY KEY,owner_id TEXT NOT NULL REFERENCES users(id),product_id TEXT NOT NULL REFERENCES products(id),location_id TEXT REFERENCES personal_locations(id),unit_id TEXT REFERENCES storage_units(id),origin TEXT NOT NULL CHECK(origin IN('OWN_HARVEST','PURCHASED','OTHER')),variety TEXT,origin_on TEXT,stored_on TEXT NOT NULL,packaging TEXT,original_grams INTEGER NOT NULL CHECK(original_grams>0),remaining_grams INTEGER NOT NULL CHECK(remaining_grams BETWEEN 0 AND original_grams),acquisition_paisa INTEGER CHECK(acquisition_paisa IS NULL OR acquisition_paisa>=0),remaining_cost_paisa INTEGER NOT NULL CHECK(remaining_cost_paisa>=0),costs_complete INTEGER NOT NULL CHECK(costs_complete IN(0,1)),created_at TEXT NOT NULL,version INTEGER NOT NULL DEFAULT 0,CHECK((location_id IS NULL)!=(unit_id IS NULL))) STRICT;
-- statement
CREATE TABLE owned_conditions(id TEXT PRIMARY KEY,stock_id TEXT NOT NULL REFERENCES owned_inventory(id),actor_id TEXT NOT NULL REFERENCES users(id),condition TEXT NOT NULL,notes TEXT,temperature_centi INTEGER,humidity_centi INTEGER CHECK(humidity_centi IS NULL OR humidity_centi BETWEEN 0 AND 10000),observed_at TEXT NOT NULL,review_on TEXT) STRICT;
-- statement
CREATE TABLE owned_expenses(id TEXT PRIMARY KEY,stock_id TEXT NOT NULL REFERENCES owned_inventory(id),actor_id TEXT NOT NULL REFERENCES users(id),category TEXT NOT NULL,amount_paisa INTEGER NOT NULL CHECK(amount_paisa>=0),paid INTEGER NOT NULL CHECK(paid IN(0,1)),spent_on TEXT NOT NULL,description TEXT,created_at TEXT NOT NULL) STRICT;
-- statement
CREATE TABLE owned_sales(id TEXT PRIMARY KEY,stock_id TEXT NOT NULL REFERENCES owned_inventory(id),actor_id TEXT NOT NULL REFERENCES users(id),quantity_grams INTEGER NOT NULL CHECK(quantity_grams>0),price_micro INTEGER NOT NULL CHECK(price_micro>=0),revenue_paisa INTEGER NOT NULL CHECK(revenue_paisa>=0),allocated_cost_paisa INTEGER NOT NULL CHECK(allocated_cost_paisa>=0),selling_cost_paisa INTEGER CHECK(selling_cost_paisa IS NULL OR selling_cost_paisa>=0),profit_paisa INTEGER,buyer TEXT,sold_on TEXT NOT NULL,created_at TEXT NOT NULL) STRICT;
-- statement
CREATE TABLE owned_movements(id TEXT PRIMARY KEY,stock_id TEXT NOT NULL REFERENCES owned_inventory(id),actor_id TEXT NOT NULL REFERENCES users(id),kind TEXT NOT NULL CHECK(kind IN('REGISTER','SALE')),quantity_grams INTEGER NOT NULL CHECK(quantity_grams>0),sale_id TEXT UNIQUE REFERENCES owned_sales(id),created_at TEXT NOT NULL,CHECK((kind='REGISTER' AND sale_id IS NULL) OR (kind='SALE' AND sale_id IS NOT NULL))) STRICT;
-- statement
CREATE TABLE warehouse_expenses(id TEXT PRIMARY KEY,warehouse_id TEXT NOT NULL REFERENCES warehouses(id),actor_id TEXT NOT NULL REFERENCES users(id),category TEXT NOT NULL,amount_paisa INTEGER NOT NULL CHECK(amount_paisa>=0),spent_on TEXT NOT NULL,description TEXT,created_at TEXT NOT NULL) STRICT;
-- statement
CREATE TABLE v3_projections(id TEXT PRIMARY KEY,owner_id TEXT NOT NULL REFERENCES users(id),stock_id TEXT REFERENCES owned_inventory(id),kind TEXT NOT NULL,context_json TEXT NOT NULL,result_json TEXT NOT NULL,created_at TEXT NOT NULL) STRICT;
-- statement
CREATE TABLE v3_ai_jobs(id TEXT PRIMARY KEY,actor_id TEXT NOT NULL REFERENCES users(id),subject_type TEXT NOT NULL,subject_id TEXT NOT NULL,purpose TEXT NOT NULL,language TEXT NOT NULL CHECK(language IN('en','bn')),fingerprint TEXT NOT NULL,context_json TEXT NOT NULL,status TEXT NOT NULL,reserved_attempts INTEGER NOT NULL CHECK(reserved_attempts>=0),reserved_tokens INTEGER NOT NULL CHECK(reserved_tokens>=0),created_at TEXT NOT NULL,expires_at TEXT NOT NULL,result_json TEXT) STRICT;
-- statement
CREATE UNIQUE INDEX v3_pending_guidance ON v3_ai_jobs(actor_id,fingerprint) WHERE status='PENDING';
-- statement
CREATE TABLE v3_notifications(id TEXT PRIMARY KEY,owner_id TEXT NOT NULL REFERENCES users(id),subject_id TEXT NOT NULL,kind TEXT NOT NULL,message TEXT NOT NULL,created_at TEXT NOT NULL,UNIQUE(owner_id,subject_id,kind)) STRICT;
-- statement
CREATE INDEX owned_unit_occupancy ON owned_inventory(unit_id,remaining_grams);
-- statement
CREATE INDEX owned_owner ON owned_inventory(owner_id,created_at);
-- statement
CREATE INDEX v3_guidance_history ON v3_ai_jobs(actor_id,subject_type,subject_id,created_at);
-- statement
CREATE TRIGGER owned_conditions_no_update BEFORE UPDATE ON owned_conditions BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER owned_conditions_no_delete BEFORE DELETE ON owned_conditions BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER owned_expenses_no_update BEFORE UPDATE ON owned_expenses BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER owned_expenses_no_delete BEFORE DELETE ON owned_expenses BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER owned_sales_no_update BEFORE UPDATE ON owned_sales BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER owned_sales_no_delete BEFORE DELETE ON owned_sales BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER owned_movements_no_update BEFORE UPDATE ON owned_movements BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER owned_movements_no_delete BEFORE DELETE ON owned_movements BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER warehouse_expenses_no_update BEFORE UPDATE ON warehouse_expenses BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER warehouse_expenses_no_delete BEFORE DELETE ON warehouse_expenses BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER v3_projections_no_update BEFORE UPDATE ON v3_projections BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
-- statement
CREATE TRIGGER v3_projections_no_delete BEFORE DELETE ON v3_projections BEGIN SELECT RAISE(ABORT,'Immutable V3 history'); END;
