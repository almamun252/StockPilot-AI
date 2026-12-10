-- StockPilot AI Phase 02 DESIGN DRAFT. Not a deployed migration; no seed records.
-- SQLite 3.37+ for STRICT tables. Java must enforce cross-row business rules.
PRAGMA foreign_keys = ON;
BEGIN;

CREATE TABLE users (
    id TEXT PRIMARY KEY NOT NULL,
    email TEXT NOT NULL COLLATE NOCASE UNIQUE,
    display_name TEXT NOT NULL CHECK (length(trim(display_name)) BETWEEN 1 AND 120),
    password_hash TEXT NOT NULL CHECK (length(password_hash) >= 20),
    authentication_version INTEGER NOT NULL DEFAULT 0 CHECK (authentication_version >= 0),
    role TEXT NOT NULL CHECK (role IN ('FARMER','TRADER','WAREHOUSE_STAFF','WAREHOUSE_MANAGER','SYSTEM_ADMIN')),
    status TEXT NOT NULL CHECK (status IN ('PENDING','ACTIVE','SUSPENDED')),
    created_at TEXT NOT NULL,
    CHECK (length(email) BETWEEN 3 AND 254)
) STRICT;

CREATE TABLE customer_profiles (
    user_id TEXT PRIMARY KEY NOT NULL REFERENCES users(id),
    phone TEXT NOT NULL,
    address TEXT NOT NULL
) STRICT;

CREATE TABLE warehouses (
    id TEXT PRIMARY KEY NOT NULL,
    operator_id TEXT NOT NULL REFERENCES users(id),
    name TEXT NOT NULL,
    location TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1))
) STRICT;

CREATE TABLE warehouse_assignments (
    warehouse_id TEXT NOT NULL REFERENCES warehouses(id),
    user_id TEXT NOT NULL REFERENCES users(id),
    PRIMARY KEY (warehouse_id,user_id)
) STRICT;

CREATE TABLE storage_units (
    id TEXT PRIMARY KEY NOT NULL,
    warehouse_id TEXT REFERENCES warehouses(id),
    code TEXT NOT NULL UNIQUE,
    storage_type TEXT NOT NULL CHECK (storage_type IN ('GENERAL','COLD','REFRIGERATED','VENTILATED')),
    min_temperature_centi_c INTEGER NOT NULL DEFAULT 0,
    max_temperature_centi_c INTEGER NOT NULL DEFAULT 0 CHECK (min_temperature_centi_c<=max_temperature_centi_c),
    has_airflow INTEGER NOT NULL DEFAULT 0 CHECK (has_airflow IN (0,1)),
    capacity_grams INTEGER NOT NULL CHECK (capacity_grams BETWEEN 1 AND 1000000000000),
    active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1))
) STRICT;

CREATE TABLE product_categories (
    id TEXT PRIMARY KEY NOT NULL,
    name TEXT NOT NULL UNIQUE,
    active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1)),
    description TEXT NOT NULL DEFAULT ''
) STRICT;

CREATE TABLE products (
    id TEXT PRIMARY KEY NOT NULL,
    category_id TEXT NOT NULL REFERENCES product_categories(id),
    name TEXT NOT NULL,
    active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1)),
    description TEXT NOT NULL DEFAULT '',
    measurement_unit TEXT NOT NULL DEFAULT 'KG' CHECK (measurement_unit='KG'),
    shelf_life_days INTEGER NOT NULL CHECK (shelf_life_days > 0),
    min_temperature_centi_c INTEGER NOT NULL,
    max_temperature_centi_c INTEGER NOT NULL,
    requires_airflow INTEGER NOT NULL CHECK (requires_airflow IN (0,1)),
    CHECK (min_temperature_centi_c <= max_temperature_centi_c),
    UNIQUE (category_id,name)
) STRICT;

CREATE TABLE product_storage_types (
    product_id TEXT NOT NULL REFERENCES products(id),
    storage_type TEXT NOT NULL CHECK (storage_type IN ('GENERAL','COLD','REFRIGERATED','VENTILATED')),
    PRIMARY KEY (product_id,storage_type)
) STRICT;

