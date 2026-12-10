# Phase 02 SQL verification

Rechecked 2026-12-11 using Python stdlib sqlite3, SQLite 3.49.1.

Command: `python scripts/verify_phase02.py --write-docs`. All fixtures are synthetic and existed only in an automatically removed temporary database under `scripts/`. No production records or persisted database were created.

**39 checks passed; 31 tables.**

- PASS: Foreign keys enabled.
- PASS: Empty schema integrity_check.
- PASS: All designed tables present.
- PASS: Valid synthetic relational graph accepted.
- PASS: Case-insensitive unique email.
- PASS: Role allowlist.
- PASS: Foreign key rejects unknown owner.
- PASS: Positive unit capacity.
- PASS: STRICT integer quantity rejects fractional grams.
- PASS: Negative stock prohibited.
- PASS: Negative money prohibited.
- PASS: Non-BDT currency prohibited.
- PASS: Issued invoice requires issue instant.
- PASS: Draft invoice can be voided without inventing issue instant.
- PASS: Temperature range ordered.
- PASS: Rate snapshot update rejected.
- PASS: Rate snapshot deletion rejected.
- PASS: Stock ledger update rejected.
- PASS: Stock ledger deletion rejected.
- PASS: Audit update rejected.
- PASS: Audit deletion rejected.
- PASS: Deposit source cannot be recorded twice.
- PASS: One deposit per request.
- PASS: One release per withdrawal.
- PASS: Release batch/quantity must match withdrawal.
- PASS: Charge interval must be positive.
- PASS: Charge cannot appear on two invoice items.
- PASS: Storage invoice item requires its batch reference.
- PASS: Draft invoice deletion cascades exclusively owned items.
- PASS: Committed idempotency key unique per actor/operation.
- PASS: Direct sale requires intent.
- PASS: Recommendation fallback cannot claim HOLD.
- PASS: Recommendation snapshot must be valid JSON.
- PASS: Failed transaction rolls back earlier stock update.
- PASS: Cross-row capacity/deposit ceiling requires future Java checks (DDL alone accepts probe).
- PASS: Final foreign_key_check.
- PASS: Final integrity_check.
- PASS: Second writer blocked while first holds IMMEDIATE transaction.
- PASS: Second writer admitted after first transaction ends.

These checks validate the SQL draft and basic locking/rollback behavior, not future Java services, APIs, authentication, billing formulas, forecasting, or AI. Cross-row rules require later Java transaction tests. Canonical dates and UUID syntax require application validation. Documentation links and diagram/model consistency are reviewed separately in development progress.
