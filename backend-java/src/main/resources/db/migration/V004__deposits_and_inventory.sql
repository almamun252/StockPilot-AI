-- Phase06 only: no withdrawals, payments, invoices or quality monitoring.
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
    decision_reason TEXT,
    UNIQUE (id,owner_id,product_id)
) STRICT;
-- statement
CREATE TABLE intake_inspections (
    id TEXT PRIMARY KEY NOT NULL,
    request_id TEXT NOT NULL REFERENCES storage_requests(id),
    inspector_id TEXT NOT NULL REFERENCES users(id),
    inspected_at TEXT NOT NULL,
    accepted INTEGER NOT NULL CHECK (accepted IN (0,1)),
    temperature_centi_c INTEGER NOT NULL,
    condition TEXT NOT NULL CHECK (condition IN ('GOOD','AT_RISK','SPOILED')),
    notes TEXT NOT NULL
) STRICT;
-- statement
CREATE TABLE stock_deposits (
    id TEXT PRIMARY KEY NOT NULL,
    request_id TEXT NOT NULL UNIQUE REFERENCES storage_requests(id),
    accepted_grams INTEGER NOT NULL CHECK (accepted_grams BETWEEN 1 AND 1000000000000),
    initial_cost_paisa INTEGER NOT NULL CHECK (initial_cost_paisa BETWEEN 0 AND 100000000000000),
    received_by TEXT NOT NULL REFERENCES users(id),
    deposited_at TEXT NOT NULL
) STRICT;
-- statement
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
-- statement
ALTER TABLE storage_requests ADD COLUMN notes TEXT NOT NULL DEFAULT '';
-- statement
ALTER TABLE storage_requests ADD COLUMN preferred_storage_type TEXT CHECK (preferred_storage_type IN ('GENERAL','COLD','REFRIGERATED','VENTILATED'));
-- statement
ALTER TABLE storage_requests ADD COLUMN estimated_cost_paisa INTEGER CHECK (estimated_cost_paisa BETWEEN 0 AND 100000000000000);
-- statement
ALTER TABLE storage_requests ADD COLUMN intended_storage_days INTEGER CHECK (intended_storage_days BETWEEN 1 AND 3650);
-- statement
ALTER TABLE storage_requests ADD COLUMN decided_at TEXT;
-- statement
ALTER TABLE storage_requests ADD COLUMN approval_inspection_id TEXT REFERENCES intake_inspections(id);
-- statement
ALTER TABLE intake_inspections ADD COLUMN received_grams INTEGER NOT NULL CHECK (received_grams BETWEEN 1 AND 1000000000000);
-- statement
ALTER TABLE intake_inspections ADD COLUMN inspector_role TEXT NOT NULL CHECK (inspector_role IN ('WAREHOUSE_STAFF','WAREHOUSE_MANAGER'));
-- statement
ALTER TABLE intake_inspections ADD COLUMN sequence_number INTEGER NOT NULL;
-- statement
CREATE UNIQUE INDEX ux_inspections_sequence ON intake_inspections(request_id,sequence_number);
-- statement
ALTER TABLE intake_inspections ADD COLUMN stage TEXT NOT NULL CHECK (stage IN ('INTAKE','RECEIPT'));
-- statement
ALTER TABLE stock_deposits ADD COLUMN inspection_id TEXT NOT NULL REFERENCES intake_inspections(id);
-- statement
CREATE TABLE stock_movements (
 id TEXT PRIMARY KEY NOT NULL,
 batch_id TEXT NOT NULL REFERENCES storage_batches(id),
 kind TEXT NOT NULL CHECK (kind='DEPOSIT'),
 deposit_id TEXT NOT NULL UNIQUE REFERENCES stock_deposits(id),
 release_id TEXT CHECK (release_id IS NULL),
 quantity_grams INTEGER NOT NULL CHECK (quantity_grams BETWEEN 1 AND 1000000000000),
 occurred_at TEXT NOT NULL
) STRICT;
-- statement
CREATE TABLE storage_request_events (
 id TEXT PRIMARY KEY NOT NULL, request_id TEXT NOT NULL REFERENCES storage_requests(id),
 from_status TEXT, to_status TEXT NOT NULL CHECK (to_status IN ('SUBMITTED','APPROVED','REJECTED','DEPOSITED','CANCELLED')),
 actor_id TEXT NOT NULL REFERENCES users(id), occurred_at TEXT NOT NULL, reason TEXT NOT NULL,
 sequence_number INTEGER NOT NULL, UNIQUE(request_id,sequence_number)
) STRICT;
-- statement
CREATE UNIQUE INDEX ux_deposit_inspection ON stock_deposits(inspection_id);
-- statement
CREATE INDEX ix_requests_owner_time ON storage_requests(owner_id,submitted_at);
-- statement
CREATE INDEX ix_requests_warehouse_status ON storage_requests(warehouse_id,status);
-- statement
CREATE INDEX ix_requests_product ON storage_requests(product_id);
-- statement
CREATE INDEX ix_inspections_request_time ON intake_inspections(request_id,inspected_at);
-- statement
CREATE INDEX ix_batches_unit ON storage_batches(storage_unit_id);
-- statement
CREATE INDEX ix_batches_rate ON storage_batches(rate_id);
-- statement
CREATE INDEX ix_movements_batch_time ON stock_movements(batch_id,occurred_at);
-- statement
CREATE INDEX ix_events_request_time ON storage_request_events(request_id,occurred_at);
-- statement
CREATE TRIGGER batch_capacity_guard BEFORE INSERT ON storage_batches BEGIN
 SELECT CASE WHEN NEW.remaining_grams != (SELECT accepted_grams FROM stock_deposits WHERE id=NEW.deposit_id)
 THEN RAISE(ABORT,'Initial batch quantity must match deposit') END;
 SELECT CASE WHEN NEW.remaining_grams+COALESCE((SELECT SUM(remaining_grams) FROM storage_batches WHERE storage_unit_id=NEW.storage_unit_id),0)
 > (SELECT capacity_grams FROM storage_units WHERE id=NEW.storage_unit_id)
 THEN RAISE(ABORT,'Storage capacity exceeded') END;
 SELECT CASE WHEN (SELECT storage_unit_id FROM storage_rates WHERE id=NEW.rate_id) != NEW.storage_unit_id
 THEN RAISE(ABORT,'Rate unit mismatch') END;
