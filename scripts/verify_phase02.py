"""Validate the Phase 02 SQL draft with disposable fixtures, never production data.

Run: python scripts/verify_phase02.py
Add --write-docs to regenerate the schema dictionary and verification report.
This is design verification tooling, not an alternative business implementation.
"""

import argparse
import json
from pathlib import Path
import re
import sqlite3
import tempfile
from datetime import datetime, timezone, timedelta

ROOT = Path(__file__).resolve().parents[1]
SCHEMA = ROOT / "database" / "schema.sql"
PURPOSES = {
    "users": "Accounts, one immutable role, encoded password hash, activation state and session authentication revision.",
    "customer_profiles": "Farmer/trader contact profile; product owner identity is its user ID.",
    "warehouses": "Storage-service facilities with independent operator identity.",
    "warehouse_assignments": "Many-to-many facility access for staff and managers.",
    "storage_units": "Independently registered equipment; nullable facility assignment supports aggregation.",
    "product_categories": "Named product classification.",
    "products": "Shared product definitions and acceptable environment/airflow requirements.",
    "product_storage_types": "Explicit product-to-storage-mode allowlist.",
    "storage_rates": "Immutable dated BDT per-kg base/energy/ventilation rate snapshots.",
    "storage_requests": "Owner/product/facility request, subtype origin details, and approval lifecycle.",
    "storage_request_events": "Append-only ordered storage-request status transitions with actor, reason and timestamp.",
    "intake_inspections": "Append-only pre-deposit inspection evidence.",
    "stock_deposits": "One physical intake per request with initial cost and accepted quantity.",
    "storage_batches": "One allocated unit/rate per deposit, remaining-stock projection and billing cursor.",
    "quality_inspections": "Periodic batch condition, temperature and shelf-life observations.",
    "withdrawal_requests": "Single-batch quantity requests with approval state; no stock reservation.",
    "stock_releases": "One completed physical release per withdrawal, linked by composite quantity/batch identity.",
    "stock_movements": "Immutable deposit/release ledger; exactly-once source references.",
    "billing_runs": "Authorized unique warehouse/cutoff generation checkpoints; no scheduler implied.",
    "invoices": "Owner/facility invoice aggregate header; payment state is derived, not duplicated.",
    "storage_charges": "Closed quantity/time billing segments, referenced once by invoice items.",
    "invoice_items": "Exclusively owned invoice lines for storage or explicit handling fees.",
    "invoice_payments": "Warehouse receipt records; not customer product-sale revenue.",
    "sale_intents": "Owner-confirmed immutable terms for later staff-executed direct warehouse sales.",
    "sales_transactions": "Completed sales consuming released quantities, never independently deducting inventory.",
    "market_sources": "Source references and license/provenance notes, no provider secrets.",
    "market_price_records": "Dated actual/simulated BDT/kg observations, separate from predictions.",
    "price_forecasts": "Statistical prediction, evaluation metadata, and provenance of inputs.",
    "forecast_inputs": "Exact observation membership for reproducible forecasts.",
    "ai_recommendations": "Advisory output/fallback with sanitized input snapshot and batch version.",
    "notifications": "In-app per-user alerts and read state.",
    "idempotency_requests": "Committed actor/operation/key/hash results for retry deduplication.",
    "audit_events": "Immutable safe actor/operation/target history; no passwords, tokens, or keys.",
}


def insert(conn, table, **values):
    columns = ",".join(values)
    placeholders = ",".join("?" for _ in values)
    conn.execute(f"INSERT INTO {table} ({columns}) VALUES ({placeholders})", tuple(values.values()))


