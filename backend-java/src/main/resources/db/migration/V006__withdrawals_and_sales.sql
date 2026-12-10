-- Physical release only; no disposal/refund/marketplace policy is introduced.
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
-- statement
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
-- statement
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
-- statement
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
-- statement
ALTER TABLE withdrawal_requests ADD COLUMN approved_at TEXT;
-- statement
ALTER TABLE stock_releases ADD COLUMN version_before INTEGER NOT NULL;
-- statement
ALTER TABLE stock_releases ADD COLUMN balance_after_grams INTEGER NOT NULL CHECK(balance_after_grams>=0);
-- statement
ALTER TABLE stock_releases ADD COLUMN initial_cost_paisa INTEGER NOT NULL CHECK(initial_cost_paisa>=0);
-- statement
ALTER TABLE stock_releases ADD COLUMN storage_cost_paisa INTEGER NOT NULL CHECK(storage_cost_paisa>=0);
-- statement
CREATE UNIQUE INDEX ux_release_batch_version ON stock_releases(batch_id,version_before);
-- statement
ALTER TABLE sales_transactions ADD COLUMN initial_cost_paisa INTEGER NOT NULL CHECK(initial_cost_paisa>=0);
-- statement
ALTER TABLE sales_transactions ADD COLUMN storage_cost_paisa INTEGER NOT NULL CHECK(storage_cost_paisa>=0);
-- statement
ALTER TABLE sales_transactions ADD COLUMN sequence_number INTEGER NOT NULL;
-- statement
CREATE UNIQUE INDEX ux_sales_release_sequence ON sales_transactions(release_id,sequence_number);
-- statement
CREATE TABLE withdrawal_events(id TEXT PRIMARY KEY NOT NULL,withdrawal_id TEXT NOT NULL REFERENCES withdrawal_requests(id),from_status TEXT NOT NULL,to_status TEXT NOT NULL,actor_id TEXT NOT NULL REFERENCES users(id),occurred_at TEXT NOT NULL,reason TEXT NOT NULL,sequence_number INTEGER NOT NULL,UNIQUE(withdrawal_id,sequence_number)) STRICT;
-- statement
CREATE TABLE stock_movements_v6 (
 id TEXT PRIMARY KEY NOT NULL,batch_id TEXT NOT NULL REFERENCES storage_batches(id),kind TEXT NOT NULL CHECK(kind IN ('DEPOSIT','RELEASE')),
 deposit_id TEXT UNIQUE REFERENCES stock_deposits(id),release_id TEXT UNIQUE,quantity_grams INTEGER NOT NULL CHECK(quantity_grams BETWEEN 1 AND 1000000000000),occurred_at TEXT NOT NULL,
 FOREIGN KEY(release_id,batch_id,quantity_grams) REFERENCES stock_releases(id,batch_id,quantity_grams),
 CHECK((kind='DEPOSIT' AND deposit_id IS NOT NULL AND release_id IS NULL) OR (kind='RELEASE' AND release_id IS NOT NULL AND deposit_id IS NULL))
) STRICT;
-- statement
INSERT INTO stock_movements_v6 SELECT * FROM stock_movements;
-- statement
DROP TABLE stock_movements;
-- statement
ALTER TABLE stock_movements_v6 RENAME TO stock_movements;
-- statement
CREATE INDEX ix_movements_batch_time ON stock_movements(batch_id,occurred_at);
-- statement
DROP TRIGGER batch_no_quantity_edit;
-- statement
CREATE TRIGGER batch_release_guard BEFORE UPDATE ON storage_batches BEGIN
 SELECT CASE WHEN NEW.deposit_id!=OLD.deposit_id OR NEW.storage_unit_id!=OLD.storage_unit_id OR NEW.rate_id!=OLD.rate_id OR NEW.expires_on!=OLD.expires_on
 THEN RAISE(ABORT,'Immutable batch identity') END;
 SELECT CASE WHEN NEW.remaining_grams!=OLD.remaining_grams AND (NEW.remaining_grams>OLD.remaining_grams OR NEW.version!=OLD.version+1 OR NOT EXISTS(
 SELECT 1 FROM stock_releases WHERE batch_id=OLD.id AND version_before=OLD.version AND quantity_grams=OLD.remaining_grams-NEW.remaining_grams AND balance_after_grams=NEW.remaining_grams))
 THEN RAISE(ABORT,'Quantity changes require a recorded physical release') END;
