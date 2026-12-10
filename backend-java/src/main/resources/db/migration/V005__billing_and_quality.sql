-- Phase07 manual billing/payment and observations only; no stock loss or disposal.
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
-- statement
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
-- statement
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
-- statement
CREATE TABLE invoice_payments (
    id TEXT PRIMARY KEY NOT NULL,
    invoice_id TEXT NOT NULL REFERENCES invoices(id),
    amount_paisa INTEGER NOT NULL CHECK (amount_paisa BETWEEN 1 AND 100000000000000),
    received_by TEXT NOT NULL REFERENCES users(id),
    receipt_reference TEXT NOT NULL UNIQUE,
    paid_at TEXT NOT NULL
) STRICT;
-- statement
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
-- statement
CREATE TABLE notifications (
    id TEXT PRIMARY KEY NOT NULL,
    recipient_id TEXT NOT NULL REFERENCES users(id),
    batch_id TEXT REFERENCES storage_batches(id),
    kind TEXT NOT NULL CHECK (kind IN ('QUALITY','BILLING','INVENTORY','MARKET','SYSTEM')),
    message TEXT NOT NULL,
    created_at TEXT NOT NULL,
    read_at TEXT
) STRICT;
-- statement
CREATE TABLE billing_runs(id TEXT PRIMARY KEY NOT NULL,warehouse_id TEXT NOT NULL REFERENCES warehouses(id),cutoff TEXT NOT NULL,actor_id TEXT NOT NULL REFERENCES users(id),created_at TEXT NOT NULL,UNIQUE(warehouse_id,cutoff)) STRICT;
-- statement
ALTER TABLE invoices ADD COLUMN billing_run_id TEXT REFERENCES billing_runs(id);
-- statement
ALTER TABLE invoices ADD COLUMN issued_by TEXT REFERENCES users(id);
-- statement
ALTER TABLE quality_inspections ADD COLUMN observed_damaged_grams INTEGER NOT NULL DEFAULT 0 CHECK(observed_damaged_grams>=0);
-- statement
ALTER TABLE quality_inspections ADD COLUMN review_on TEXT;
-- statement
ALTER TABLE quality_inspections ADD COLUMN sequence_number INTEGER NOT NULL;
-- statement
CREATE UNIQUE INDEX ux_quality_sequence ON quality_inspections(batch_id,sequence_number);
-- statement
ALTER TABLE notifications ADD COLUMN dedupe_key TEXT NOT NULL;
-- statement
CREATE UNIQUE INDEX ux_notification_dedupe ON notifications(recipient_id,dedupe_key);
-- statement
ALTER TABLE notifications ADD COLUMN entity_id TEXT;
-- statement
ALTER TABLE notifications ADD COLUMN event TEXT NOT NULL;
-- statement
ALTER TABLE notifications ADD COLUMN resolved_at TEXT;
-- statement
CREATE INDEX ix_invoices_scope ON invoices(warehouse_id,owner_id,status);
-- statement
CREATE INDEX ix_quality_batch_time ON quality_inspections(batch_id,inspected_at);
-- statement
CREATE INDEX ix_notifications_recipient ON notifications(recipient_id,read_at);
-- statement
CREATE TRIGGER charge_interval_guard BEFORE INSERT ON storage_charges BEGIN
 SELECT CASE WHEN NEW.starts_at != (SELECT billed_until FROM storage_batches WHERE id=NEW.batch_id)
 OR NEW.quantity_grams != (SELECT remaining_grams FROM storage_batches WHERE id=NEW.batch_id)
 OR EXISTS(SELECT 1 FROM storage_charges WHERE batch_id=NEW.batch_id AND starts_at<NEW.ends_at AND ends_at>NEW.starts_at)
 THEN RAISE(ABORT,'Noncontiguous or overlapping charge') END;
END;
-- statement
CREATE TRIGGER invoice_storage_item_guard BEFORE INSERT ON invoice_items BEGIN
 SELECT CASE WHEN (SELECT status FROM invoices WHERE id=NEW.invoice_id)!='DRAFT' THEN RAISE(ABORT,'Issued items are immutable') END;
 SELECT CASE WHEN NEW.kind='STORAGE' AND (NEW.amount_paisa!=(SELECT amount_paisa FROM storage_charges WHERE id=NEW.charge_id)
 OR NEW.batch_id!=(SELECT batch_id FROM storage_charges WHERE id=NEW.charge_id)
 OR (SELECT owner_id FROM invoices WHERE id=NEW.invoice_id)!=(SELECT r.owner_id FROM storage_requests r JOIN stock_deposits d ON d.request_id=r.id JOIN storage_batches b ON b.deposit_id=d.id WHERE b.id=NEW.batch_id)
 OR (SELECT warehouse_id FROM invoices WHERE id=NEW.invoice_id)!=(SELECT r.warehouse_id FROM storage_requests r JOIN stock_deposits d ON d.request_id=r.id JOIN storage_batches b ON b.deposit_id=d.id WHERE b.id=NEW.batch_id))
 THEN RAISE(ABORT,'Charge invoice mismatch') END;