CREATE TABLE storage_rates (
    id TEXT PRIMARY KEY NOT NULL,
    storage_unit_id TEXT NOT NULL REFERENCES storage_units(id),
    effective_from TEXT NOT NULL,
    period TEXT NOT NULL CHECK (period IN ('DAILY','MONTHLY_30_DAY')),
    base_micros_per_kg INTEGER NOT NULL CHECK (base_micros_per_kg BETWEEN 0 AND 1000000000000),
    energy_micros_per_kg INTEGER NOT NULL CHECK (energy_micros_per_kg BETWEEN 0 AND 1000000000000),
    ventilation_micros_per_kg INTEGER NOT NULL CHECK (ventilation_micros_per_kg BETWEEN 0 AND 1000000000000),
    currency TEXT NOT NULL DEFAULT 'BDT' CHECK (currency = 'BDT'),
    UNIQUE (storage_unit_id,effective_from)
) STRICT;

CREATE TABLE storage_requests (
    id TEXT PRIMARY KEY NOT NULL,
    owner_id TEXT NOT NULL REFERENCES customer_profiles(user_id),
    warehouse_id TEXT NOT NULL REFERENCES warehouses(id),
    product_id TEXT NOT NULL REFERENCES products(id),
    requested_grams INTEGER NOT NULL CHECK (requested_grams BETWEEN 1 AND 1000000000000),
    harvest_on TEXT,
    own_produce INTEGER CHECK (own_produce IN (0,1)),
    supplier_lot_reference TEXT,
    status TEXT NOT NULL CHECK (status IN ('SUBMITTED','APPROVED','REJECTED','DEPOSITED','CANCELLED')),
    submitted_at TEXT NOT NULL,
    decided_by TEXT REFERENCES users(id),
    decision_reason TEXT, notes TEXT NOT NULL DEFAULT '', preferred_storage_type TEXT CHECK (preferred_storage_type IN ('GENERAL','COLD','REFRIGERATED','VENTILATED')), estimated_cost_paisa INTEGER CHECK (estimated_cost_paisa BETWEEN 0 AND 100000000000000), intended_storage_days INTEGER CHECK (intended_storage_days BETWEEN 1 AND 3650), decided_at TEXT, approval_inspection_id TEXT REFERENCES intake_inspections(id),
    UNIQUE (id,owner_id,product_id)
) STRICT;

CREATE TABLE storage_request_events (
 id TEXT PRIMARY KEY NOT NULL, request_id TEXT NOT NULL REFERENCES storage_requests(id),
 from_status TEXT, to_status TEXT NOT NULL CHECK (to_status IN ('SUBMITTED','APPROVED','REJECTED','DEPOSITED','CANCELLED')),
 actor_id TEXT NOT NULL REFERENCES users(id), occurred_at TEXT NOT NULL, reason TEXT NOT NULL,
 sequence_number INTEGER NOT NULL, UNIQUE(request_id,sequence_number)
) STRICT;

CREATE TABLE intake_inspections (
    id TEXT PRIMARY KEY NOT NULL,
    request_id TEXT NOT NULL REFERENCES storage_requests(id),
    inspector_id TEXT NOT NULL REFERENCES users(id),
    inspected_at TEXT NOT NULL,
    accepted INTEGER NOT NULL CHECK (accepted IN (0,1)),
    temperature_centi_c INTEGER NOT NULL,
    condition TEXT NOT NULL CHECK (condition IN ('GOOD','AT_RISK','SPOILED')),
    notes TEXT NOT NULL
, received_grams INTEGER NOT NULL CHECK (received_grams BETWEEN 1 AND 1000000000000), inspector_role TEXT NOT NULL CHECK (inspector_role IN ('WAREHOUSE_STAFF','WAREHOUSE_MANAGER')), sequence_number INTEGER NOT NULL, stage TEXT NOT NULL CHECK (stage IN ('INTAKE','RECEIPT'))) STRICT;