END;
-- statement
CREATE TRIGGER unit_capacity_guard BEFORE UPDATE OF capacity_grams ON storage_units BEGIN
 SELECT CASE WHEN NEW.capacity_grams<COALESCE((SELECT SUM(remaining_grams) FROM storage_batches WHERE storage_unit_id=OLD.id),0)
 THEN RAISE(ABORT,'Capacity below physical occupancy') END;
END;
-- statement
CREATE TRIGGER deposit_link_guard BEFORE INSERT ON stock_deposits BEGIN
 SELECT CASE WHEN (SELECT request_id FROM intake_inspections WHERE id=NEW.inspection_id)!=NEW.request_id
 OR (SELECT accepted FROM intake_inspections WHERE id=NEW.inspection_id)!=1
 OR (SELECT received_grams FROM intake_inspections WHERE id=NEW.inspection_id)!=NEW.accepted_grams
 OR NEW.accepted_grams>(SELECT requested_grams FROM storage_requests WHERE id=NEW.request_id)
 THEN RAISE(ABORT,'Deposit receipt mismatch') END;
END;
-- statement
CREATE TRIGGER movement_link_guard BEFORE INSERT ON stock_movements BEGIN
 SELECT CASE WHEN NEW.deposit_id!=(SELECT deposit_id FROM storage_batches WHERE id=NEW.batch_id)
 OR NEW.quantity_grams!=(SELECT accepted_grams FROM stock_deposits WHERE id=NEW.deposit_id)
 THEN RAISE(ABORT,'Movement deposit mismatch') END;
END;
-- statement
CREATE TRIGGER batch_no_quantity_edit BEFORE UPDATE ON storage_batches WHEN
 NEW.remaining_grams!=OLD.remaining_grams OR NEW.deposit_id!=OLD.deposit_id OR NEW.storage_unit_id!=OLD.storage_unit_id OR NEW.rate_id!=OLD.rate_id
 BEGIN SELECT RAISE(ABORT,'Phase06 batch quantities and identities are immutable'); END;
-- statement
CREATE TRIGGER stock_movements_no_update BEFORE UPDATE ON stock_movements BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
-- statement
CREATE TRIGGER stock_movements_no_delete BEFORE DELETE ON stock_movements BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
-- statement
CREATE TRIGGER stock_deposits_no_update BEFORE UPDATE ON stock_deposits BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
-- statement
CREATE TRIGGER stock_deposits_no_delete BEFORE DELETE ON stock_deposits BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
-- statement
CREATE TRIGGER intake_inspections_no_update BEFORE UPDATE ON intake_inspections BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
-- statement
CREATE TRIGGER intake_inspections_no_delete BEFORE DELETE ON intake_inspections BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
-- statement
CREATE TRIGGER storage_request_events_no_update BEFORE UPDATE ON storage_request_events BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
-- statement
CREATE TRIGGER storage_request_events_no_delete BEFORE DELETE ON storage_request_events BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
-- statement
CREATE TRIGGER batches_no_delete BEFORE DELETE ON storage_batches BEGIN SELECT RAISE(ABORT,'Batch history is retained'); END;
-- statement
CREATE TRIGGER requests_no_delete BEFORE DELETE ON storage_requests BEGIN SELECT RAISE(ABORT,'Request history is retained'); END;