END;
-- statement
CREATE TRIGGER invoice_payment_guard BEFORE INSERT ON invoice_payments BEGIN
 SELECT CASE WHEN (SELECT status FROM invoices WHERE id=NEW.invoice_id)!='ISSUED'
 OR NEW.paid_at<(SELECT issued_at FROM invoices WHERE id=NEW.invoice_id)
 OR NEW.amount_paisa+COALESCE((SELECT SUM(amount_paisa) FROM invoice_payments WHERE invoice_id=NEW.invoice_id),0)>
 COALESCE((SELECT SUM(amount_paisa) FROM invoice_items WHERE invoice_id=NEW.invoice_id),0)
 THEN RAISE(ABORT,'Payment exceeds issued balance or predates invoice') END;
END;
-- statement
CREATE TRIGGER invoice_issue_guard BEFORE UPDATE ON invoices WHEN OLD.status!='DRAFT'
 BEGIN SELECT RAISE(ABORT,'Issued invoice is retained and immutable'); END;
-- statement
CREATE TRIGGER quality_damage_guard BEFORE INSERT ON quality_inspections BEGIN
 SELECT CASE WHEN NEW.observed_damaged_grams>(SELECT remaining_grams FROM storage_batches WHERE id=NEW.batch_id)
 THEN RAISE(ABORT,'Observation exceeds remaining physical quantity') END;
END;
-- statement
CREATE TRIGGER storage_charges_p07_no_update BEFORE UPDATE ON storage_charges BEGIN SELECT RAISE(ABORT,'Retained financial or inspection history'); END;
-- statement
CREATE TRIGGER storage_charges_p07_no_delete BEFORE DELETE ON storage_charges BEGIN SELECT RAISE(ABORT,'Retained financial or inspection history'); END;
-- statement
CREATE TRIGGER invoice_items_p07_no_update BEFORE UPDATE ON invoice_items BEGIN SELECT RAISE(ABORT,'Retained financial or inspection history'); END;
-- statement
CREATE TRIGGER invoice_items_p07_no_delete BEFORE DELETE ON invoice_items BEGIN SELECT RAISE(ABORT,'Retained financial or inspection history'); END;
-- statement
CREATE TRIGGER invoice_payments_p07_no_update BEFORE UPDATE ON invoice_payments BEGIN SELECT RAISE(ABORT,'Retained financial or inspection history'); END;
-- statement
CREATE TRIGGER invoice_payments_p07_no_delete BEFORE DELETE ON invoice_payments BEGIN SELECT RAISE(ABORT,'Retained financial or inspection history'); END;
-- statement
CREATE TRIGGER quality_inspections_p07_no_update BEFORE UPDATE ON quality_inspections BEGIN SELECT RAISE(ABORT,'Retained financial or inspection history'); END;
-- statement
CREATE TRIGGER quality_inspections_p07_no_delete BEFORE DELETE ON quality_inspections BEGIN SELECT RAISE(ABORT,'Retained financial or inspection history'); END;
-- statement
CREATE TRIGGER billing_runs_p07_no_update BEFORE UPDATE ON billing_runs BEGIN SELECT RAISE(ABORT,'Retained financial or inspection history'); END;
-- statement
CREATE TRIGGER billing_runs_p07_no_delete BEFORE DELETE ON billing_runs BEGIN SELECT RAISE(ABORT,'Retained financial or inspection history'); END;
-- statement
CREATE TRIGGER invoices_no_delete BEFORE DELETE ON invoices BEGIN SELECT RAISE(ABORT,'Financial history is retained'); END;
-- statement
CREATE TRIGGER billing_cursor_guard BEFORE UPDATE OF billed_until ON storage_batches WHEN NEW.billed_until!=OLD.billed_until BEGIN
 SELECT CASE WHEN NEW.billed_until<OLD.billed_until OR NEW.version!=OLD.version+1 OR NOT EXISTS(
 SELECT 1 FROM storage_charges WHERE batch_id=OLD.id AND starts_at=OLD.billed_until AND ends_at=NEW.billed_until)
 THEN RAISE(ABORT,'Billing cursor requires a recorded contiguous charge') END;
END;
-- statement
CREATE TRIGGER invoice_transition_guard BEFORE UPDATE ON invoices BEGIN
 SELECT CASE WHEN NEW.owner_id!=OLD.owner_id OR NEW.warehouse_id!=OLD.warehouse_id OR NEW.currency!=OLD.currency
 OR NEW.status!='ISSUED' OR OLD.status!='DRAFT' OR NEW.issued_at IS NULL OR NEW.issued_by IS NULL
 OR NOT EXISTS(SELECT 1 FROM invoice_items WHERE invoice_id=OLD.id)
 OR EXISTS(SELECT 1 FROM invoice_items it JOIN storage_charges c ON c.id=it.charge_id WHERE it.invoice_id=OLD.id AND c.ends_at>NEW.issued_at)
 THEN RAISE(ABORT,'Invalid invoice issuance or identity change') END;
END;