CREATE TABLE stock_deposits (
    id TEXT PRIMARY KEY NOT NULL,
    request_id TEXT NOT NULL UNIQUE REFERENCES storage_requests(id),
    accepted_grams INTEGER NOT NULL CHECK (accepted_grams BETWEEN 1 AND 1000000000000),
    initial_cost_paisa INTEGER NOT NULL CHECK (initial_cost_paisa BETWEEN 0 AND 100000000000000),
    received_by TEXT NOT NULL REFERENCES users(id),
    deposited_at TEXT NOT NULL
, inspection_id TEXT NOT NULL REFERENCES intake_inspections(id)) STRICT;

CREATE TABLE storage_batches (
    id TEXT PRIMARY KEY NOT NULL,
    deposit_id TEXT NOT NULL UNIQUE REFERENCES stock_deposits(id),
    storage_unit_id TEXT NOT NULL REFERENCES storage_units(id),
    rate_id TEXT NOT NULL REFERENCES storage_rates(id),
    expires_on TEXT NOT NULL,
    remaining_grams INTEGER NOT NULL CHECK (remaining_grams BETWEEN 0 AND 1000000000000),
    billed_until TEXT NOT NULL,
    version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0)
) STRICT;

CREATE TABLE quality_inspections (
    id TEXT PRIMARY KEY NOT NULL,
    batch_id TEXT NOT NULL REFERENCES storage_batches(id),
    inspector_id TEXT NOT NULL REFERENCES users(id),
    inspected_at TEXT NOT NULL,
    temperature_centi_c INTEGER NOT NULL,
    condition TEXT NOT NULL CHECK (condition IN ('GOOD','AT_RISK','SPOILED')),
    remaining_shelf_days INTEGER NOT NULL CHECK (remaining_shelf_days >= 0),
    notes TEXT NOT NULL
) STRICT;

CREATE TABLE withdrawal_requests (
    id TEXT PRIMARY KEY NOT NULL,
    batch_id TEXT NOT NULL REFERENCES storage_batches(id),
    requested_by TEXT NOT NULL REFERENCES users(id),
    quantity_grams INTEGER NOT NULL CHECK (quantity_grams BETWEEN 1 AND 1000000000000),
    status TEXT NOT NULL CHECK (status IN ('SUBMITTED','APPROVED','REJECTED','EXECUTED','CANCELLED')),
    requested_at TEXT NOT NULL,
    approved_by TEXT REFERENCES users(id),
    decision_reason TEXT,
    UNIQUE (id,batch_id,quantity_grams)
) STRICT;

CREATE TABLE stock_releases (
    id TEXT PRIMARY KEY NOT NULL,
    withdrawal_id TEXT NOT NULL UNIQUE,
    batch_id TEXT NOT NULL,
    quantity_grams INTEGER NOT NULL CHECK (quantity_grams BETWEEN 1 AND 1000000000000),
    released_by TEXT NOT NULL REFERENCES users(id),
    released_at TEXT NOT NULL,
    FOREIGN KEY (withdrawal_id,batch_id,quantity_grams)
        REFERENCES withdrawal_requests(id,batch_id,quantity_grams),
    UNIQUE (id,batch_id,quantity_grams)
) STRICT;

CREATE TABLE stock_movements (
    id TEXT PRIMARY KEY NOT NULL,
    batch_id TEXT NOT NULL REFERENCES storage_batches(id),
    kind TEXT NOT NULL CHECK (kind IN ('DEPOSIT','RELEASE')),
    deposit_id TEXT UNIQUE REFERENCES stock_deposits(id),
    release_id TEXT UNIQUE,
    quantity_grams INTEGER NOT NULL CHECK (quantity_grams BETWEEN 1 AND 1000000000000),
    occurred_at TEXT NOT NULL,
    FOREIGN KEY (release_id,batch_id,quantity_grams) REFERENCES stock_releases(id,batch_id,quantity_grams),
    CHECK ((kind='DEPOSIT' AND deposit_id IS NOT NULL AND release_id IS NULL)
        OR (kind='RELEASE' AND release_id IS NOT NULL AND deposit_id IS NULL))
) STRICT;

