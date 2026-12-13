CREATE TABLE booking_plans (
    request_id TEXT PRIMARY KEY REFERENCES storage_requests(id),
    source_stock_id TEXT REFERENCES owned_inventory(id),
    committed_grams INTEGER NOT NULL CHECK(committed_grams>=0),
    phase TEXT NOT NULL CHECK(phase IN('SUBMITTED','PROPOSED','CONSENTED','ARRIVED','STORED')),
    data TEXT NOT NULL CHECK(json_valid(data))
) STRICT;
-- statement
CREATE INDEX booking_plans_source ON booking_plans(source_stock_id) WHERE source_stock_id IS NOT NULL;
-- statement
CREATE TABLE booking_events (
    sequence INTEGER PRIMARY KEY,
    request_id TEXT NOT NULL REFERENCES booking_plans(request_id),
    actor_id TEXT NOT NULL REFERENCES users(id),
    event TEXT NOT NULL,
    occurred_at TEXT NOT NULL,
    details TEXT NOT NULL CHECK(json_valid(details))
) STRICT;
-- statement
CREATE INDEX booking_events_request ON booking_events(request_id,sequence);
-- statement
CREATE TRIGGER booking_events_no_update BEFORE UPDATE ON booking_events BEGIN SELECT RAISE(ABORT,'Retained booking history'); END;
-- statement
CREATE TRIGGER booking_events_no_delete BEFORE DELETE ON booking_events BEGIN SELECT RAISE(ABORT,'Retained booking history'); END;