def fixtures(conn):
    # Fake identifiers and placeholder hashes are confined to a disposable test DB.
    for user_id, role in (("owner", "FARMER"), ("other", "TRADER"), ("staff", "WAREHOUSE_STAFF"), ("manager", "WAREHOUSE_MANAGER")):
        insert(conn, "users", id=user_id, email=f"{user_id}@example.invalid", display_name=user_id,
               password_hash="test-only-encoded-hash-placeholder", role=role, status="ACTIVE", created_at="2026-12-01T00:00:00Z")
    for user_id in ("owner", "other"):
        insert(conn, "customer_profiles", user_id=user_id, phone="TEST", address="SYNTHETIC")
    insert(conn, "warehouses", id="w", operator_id="manager", name="Test", location="SYNTHETIC")
    insert(conn, "warehouse_assignments", warehouse_id="w", user_id="staff")
    insert(conn, "storage_units", id="u", warehouse_id="w", code="TEST-U", storage_type="GENERAL", capacity_grams=1000000)
    insert(conn, "product_categories", id="cat", name="Synthetic")
    insert(conn, "products", id="p", category_id="cat", name="Synthetic", shelf_life_days=30,
           min_temperature_centi_c=1000, max_temperature_centi_c=4000, requires_airflow=0)
    insert(conn, "product_storage_types", product_id="p", storage_type="GENERAL")
    insert(conn, "storage_rates", id="rate", storage_unit_id="u", effective_from="2026-01-01T00:00:00Z",
           period="DAILY", base_micros_per_kg=500000, energy_micros_per_kg=0, ventilation_micros_per_kg=0)
    insert(conn, "storage_requests", id="req", owner_id="owner", warehouse_id="w", product_id="p",
           requested_grams=1000000, harvest_on="2026-11-30", own_produce=1, status="DEPOSITED", submitted_at="2026-12-01T00:00:00Z")
    insert(conn, "intake_inspections", id="receipt", request_id="req", inspector_id="staff", inspected_at="2026-12-01T00:00:00Z",
           accepted=1, temperature_centi_c=2000, condition="GOOD", notes="Synthetic receipt", received_grams=1000000,
           inspector_role="WAREHOUSE_STAFF", stage="INTAKE", sequence_number=1)
    insert(conn, "stock_deposits", id="dep", request_id="req", accepted_grams=1000000,
           initial_cost_paisa=2000000, received_by="staff", deposited_at="2026-12-01T00:00:00Z", inspection_id="receipt")
    insert(conn, "storage_batches", id="batch", deposit_id="dep", storage_unit_id="u", rate_id="rate",
           expires_on="2026-12-31", remaining_grams=1000000, billed_until="2026-12-01T00:00:00Z")
    insert(conn, "stock_movements", id="move", batch_id="batch", kind="DEPOSIT", deposit_id="dep",
           quantity_grams=1000000, occurred_at="2026-12-01T00:00:00Z")
    insert(conn, "withdrawal_requests", id="wr", batch_id="batch", requested_by="owner", quantity_grams=400000,
           status="APPROVED", requested_at="2026-12-04T00:00:00Z", approved_by="manager")
    insert(conn, "stock_releases", id="release", withdrawal_id="wr", batch_id="batch", quantity_grams=400000,
           released_by="staff", released_at="2026-12-04T00:00:00Z")
    insert(conn, "invoices", id="inv", owner_id="owner", warehouse_id="w", status="DRAFT", created_at="2026-12-04T00:00:00Z")
    insert(conn, "storage_charges", id="charge", batch_id="batch", starts_at="2026-12-01T00:00:00Z",
           ends_at="2026-12-04T00:00:00Z", quantity_grams=1000000, amount_paisa=150000)
    insert(conn, "invoice_items", id="line", invoice_id="inv", charge_id="charge", batch_id="batch",
           description="Synthetic storage", amount_paisa=150000, kind="STORAGE")
    insert(conn, "idempotency_requests", id="idem", actor_id="staff", operation="deposit", request_key="test-key",
           request_hash="synthetic-hash", result_type="batch", result_id="batch", created_at="2026-12-01T00:00:00Z")
    insert(conn, "audit_events", id="audit", actor_id="staff", operation="TEST", entity_type="batch", entity_id="batch",
           occurred_at="2026-12-01T00:00:00Z", correlation_id="test", summary="SYNTHETIC")
    conn.commit()