CREATE TABLE invoices (
    id TEXT PRIMARY KEY NOT NULL,
    owner_id TEXT NOT NULL REFERENCES customer_profiles(user_id),
    warehouse_id TEXT NOT NULL REFERENCES warehouses(id),
    status TEXT NOT NULL CHECK (status IN ('DRAFT','ISSUED','VOID')),
    currency TEXT NOT NULL DEFAULT 'BDT' CHECK (currency='BDT'),
    issued_at TEXT,
    due_on TEXT,
    created_at TEXT NOT NULL,
    CHECK (status!='ISSUED' OR issued_at IS NOT NULL)
) STRICT;

CREATE TABLE storage_charges (
    id TEXT PRIMARY KEY NOT NULL,
    batch_id TEXT NOT NULL REFERENCES storage_batches(id),
    starts_at TEXT NOT NULL,
    ends_at TEXT NOT NULL,
    quantity_grams INTEGER NOT NULL CHECK (quantity_grams BETWEEN 1 AND 1000000000000),
    amount_paisa INTEGER NOT NULL CHECK (amount_paisa BETWEEN 0 AND 100000000000000),
    CHECK (ends_at > starts_at),
    UNIQUE (batch_id,starts_at,ends_at)
) STRICT;

CREATE TABLE invoice_items (
    id TEXT PRIMARY KEY NOT NULL,
    invoice_id TEXT NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    charge_id TEXT UNIQUE REFERENCES storage_charges(id),
    batch_id TEXT REFERENCES storage_batches(id),
    description TEXT NOT NULL,
    amount_paisa INTEGER NOT NULL CHECK (amount_paisa BETWEEN 0 AND 100000000000000),
    kind TEXT NOT NULL CHECK (kind IN ('STORAGE','HANDLING')),
    CHECK ((kind='STORAGE' AND charge_id IS NOT NULL AND batch_id IS NOT NULL)
        OR (kind='HANDLING' AND charge_id IS NULL))
) STRICT;

CREATE TABLE invoice_payments (
    id TEXT PRIMARY KEY NOT NULL,
    invoice_id TEXT NOT NULL REFERENCES invoices(id),
    amount_paisa INTEGER NOT NULL CHECK (amount_paisa BETWEEN 1 AND 100000000000000),
    received_by TEXT NOT NULL REFERENCES users(id),
    receipt_reference TEXT NOT NULL UNIQUE,
    paid_at TEXT NOT NULL
) STRICT;

CREATE TABLE sale_intents (
    id TEXT PRIMARY KEY NOT NULL,
    withdrawal_id TEXT NOT NULL UNIQUE REFERENCES withdrawal_requests(id),
    submitted_by TEXT NOT NULL REFERENCES customer_profiles(user_id),
    status TEXT NOT NULL CHECK (status IN ('PENDING','EXECUTED','CANCELLED')),
    revenue_paisa INTEGER NOT NULL CHECK (revenue_paisa BETWEEN 0 AND 100000000000000),
    transport_paisa INTEGER NOT NULL CHECK (transport_paisa BETWEEN 0 AND 100000000000000),
    other_cost_paisa INTEGER NOT NULL CHECK (other_cost_paisa BETWEEN 0 AND 100000000000000),
    buyer_reference TEXT NOT NULL,
    submitted_at TEXT NOT NULL
) STRICT;

CREATE TABLE sales_transactions (
    id TEXT PRIMARY KEY NOT NULL,
    release_id TEXT NOT NULL REFERENCES stock_releases(id),
    sale_intent_id TEXT UNIQUE REFERENCES sale_intents(id),
    origin TEXT NOT NULL CHECK (origin IN ('WAREHOUSE_DIRECT','AFTER_WITHDRAWAL')),
    quantity_grams INTEGER NOT NULL CHECK (quantity_grams BETWEEN 1 AND 1000000000000),
    revenue_paisa INTEGER NOT NULL CHECK (revenue_paisa BETWEEN 0 AND 100000000000000),
    transport_paisa INTEGER NOT NULL CHECK (transport_paisa BETWEEN 0 AND 100000000000000),
    other_cost_paisa INTEGER NOT NULL CHECK (other_cost_paisa BETWEEN 0 AND 100000000000000),
    sold_at TEXT NOT NULL,
    recorded_by TEXT NOT NULL REFERENCES users(id),
    buyer_reference TEXT NOT NULL,
    CHECK ((origin='WAREHOUSE_DIRECT' AND sale_intent_id IS NOT NULL)
        OR (origin='AFTER_WITHDRAWAL' AND sale_intent_id IS NULL))
) STRICT;