END;
-- statement
CREATE TRIGGER release_guard BEFORE INSERT ON stock_releases BEGIN
 SELECT CASE WHEN (SELECT status FROM withdrawal_requests WHERE id=NEW.withdrawal_id)!='APPROVED'
 OR NEW.quantity_grams>(SELECT remaining_grams FROM storage_batches WHERE id=NEW.batch_id)
 OR NEW.version_before!=(SELECT version FROM storage_batches WHERE id=NEW.batch_id)
 OR NEW.balance_after_grams!=(SELECT remaining_grams FROM storage_batches WHERE id=NEW.batch_id)-NEW.quantity_grams
 THEN RAISE(ABORT,'Invalid or excessive release') END;
END;
-- statement
CREATE TRIGGER sale_quantity_guard BEFORE INSERT ON sales_transactions BEGIN
 SELECT CASE WHEN NEW.quantity_grams+COALESCE((SELECT SUM(quantity_grams) FROM sales_transactions WHERE release_id=NEW.release_id),0)>(SELECT quantity_grams FROM stock_releases WHERE id=NEW.release_id)
 OR NEW.initial_cost_paisa+COALESCE((SELECT SUM(initial_cost_paisa) FROM sales_transactions WHERE release_id=NEW.release_id),0)>(SELECT initial_cost_paisa FROM stock_releases WHERE id=NEW.release_id)
 OR NEW.storage_cost_paisa+COALESCE((SELECT SUM(storage_cost_paisa) FROM sales_transactions WHERE release_id=NEW.release_id),0)>(SELECT storage_cost_paisa FROM stock_releases WHERE id=NEW.release_id)
 THEN RAISE(ABORT,'Sale exceeds remaining release quantity or cost') END;