def validate(conn):
    checks = []

    def check(name, condition):
        if not condition:
            raise AssertionError(name)
        checks.append(name)

    def rejects(name, sql, parameters=()):
        conn.execute("SAVEPOINT probe")
        try:
            conn.execute(sql, parameters)
        except sqlite3.IntegrityError:
            checks.append(name)
        else:
            raise AssertionError(f"Expected constraint rejection: {name}")
        finally:
            conn.execute("ROLLBACK TO probe")
            conn.execute("RELEASE probe")

    check("Foreign keys enabled", conn.execute("PRAGMA foreign_keys").fetchone()[0] == 1)
    check("Empty schema integrity_check", conn.execute("PRAGMA integrity_check").fetchone()[0] == "ok")
    check("All designed tables present", set(PURPOSES) == {r[0] for r in conn.execute("SELECT name FROM sqlite_master WHERE type='table'")})
    fixtures(conn)
    check("Valid synthetic relational graph accepted", conn.execute("PRAGMA foreign_key_check").fetchall() == [])
    rejects("Case-insensitive unique email", "UPDATE users SET email='OWNER@EXAMPLE.INVALID' WHERE id='other'")
    rejects("Role allowlist", "UPDATE users SET role='ROOT' WHERE id='owner'")
    rejects("Foreign key rejects unknown owner", "UPDATE storage_requests SET owner_id='missing' WHERE id='req'")
    rejects("Positive unit capacity", "UPDATE storage_units SET capacity_grams=0 WHERE id='u'")
    rejects("STRICT integer quantity rejects fractional grams", "UPDATE storage_batches SET remaining_grams=0.5 WHERE id='batch'")
    rejects("Negative stock prohibited", "UPDATE storage_batches SET remaining_grams=-1 WHERE id='batch'")
    rejects("Negative money prohibited", "UPDATE stock_deposits SET initial_cost_paisa=-1 WHERE id='dep'")
    rejects("Non-BDT currency prohibited", "UPDATE invoices SET currency='USD' WHERE id='inv'")
    rejects("Issued invoice requires issue instant", "UPDATE invoices SET status='ISSUED' WHERE id='inv'")
    conn.execute("SAVEPOINT draft_void")
    conn.execute("UPDATE invoices SET status='VOID' WHERE id='inv'")
    check("Draft invoice can be voided without inventing issue instant", conn.execute("SELECT issued_at FROM invoices WHERE id='inv'").fetchone()[0] is None)
    conn.execute("ROLLBACK TO draft_void")
    conn.execute("RELEASE draft_void")
    rejects("Temperature range ordered", "UPDATE products SET min_temperature_centi_c=99999 WHERE id='p'")
    rejects("Rate snapshot update rejected", "UPDATE storage_rates SET base_micros_per_kg=600000 WHERE id='rate'")
    rejects("Rate snapshot deletion rejected", "DELETE FROM storage_rates WHERE id='rate'")
    rejects("Stock ledger update rejected", "UPDATE stock_movements SET quantity_grams=2 WHERE id='move'")
    rejects("Stock ledger deletion rejected", "DELETE FROM stock_movements WHERE id='move'")
    rejects("Audit update rejected", "UPDATE audit_events SET summary='changed' WHERE id='audit'")
    rejects("Audit deletion rejected", "DELETE FROM audit_events WHERE id='audit'")
    rejects("Deposit source cannot be recorded twice", "INSERT INTO stock_movements VALUES ('dup','batch','DEPOSIT','dep',NULL,1,'2026-12-01T00:00:00Z')")
    rejects("One deposit per request", "INSERT INTO stock_deposits VALUES ('dep2','req',1000000,0,'staff','2026-12-01T00:00:00Z','receipt')")
    rejects("One release per withdrawal", "INSERT INTO stock_releases VALUES ('r2','wr','batch',400000,'staff','2026-12-04T00:00:00Z')")
    rejects("Release batch/quantity must match withdrawal", "UPDATE stock_releases SET quantity_grams=1 WHERE id='release'")
    rejects("Charge interval must be positive", "UPDATE storage_charges SET ends_at=starts_at WHERE id='charge'")
    rejects("Charge cannot appear on two invoice items", "INSERT INTO invoice_items VALUES ('line2','inv','charge','batch','dup',150000,'STORAGE')")
    rejects("Storage invoice item requires its batch reference", "UPDATE invoice_items SET batch_id=NULL WHERE id='line'")
    conn.execute("SAVEPOINT draft_delete")
    conn.execute("DELETE FROM invoices WHERE id='inv'")
    check("Draft invoice deletion cascades exclusively owned items", conn.execute("SELECT COUNT(*) FROM invoice_items WHERE invoice_id='inv'").fetchone()[0] == 0)
    conn.execute("ROLLBACK TO draft_delete")
    conn.execute("RELEASE draft_delete")
    rejects("Committed idempotency key unique per actor/operation", "INSERT INTO idempotency_requests VALUES ('id2','staff','deposit','test-key','other','batch','batch','2026-12-01T00:00:00Z')")
    rejects("Direct sale requires intent", "INSERT INTO sales_transactions VALUES ('sale','release',NULL,'WAREHOUSE_DIRECT',1,0,0,0,'2026-12-04T00:00:00Z','owner','TEST')")
    rejects("Recommendation fallback cannot claim HOLD", "INSERT INTO ai_recommendations VALUES ('ai','batch',NULL,'none',NULL,'HOLD','PROVIDER_UNAVAILABLE',0,NULL,'test','{}','2026-12-04T00:00:00Z')")
    rejects("Recommendation snapshot must be valid JSON", "INSERT INTO ai_recommendations VALUES ('ai','batch',NULL,'none',NULL,'INSUFFICIENT_DATA','DATA_INSUFFICIENT',0,NULL,'test','bad-json','2026-12-04T00:00:00Z')")
    # Prove atomic rollback of a partial write when a subsequent constraint fails.
    before = conn.execute("SELECT billed_until FROM storage_batches WHERE id='batch'").fetchone()[0]
    conn.execute("BEGIN IMMEDIATE")
    try:
        conn.execute("UPDATE storage_batches SET billed_until='2026-12-02T00:00:00Z' WHERE id='batch'")
        conn.execute("UPDATE stock_deposits SET initial_cost_paisa=-1 WHERE id='dep'")
    except sqlite3.IntegrityError:
        conn.rollback()
    else:
        raise AssertionError("Rollback probe did not fail")
    check("Failed transaction rolls back earlier billing cursor write", conn.execute("SELECT billed_until FROM storage_batches WHERE id='batch'").fetchone()[0] == before)
    # Deliberately demonstrate the boundary: local DDL is not a Java use case.
    conn.execute("BEGIN")
    rejects("Phase06 guard rejects direct quantity edit and overcapacity probe", "UPDATE storage_batches SET remaining_grams=1000001 WHERE id='batch'")
    conn.rollback()
    check("Final foreign_key_check", conn.execute("PRAGMA foreign_key_check").fetchall() == [])
    check("Final integrity_check", conn.execute("PRAGMA integrity_check").fetchone()[0] == "ok")
    return checks