CREATE TABLE market_sources (
    id TEXT PRIMARY KEY NOT NULL,
    name TEXT NOT NULL UNIQUE,
    source_reference TEXT NOT NULL,
    license_notes TEXT NOT NULL
) STRICT;

CREATE TABLE market_price_records (
    id TEXT PRIMARY KEY NOT NULL,
    product_id TEXT NOT NULL REFERENCES products(id),
    source_id TEXT NOT NULL REFERENCES market_sources(id),
    market_name TEXT NOT NULL,
    business_date TEXT NOT NULL,
    provenance TEXT NOT NULL CHECK (provenance IN ('ACTUAL','SIMULATED')),
    price_micros_per_kg INTEGER NOT NULL CHECK (price_micros_per_kg BETWEEN 1 AND 1000000000000),
    currency TEXT NOT NULL DEFAULT 'BDT' CHECK (currency='BDT'),
    collected_at TEXT NOT NULL,
    UNIQUE (product_id,source_id,market_name,business_date,provenance)
) STRICT;

CREATE TABLE price_forecasts (
    id TEXT PRIMARY KEY NOT NULL,
    product_id TEXT NOT NULL REFERENCES products(id),
    market_name TEXT NOT NULL,
    input_provenance TEXT NOT NULL CHECK (input_provenance IN ('ACTUAL','SIMULATED')),
    method TEXT NOT NULL,
    generated_at TEXT NOT NULL,
    as_of_date TEXT NOT NULL,
    target_date TEXT NOT NULL,
    sample_count INTEGER NOT NULL CHECK (sample_count >= 1),
    predicted_micros_per_kg INTEGER NOT NULL CHECK (predicted_micros_per_kg BETWEEN 1 AND 1000000000000),
    backtest_mae_micros INTEGER CHECK (backtest_mae_micros >= 0),
    CHECK (target_date > as_of_date)
) STRICT;

CREATE TABLE forecast_inputs (
    forecast_id TEXT NOT NULL REFERENCES price_forecasts(id),
    price_record_id TEXT NOT NULL REFERENCES market_price_records(id),
    PRIMARY KEY (forecast_id,price_record_id)
) STRICT;

CREATE TABLE ai_recommendations (
    id TEXT PRIMARY KEY NOT NULL,
    batch_id TEXT NOT NULL REFERENCES storage_batches(id),
    forecast_id TEXT REFERENCES price_forecasts(id),
    provider TEXT NOT NULL,
    model_name TEXT,
    outcome TEXT NOT NULL CHECK (outcome IN ('SELL_NOW','HOLD','PARTIAL_SELL','SELL_URGENTLY','WITHDRAW','INSUFFICIENT_DATA')),
    status TEXT NOT NULL CHECK (status IN ('PROVIDER_OK','DATA_INSUFFICIENT','PROVIDER_UNAVAILABLE','INVALID_RESPONSE')),
    input_batch_version INTEGER NOT NULL CHECK (input_batch_version >= 0),
    suggested_grams INTEGER CHECK (suggested_grams BETWEEN 1 AND 1000000000000),
    explanation TEXT NOT NULL,
    input_snapshot_json TEXT NOT NULL CHECK (json_valid(input_snapshot_json)),
    generated_at TEXT NOT NULL,
    CHECK (status='PROVIDER_OK' OR outcome='INSUFFICIENT_DATA'),
    CHECK ((outcome='PARTIAL_SELL' AND suggested_grams IS NOT NULL) OR (outcome!='PARTIAL_SELL' AND suggested_grams IS NULL))
) STRICT;