END;
-- statement
CREATE INDEX ix_withdrawals_batch_status ON withdrawal_requests(batch_id,status);
-- statement
CREATE INDEX ix_sales_release_date ON sales_transactions(release_id,sold_at);
-- statement
CREATE TRIGGER stock_releases_v6_no_update BEFORE UPDATE ON stock_releases BEGIN SELECT RAISE(ABORT,'Retained physical or financial history'); END;
-- statement
CREATE TRIGGER stock_releases_v6_no_delete BEFORE DELETE ON stock_releases BEGIN SELECT RAISE(ABORT,'Retained physical or financial history'); END;
-- statement
CREATE TRIGGER sales_transactions_v6_no_update BEFORE UPDATE ON sales_transactions BEGIN SELECT RAISE(ABORT,'Retained physical or financial history'); END;
-- statement
CREATE TRIGGER sales_transactions_v6_no_delete BEFORE DELETE ON sales_transactions BEGIN SELECT RAISE(ABORT,'Retained physical or financial history'); END;
-- statement
CREATE TRIGGER stock_movements_v6_no_update BEFORE UPDATE ON stock_movements BEGIN SELECT RAISE(ABORT,'Retained physical or financial history'); END;
-- statement
CREATE TRIGGER stock_movements_v6_no_delete BEFORE DELETE ON stock_movements BEGIN SELECT RAISE(ABORT,'Retained physical or financial history'); END;
-- statement
CREATE TRIGGER withdrawal_events_v6_no_update BEFORE UPDATE ON withdrawal_events BEGIN SELECT RAISE(ABORT,'Retained physical or financial history'); END;
-- statement
CREATE TRIGGER withdrawal_events_v6_no_delete BEFORE DELETE ON withdrawal_events BEGIN SELECT RAISE(ABORT,'Retained physical or financial history'); END;
-- statement
CREATE TRIGGER withdrawals_no_delete BEFORE DELETE ON withdrawal_requests BEGIN SELECT RAISE(ABORT,'Request history retained'); END;
-- statement
CREATE TRIGGER intent_terms_immutable BEFORE UPDATE ON sale_intents WHEN NEW.id!=OLD.id OR NEW.submitted_at!=OLD.submitted_at OR NEW.status NOT IN ('EXECUTED','CANCELLED') OR NEW.withdrawal_id!=OLD.withdrawal_id OR NEW.submitted_by!=OLD.submitted_by OR NEW.revenue_paisa!=OLD.revenue_paisa OR NEW.transport_paisa!=OLD.transport_paisa OR NEW.other_cost_paisa!=OLD.other_cost_paisa OR NEW.buyer_reference!=OLD.buyer_reference OR OLD.status!='PENDING' BEGIN SELECT RAISE(ABORT,'Retained sale terms'); END;
-- statement
CREATE TRIGGER intents_no_delete BEFORE DELETE ON sale_intents BEGIN SELECT RAISE(ABORT,'Sale intent history retained'); END;
-- statement
CREATE TRIGGER movement_deposit_guard BEFORE INSERT ON stock_movements WHEN NEW.kind='DEPOSIT' BEGIN
 SELECT CASE WHEN NEW.deposit_id!=(SELECT deposit_id FROM storage_batches WHERE id=NEW.batch_id)
 OR NEW.quantity_grams!=(SELECT accepted_grams FROM stock_deposits WHERE id=NEW.deposit_id)
 THEN RAISE(ABORT,'Movement deposit mismatch') END;
END;
-- statement
CREATE TRIGGER withdrawal_transition_guard BEFORE UPDATE ON withdrawal_requests BEGIN
 SELECT CASE WHEN NEW.id!=OLD.id OR NEW.batch_id!=OLD.batch_id OR NEW.requested_by!=OLD.requested_by
 OR NEW.quantity_grams!=OLD.quantity_grams OR NEW.requested_at!=OLD.requested_at
 OR NOT ((OLD.status='SUBMITTED' AND NEW.status IN ('APPROVED','REJECTED','CANCELLED')) OR (OLD.status='APPROVED' AND NEW.status IN ('EXECUTED','CANCELLED')))
 OR (OLD.status='APPROVED' AND (NEW.approved_at IS NOT OLD.approved_at OR NEW.approved_by IS NOT OLD.approved_by))
 OR (NEW.status='APPROVED' AND (NEW.approved_at IS NULL OR NEW.approved_by IS NULL))
 OR (NEW.status='EXECUTED' AND NOT EXISTS(SELECT 1 FROM stock_releases WHERE withdrawal_id=NEW.id))
 THEN RAISE(ABORT,'Invalid withdrawal transition or identity change') END;
END;
-- statement
CREATE TRIGGER direct_sale_link_guard BEFORE INSERT ON sales_transactions WHEN NEW.origin='WAREHOUSE_DIRECT' BEGIN
 SELECT CASE WHEN NOT EXISTS(SELECT 1 FROM sale_intents i JOIN stock_releases r ON r.withdrawal_id=i.withdrawal_id
 WHERE i.id=NEW.sale_intent_id AND r.id=NEW.release_id AND i.status='PENDING'
 AND NEW.sold_at=r.released_at AND NEW.recorded_by=r.released_by AND NEW.buyer_reference=i.buyer_reference
 AND NEW.quantity_grams=r.quantity_grams AND NEW.revenue_paisa=i.revenue_paisa AND NEW.transport_paisa=i.transport_paisa AND NEW.other_cost_paisa=i.other_cost_paisa)
 THEN RAISE(ABORT,'Direct sale must match confirmed release and terms') END;
END;