def dictionary(conn, schema):
    intro = """# Database design â€” Phase 02 SQL draft

Status: **schema design validated in temporary SQLite only; no deployed database or production records**. Canonical DDL: [schema.sql](../database/schema.sql). [ER diagram](ER_DIAGRAM.md), [workflows](BUSINESS_WORKFLOWS.md), and [security](SECURITY_DESIGN.md) explain lifecycle and authorization.

## Representation and normalization

- IDs: application-generated UUID strings in TEXT; UUID syntax validated in Java. No predictable public row IDs.
- Money: BDT paisa in INTEGER (`amount_paisa`, costs/revenue); one BDT=100 paisa. Java uses `BigDecimal`, final money scale2 HALF_UP, `movePointRight(2).longValueExact()` after validation. Maximum stored amount=10^14 paisa; aggregates must also be range-checked in Java before conversion.
- Rates/prices: INTEGER micro-BDT per kg per named rate period (`*_micros_per_kg`); scale6 BDT, factor10^6. Do not persist SQLite REAL/NUMERIC money. Integers are exact within their signed64-bit range; floating-point is approximate per [SQLite documentation](https://sqlite.org/floatingpoint.html).
- Quantity: INTEGER grams, max10^12 per value; Java API/domain uses kg as `BigDecimal` scale3 and exact conversion. Goods are weight-based in v1; count/volume conversions are not implicit.
- Temperature: INTEGER hundredths of Celsius; no money-related use of floating point. Domain ranges and real safety requirements need validation.
- Instants: canonical UTC TEXT `YYYY-MM-DDTHH:MM:SSZ`, second precision. Dates: TEXT `YYYY-MM-DD` in Asia/Dhaka. Java parses/validates real dates and canonical formatting before persistence; DDL does not validate calendars. Fixed-width canonical UTC strings are chronologically sortable. Monetary rows/requests never accept arbitrary future operational timestamps from clients.
- STRICT tables require SQLite3.37+ and JSON support for sanitized AI snapshots. Verify the bundled JDBC engine, not just a CLI, before integration.
- Operational master data is normalized: product/category, user/customer profile, facility/unit assignment, request/deposit/batch, release/sale, invoice/items/payments, source/observations/forecast-input links. Single-table user/storage discriminators map Java inheritance without empty subclass tables. Repeated historical monetary terms and AI input snapshots are deliberate immutable evidence, not alternative editable masters.
- Batch owner/product derive via deposit->request; sales owner derives via release->batch. A single deposit/request relationship prevents mixed-owner batch merging. `remaining_grams`, `billed_until`, and `version` are controlled projections, not independent facts to edit.
- Except invoice-item ownership (`ON DELETE CASCADE`), FK deletion defaults to NO ACTION. Retain history and deactivate masters. Invoice cascade is for unissued draft aggregates only; Java must forbid deletion of issued/paid invoices. Nullable FK means optional relationship, never permission to bypass ownership.

## Transaction and concurrency design

Enable `PRAGMA foreign_keys=ON` on **every connection**, before transactions, as required by [SQLite foreign key guidance](https://sqlite.org/foreignkeys.html). Propose WAL on a local filesystem and busy_timeout=5000ms after JDBC verification; WAL still permits only one writer. Do not use a network-shared SQLite file. Begin mutations using a single connection and `BEGIN IMMEDIATE` (or proven driver equivalent), then authorize/re-read current state and calculate all checks. [SQLite transaction documentation](https://sqlite.org/lang_transaction.html) explains writer locking and SQLITE_BUSY. Retry a whole uncommitted transaction at most twice for transient busy failures; never retry partial statements or external calls.

Deposit transaction: actor/operation/key check -> request approval + unit assignment/compatibility + capacity sum -> deposit/batch/movement -> request state -> audit/idempotency -> commit. Occupancy is SUM remaining grams, so no mutable duplicated used-capacity column. Allocation approval does not reserve capacity.

Release transaction: authorize + idempotency replay -> verify batch If-Match/current version, request quantity/state and sale intent -> close old-quantity billing segment/invoice item -> conditional stock update (`remaining >= requested AND version = expected`) -> release/movement -> request state -> optional direct sale/intent state -> audit/idempotency -> commit. Verify exactly one row changed, or roll back. Two writers serialize before checking shared capacity. A second connection cannot approve its own stale state as current.

After-withdrawal sale transaction rechecks ownership and SUM sold grams <= release quantity before insert; it does not update the batch. Invoice issue/payment transactions check owner/warehouse consistency, totals, no overpayment, and lifecycle. Billing runs create contiguous nonoverlapping segments and advance billed_until in the same transaction, skip zero-length segments, and invoice each charge once. Provider/market network calls are outside write locks; validated imports commit atomically.

## DDL guarantees versus Java responsibilities

DDL checks local positive/range/enum/type constraints, PK/FK/uniqueness, release-to-withdrawal batch/quantity agreement, one release per withdrawal, one movement per source, and one invoice item per charge. Rate snapshots, ledger and audit are update/delete protected by triggers. Indexes accelerate FK joins/scoped lookups; they do not authorize users.

Future Java use cases must enforce cross-row capacity, ledger/projection reconciliation, accepted<=requested, deposit movement/batch correspondence, customer/staff role/profile consistency, unit/rate/request warehouse agreement, environment compatibility, owner authorization, request transitions, release event-time ordering, immutable executed sale/intake evidence, cumulative sold<=released, owner-confirmed direct-sale intent, invoice/charge owner and amount agreement, invoice lifecycle, sum payments<=total, contiguous billing intervals, canonical timestamps, source/provenance/date agreement, and partial-sale bounds. The temporary validation deliberately proves cross-row capacity is **not** guaranteed by DDL alone. No production claims follow from schema validation.

SQL `UNIQUE(batch_id,starts_at,ends_at)` prevents identical intervals, not arbitrary overlaps; Java must compare against billed_until under write lock. Amount equality between a charge and its invoice item is a Java check. `result_type/result_id` and audit target are generic references, not enforced FKs; only server-generated, verified targets may be stored. Sanitized AI JSON is an immutable input artifact, not authoritative relational master data.

Rate snapshots are grandfathered per batch; new rates affect new deposits. One request->one deposit->one batch, one withdrawal->one release. Paid/refund corrections, transfers, multi-role identities and multi-currency need approved extensions, not ad-hoc row edits.

## Complete table dictionary

The following table/column, PK/FK, index, and constraint inventory is generated from the canonical draft using `python scripts/verify_phase02.py --write-docs`. NULL is permitted only where shown. Columns ending `_at` are UTC instants except named date columns; `_on`, `business_date`, `as_of_date`, and `target_date` are local business dates. Constraints and allowed values are shown verbatim in each DDL block; table purpose describes the business relationship. All FK child columns are covered by explicit indexes or leading PK/UNIQUE indexes.
"""
    parts = [intro]
    for table, purpose in PURPOSES.items():
        columns = conn.execute(f"PRAGMA table_info('{table}')").fetchall()
        fks = conn.execute(f"PRAGMA foreign_key_list('{table}')").fetchall()
        indexes = conn.execute(f"PRAGMA index_list('{table}')").fetchall()
        ddl = conn.execute("SELECT sql FROM sqlite_master WHERE type='table' AND name=?", (table,)).fetchone()[0]
        parts += [f"\n### `{table}`\n\n{purpose}\n\n| Column | SQLite type | Nullable | PK order | Default |\n| --- | --- | --- | --- | --- |\n"]
        for _, name, kind, notnull, default, pk in columns:
            parts.append(f"| `{name}` | {kind} | {'No' if notnull or pk else 'Yes'} | {pk or '-'} | `{default}` |\n")
        parts.append("\nForeign keys: " + ("; ".join(f"`{r[3]}` -> `{r[2]}.{r[4]}` (delete {r[6]})" for r in fks) or "none") + ".\n\n")
        parts.append("Indexes/unique keys:\n\n")
        for ix in indexes:
            cols = ", ".join(r[2] or "expression (see schema.sql)" for r in conn.execute(f"PRAGMA index_info('{ix[1]}')"))
            parts.append(f"- `{ix[1]}`: ({cols}){' UNIQUE' if ix[2] else ''}.\n")
        if not indexes:
            parts.append("- Primary key row identifier only.\n")
        parts.append(f"\nValidation and relationship constraints (canonical DDL):\n\n```sql\n{ddl};\n```\n")
    parts.append("\n## Schema triggers\n\n")
    for name, sql in conn.execute("SELECT name,sql FROM sqlite_master WHERE type='trigger' ORDER BY name"):
        parts.append(f"```sql\n{sql};\n```\n\n")
    return "".join(parts)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write-docs", action="store_true")
    args = parser.parse_args()
    sql = SCHEMA.read_text(encoding="utf-8")
    with tempfile.TemporaryDirectory(prefix="phase02-", dir=ROOT / "scripts") as work:
        db = Path(work) / "design.db"
        conn = sqlite3.connect(db)
        peer = None
        try:
            conn.executescript(sql)
            check_results = validate(conn)
            # Independent writer probe, using the same temporary file.
            peer = sqlite3.connect(db, timeout=0)
            peer.execute("PRAGMA foreign_keys=ON")
            conn.execute("BEGIN IMMEDIATE")
            try:
                peer.execute("BEGIN IMMEDIATE")
            except sqlite3.OperationalError as exc:
                if "locked" not in str(exc).lower():
                    raise
                check_results.append("Second writer blocked while first holds IMMEDIATE transaction")
            else:
                raise AssertionError("Concurrent writer unexpectedly admitted")
            finally:
                conn.rollback()
            peer.execute("BEGIN IMMEDIATE")
            peer.rollback()
            check_results.append("Second writer admitted after first transaction ends")
            doc = dictionary(conn, sql)
        finally:
            if peer is not None:
                peer.close()
            conn.close()
    if args.write_docs:
        doc = doc.replace("\n\n", "\n\nPhases04/05 are verified. Phase06 V004 adds intake/deposit/inventory tables and ordered request history. Deployed movements support DEPOSIT only; the full target design below also describes future RELEASE references. The full design schema is not run at server startup. See [current report](PHASE04_COMPLETION_REPORT.md).\n\n", 1)
        (ROOT / "documentation" / "DATABASE_DESIGN.md").write_text(doc, encoding="utf-8")
        report = "# Phase 02 SQL verification\n\nRechecked " + datetime.now(timezone(timedelta(hours=6))).date().isoformat() + " using Python stdlib sqlite3, SQLite " + sqlite3.sqlite_version + ".\n\n"
        report += "Command: `python scripts/verify_phase02.py --write-docs`. All fixtures are synthetic and existed only in an automatically removed temporary database under `scripts/`. No production records or persisted database were created.\n\n"
        report += f"**{len(check_results)} checks passed; {len(PURPOSES)} tables.**\n\n"
        report += "\n".join(f"- PASS: {item}." for item in check_results)
        report += "\n\nThese checks validate the SQL draft and basic locking/rollback behavior, not future Java services, APIs, authentication, billing formulas, forecasting, or AI. Cross-row rules require later Java transaction tests. Canonical dates and UUID syntax require application validation. Documentation links and diagram/model consistency are reviewed separately in development progress.\n"
        (ROOT / "documentation" / "PHASE02_VERIFICATION.md").write_text(report, encoding="utf-8")
    print(json.dumps({"sqlite_version": sqlite3.sqlite_version, "table_count": len(PURPOSES), "checks_passed": len(check_results), "temporary_database_removed": True, "docs_written": args.write_docs}, indent=2))


if __name__ == "__main__":
    main()