CREATE TABLE notifications (
    id TEXT PRIMARY KEY NOT NULL,
    recipient_id TEXT NOT NULL REFERENCES users(id),
    batch_id TEXT REFERENCES storage_batches(id),
    kind TEXT NOT NULL CHECK (kind IN ('QUALITY','BILLING','INVENTORY','MARKET','SYSTEM')),
    message TEXT NOT NULL,
    created_at TEXT NOT NULL,
    read_at TEXT
) STRICT;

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

CREATE INDEX ix_warehouses_operator ON warehouses(operator_id);
CREATE INDEX ix_assignments_user ON warehouse_assignments(user_id,warehouse_id);
CREATE INDEX ix_units_warehouse ON storage_units(warehouse_id);
CREATE INDEX ix_products_category ON products(category_id);
CREATE INDEX ix_rates_unit_time ON storage_rates(storage_unit_id,effective_from);
CREATE INDEX ix_requests_owner_status ON storage_requests(owner_id,status);
CREATE INDEX ix_requests_warehouse ON storage_requests(warehouse_id,status);
CREATE INDEX ix_requests_product ON storage_requests(product_id);
CREATE INDEX ix_requests_decider ON storage_requests(decided_by);
CREATE INDEX ix_intake_request_time ON intake_inspections(request_id,inspected_at);
CREATE INDEX ix_intake_inspector ON intake_inspections(inspector_id);
CREATE INDEX ix_deposits_receiver ON stock_deposits(received_by);
CREATE INDEX ix_batches_unit ON storage_batches(storage_unit_id);
CREATE INDEX ix_batches_rate ON storage_batches(rate_id);
CREATE INDEX ix_quality_batch_time ON quality_inspections(batch_id,inspected_at);
CREATE INDEX ix_quality_inspector ON quality_inspections(inspector_id);
CREATE INDEX ix_withdrawals_batch_status ON withdrawal_requests(batch_id,status);
CREATE INDEX ix_withdrawals_requester ON withdrawal_requests(requested_by);
CREATE INDEX ix_withdrawals_approver ON withdrawal_requests(approved_by);
CREATE INDEX ix_releases_batch ON stock_releases(batch_id);
CREATE INDEX ix_releases_staff ON stock_releases(released_by);
CREATE INDEX ix_movements_batch_time ON stock_movements(batch_id,occurred_at);
CREATE INDEX ix_invoices_owner ON invoices(owner_id,status);
CREATE INDEX ix_invoices_warehouse ON invoices(warehouse_id);
CREATE INDEX ix_charges_batch_time ON storage_charges(batch_id,starts_at);
CREATE INDEX ix_items_invoice ON invoice_items(invoice_id);
CREATE INDEX ix_items_batch ON invoice_items(batch_id);
CREATE INDEX ix_payments_invoice ON invoice_payments(invoice_id);
CREATE INDEX ix_payments_receiver ON invoice_payments(received_by);
CREATE INDEX ix_sales_release ON sales_transactions(release_id);
CREATE INDEX ix_intents_submitter ON sale_intents(submitted_by);
CREATE INDEX ix_sales_recorder ON sales_transactions(recorded_by);
CREATE INDEX ix_prices_product_market_date ON market_price_records(product_id,market_name,business_date,provenance);
CREATE INDEX ix_prices_source ON market_price_records(source_id);
CREATE INDEX ix_forecasts_product_date ON price_forecasts(product_id,target_date);
CREATE INDEX ix_forecast_inputs_price ON forecast_inputs(price_record_id);
CREATE INDEX ix_recommendations_batch_time ON ai_recommendations(batch_id,generated_at);
CREATE INDEX ix_recommendations_forecast ON ai_recommendations(forecast_id);
CREATE INDEX ix_notifications_recipient_time ON notifications(recipient_id,created_at);
CREATE INDEX ix_notifications_batch ON notifications(batch_id);
CREATE INDEX ix_audit_actor_time ON audit_events(actor_id,occurred_at);
CREATE INDEX ix_audit_entity ON audit_events(entity_type,entity_id,occurred_at);

-- Preserve historical rate snapshots and stock/audit evidence. Other lifecycle
-- rules (issued invoices, cross-row totals, authorization) are Java responsibilities.
CREATE TRIGGER storage_rates_no_update BEFORE UPDATE ON storage_rates
BEGIN SELECT RAISE(ABORT,'Rate snapshots are immutable'); END;
CREATE TRIGGER storage_rates_no_delete BEFORE DELETE ON storage_rates
BEGIN SELECT RAISE(ABORT,'Rate snapshots are retained'); END;
CREATE TRIGGER movements_no_update BEFORE UPDATE ON stock_movements
BEGIN SELECT RAISE(ABORT,'Stock movements are immutable'); END;
CREATE TRIGGER movements_no_delete BEFORE DELETE ON stock_movements
BEGIN SELECT RAISE(ABORT,'Stock movements are retained'); END;
CREATE TRIGGER audit_no_update BEFORE UPDATE ON audit_events
BEGIN SELECT RAISE(ABORT,'Audit events are immutable'); END;
CREATE TRIGGER audit_no_delete BEFORE DELETE ON audit_events
BEGIN SELECT RAISE(ABORT,'Audit events are retained'); END;
CREATE UNIQUE INDEX ux_category_name_normalized ON product_categories(lower(trim(name)));
CREATE UNIQUE INDEX ux_product_name_normalized ON products(category_id,lower(trim(name)));
CREATE UNIQUE INDEX ux_unit_code_normalized ON storage_units(lower(trim(code)));
CREATE INDEX ix_products_category_active ON products(category_id,active);
CREATE INDEX ix_units_warehouse_type_active ON storage_units(warehouse_id,storage_type,active);

CREATE UNIQUE INDEX ux_inspections_sequence ON intake_inspections(request_id,sequence_number);

CREATE UNIQUE INDEX ux_deposit_inspection ON stock_deposits(inspection_id);

CREATE INDEX ix_requests_owner_time ON storage_requests(owner_id,submitted_at);

CREATE INDEX ix_requests_warehouse_status ON storage_requests(warehouse_id,status);

CREATE INDEX ix_inspections_request_time ON intake_inspections(request_id,inspected_at);

CREATE INDEX ix_events_request_time ON storage_request_events(request_id,occurred_at);

CREATE TRIGGER batch_capacity_guard BEFORE INSERT ON storage_batches BEGIN
 SELECT CASE WHEN NEW.remaining_grams != (SELECT accepted_grams FROM stock_deposits WHERE id=NEW.deposit_id)
 THEN RAISE(ABORT,'Initial batch quantity must match deposit') END;
 SELECT CASE WHEN NEW.remaining_grams+COALESCE((SELECT SUM(remaining_grams) FROM storage_batches WHERE storage_unit_id=NEW.storage_unit_id),0)
 > (SELECT capacity_grams FROM storage_units WHERE id=NEW.storage_unit_id)
 THEN RAISE(ABORT,'Storage capacity exceeded') END;
 SELECT CASE WHEN (SELECT storage_unit_id FROM storage_rates WHERE id=NEW.rate_id) != NEW.storage_unit_id
 THEN RAISE(ABORT,'Rate unit mismatch') END;
END;

CREATE TRIGGER unit_capacity_guard BEFORE UPDATE OF capacity_grams ON storage_units BEGIN
 SELECT CASE WHEN NEW.capacity_grams<COALESCE((SELECT SUM(remaining_grams) FROM storage_batches WHERE storage_unit_id=OLD.id),0)
 THEN RAISE(ABORT,'Capacity below physical occupancy') END;
END;

CREATE TRIGGER deposit_link_guard BEFORE INSERT ON stock_deposits BEGIN
 SELECT CASE WHEN (SELECT request_id FROM intake_inspections WHERE id=NEW.inspection_id)!=NEW.request_id
 OR (SELECT accepted FROM intake_inspections WHERE id=NEW.inspection_id)!=1
 OR (SELECT received_grams FROM intake_inspections WHERE id=NEW.inspection_id)!=NEW.accepted_grams
 OR NEW.accepted_grams>(SELECT requested_grams FROM storage_requests WHERE id=NEW.request_id)
 THEN RAISE(ABORT,'Deposit receipt mismatch') END;
END;

CREATE TRIGGER movement_link_guard BEFORE INSERT ON stock_movements BEGIN
 SELECT CASE WHEN NEW.deposit_id!=(SELECT deposit_id FROM storage_batches WHERE id=NEW.batch_id)
 OR NEW.quantity_grams!=(SELECT accepted_grams FROM stock_deposits WHERE id=NEW.deposit_id)
 THEN RAISE(ABORT,'Movement deposit mismatch') END;
END;

CREATE TRIGGER batch_no_quantity_edit BEFORE UPDATE ON storage_batches WHEN
 NEW.remaining_grams!=OLD.remaining_grams OR NEW.deposit_id!=OLD.deposit_id OR NEW.storage_unit_id!=OLD.storage_unit_id OR NEW.rate_id!=OLD.rate_id
 BEGIN SELECT RAISE(ABORT,'Phase06 batch quantities and identities are immutable'); END;

CREATE TRIGGER stock_movements_no_update BEFORE UPDATE ON stock_movements BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;

CREATE TRIGGER stock_movements_no_delete BEFORE DELETE ON stock_movements BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;

CREATE TRIGGER stock_deposits_no_update BEFORE UPDATE ON stock_deposits BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;

CREATE TRIGGER stock_deposits_no_delete BEFORE DELETE ON stock_deposits BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;

CREATE TRIGGER intake_inspections_no_update BEFORE UPDATE ON intake_inspections BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;

CREATE TRIGGER intake_inspections_no_delete BEFORE DELETE ON intake_inspections BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;

CREATE TRIGGER storage_request_events_no_update BEFORE UPDATE ON storage_request_events BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;

CREATE TRIGGER storage_request_events_no_delete BEFORE DELETE ON storage_request_events BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;

CREATE TRIGGER batches_no_delete BEFORE DELETE ON storage_batches BEGIN SELECT RAISE(ABORT,'Batch history is retained'); END;

CREATE TRIGGER requests_no_delete BEFORE DELETE ON storage_requests BEGIN SELECT RAISE(ABORT,'Request history is retained'); END;

-- Phase07 metadata; deployed V005 additionally enforces stricter financial guards.
CREATE TABLE billing_runs(id TEXT PRIMARY KEY NOT NULL,warehouse_id TEXT NOT NULL REFERENCES warehouses(id),cutoff TEXT NOT NULL,actor_id TEXT NOT NULL REFERENCES users(id),created_at TEXT NOT NULL,UNIQUE(warehouse_id,cutoff)) STRICT;
ALTER TABLE invoices ADD COLUMN billing_run_id TEXT REFERENCES billing_runs(id);
ALTER TABLE invoices ADD COLUMN issued_by TEXT REFERENCES users(id);
ALTER TABLE quality_inspections ADD COLUMN observed_damaged_grams INTEGER NOT NULL DEFAULT 0 CHECK(observed_damaged_grams>=0);
ALTER TABLE quality_inspections ADD COLUMN review_on TEXT;
ALTER TABLE quality_inspections ADD COLUMN sequence_number INTEGER NOT NULL;
CREATE UNIQUE INDEX ux_quality_sequence ON quality_inspections(batch_id,sequence_number);
ALTER TABLE notifications ADD COLUMN dedupe_key TEXT NOT NULL;
CREATE UNIQUE INDEX ux_notification_dedupe ON notifications(recipient_id,dedupe_key);
ALTER TABLE notifications ADD COLUMN entity_id TEXT;
ALTER TABLE notifications ADD COLUMN event TEXT NOT NULL;
ALTER TABLE notifications ADD COLUMN resolved_at TEXT;

COMMIT;
