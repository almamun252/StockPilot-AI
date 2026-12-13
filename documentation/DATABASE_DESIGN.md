# Database design â€” Phase 02 SQL draft

Phases04/05 are verified. Phase06 V004 adds intake/deposit/inventory tables and ordered request history. Deployed movements support DEPOSIT only; the full target design below also describes future RELEASE references. The full design schema is not run at server startup. See [current report](PHASE04_COMPLETION_REPORT.md).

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

### `users`

Accounts, one immutable role, encoded password hash, activation state and session authentication revision.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `email` | TEXT | No | - | `None` |
| `display_name` | TEXT | No | - | `None` |
| `password_hash` | TEXT | No | - | `None` |
| `authentication_version` | INTEGER | No | - | `0` |
| `role` | TEXT | No | - | `None` |
| `status` | TEXT | No | - | `None` |
| `created_at` | TEXT | No | - | `None` |

Foreign keys: none.

Indexes/unique keys:

- `sqlite_autoindex_users_2`: (email) UNIQUE.
- `sqlite_autoindex_users_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `customer_profiles`

Farmer/trader contact profile; product owner identity is its user ID.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `user_id` | TEXT | No | 1 | `None` |
| `phone` | TEXT | No | - | `None` |
| `address` | TEXT | No | - | `None` |

Foreign keys: `user_id` -> `users.id` (delete NO ACTION).

Indexes/unique keys:

- `sqlite_autoindex_customer_profiles_1`: (user_id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE customer_profiles (
    user_id TEXT PRIMARY KEY NOT NULL REFERENCES users(id),
    phone TEXT NOT NULL,
    address TEXT NOT NULL
) STRICT;
```

### `warehouses`

Storage-service facilities with independent operator identity.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `operator_id` | TEXT | No | - | `None` |
| `name` | TEXT | No | - | `None` |
| `location` | TEXT | No | - | `None` |
| `description` | TEXT | No | - | `''` |
| `active` | INTEGER | No | - | `1` |

Foreign keys: `operator_id` -> `users.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_warehouses_operator`: (operator_id).
- `sqlite_autoindex_warehouses_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE warehouses (
    id TEXT PRIMARY KEY NOT NULL,
    operator_id TEXT NOT NULL REFERENCES users(id),
    name TEXT NOT NULL,
    location TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1))
) STRICT;
```

### `warehouse_assignments`

Many-to-many facility access for staff and managers.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `warehouse_id` | TEXT | No | 1 | `None` |
| `user_id` | TEXT | No | 2 | `None` |

Foreign keys: `user_id` -> `users.id` (delete NO ACTION); `warehouse_id` -> `warehouses.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_assignments_user`: (user_id, warehouse_id).
- `sqlite_autoindex_warehouse_assignments_1`: (warehouse_id, user_id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE warehouse_assignments (
    warehouse_id TEXT NOT NULL REFERENCES warehouses(id),
    user_id TEXT NOT NULL REFERENCES users(id),
    PRIMARY KEY (warehouse_id,user_id)
) STRICT;
```

### `storage_units`

Independently registered equipment; nullable facility assignment supports aggregation.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `warehouse_id` | TEXT | Yes | - | `None` |
| `code` | TEXT | No | - | `None` |
| `storage_type` | TEXT | No | - | `None` |
| `min_temperature_centi_c` | INTEGER | No | - | `0` |
| `max_temperature_centi_c` | INTEGER | No | - | `0` |
| `has_airflow` | INTEGER | No | - | `0` |
| `capacity_grams` | INTEGER | No | - | `None` |
| `active` | INTEGER | No | - | `1` |

Foreign keys: `warehouse_id` -> `warehouses.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_units_warehouse_type_active`: (warehouse_id, storage_type, active).
- `ux_unit_code_normalized`: (expression (see schema.sql)) UNIQUE.
- `ix_units_warehouse`: (warehouse_id).
- `sqlite_autoindex_storage_units_2`: (code) UNIQUE.
- `sqlite_autoindex_storage_units_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `product_categories`

Named product classification.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `name` | TEXT | No | - | `None` |
| `active` | INTEGER | No | - | `1` |
| `description` | TEXT | No | - | `''` |

Foreign keys: none.

Indexes/unique keys:

- `ux_category_name_normalized`: (expression (see schema.sql)) UNIQUE.
- `sqlite_autoindex_product_categories_2`: (name) UNIQUE.
- `sqlite_autoindex_product_categories_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE product_categories (
    id TEXT PRIMARY KEY NOT NULL,
    name TEXT NOT NULL UNIQUE,
    active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0,1)),
    description TEXT NOT NULL DEFAULT ''
) STRICT;
```

### `products`

Shared product definitions and acceptable environment/airflow requirements.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `category_id` | TEXT | No | - | `None` |
| `name` | TEXT | No | - | `None` |
| `active` | INTEGER | No | - | `1` |
| `description` | TEXT | No | - | `''` |
| `measurement_unit` | TEXT | No | - | `'KG'` |
| `shelf_life_days` | INTEGER | No | - | `None` |
| `min_temperature_centi_c` | INTEGER | No | - | `None` |
| `max_temperature_centi_c` | INTEGER | No | - | `None` |
| `requires_airflow` | INTEGER | No | - | `None` |

Foreign keys: `category_id` -> `product_categories.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_products_category_active`: (category_id, active).
- `ux_product_name_normalized`: (category_id, expression (see schema.sql)) UNIQUE.
- `ix_products_category`: (category_id).
- `sqlite_autoindex_products_2`: (category_id, name) UNIQUE.
- `sqlite_autoindex_products_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `product_storage_types`

Explicit product-to-storage-mode allowlist.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `product_id` | TEXT | No | 1 | `None` |
| `storage_type` | TEXT | No | 2 | `None` |

Foreign keys: `product_id` -> `products.id` (delete NO ACTION).

Indexes/unique keys:

- `sqlite_autoindex_product_storage_types_1`: (product_id, storage_type) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE product_storage_types (
    product_id TEXT NOT NULL REFERENCES products(id),
    storage_type TEXT NOT NULL CHECK (storage_type IN ('GENERAL','COLD','REFRIGERATED','VENTILATED')),
    PRIMARY KEY (product_id,storage_type)
) STRICT;
```

### `storage_rates`

Immutable dated BDT per-kg base/energy/ventilation rate snapshots.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `storage_unit_id` | TEXT | No | - | `None` |
| `effective_from` | TEXT | No | - | `None` |
| `period` | TEXT | No | - | `None` |
| `base_micros_per_kg` | INTEGER | No | - | `None` |
| `energy_micros_per_kg` | INTEGER | No | - | `None` |
| `ventilation_micros_per_kg` | INTEGER | No | - | `None` |
| `currency` | TEXT | No | - | `'BDT'` |

Foreign keys: `storage_unit_id` -> `storage_units.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_rates_unit_time`: (storage_unit_id, effective_from).
- `sqlite_autoindex_storage_rates_2`: (storage_unit_id, effective_from) UNIQUE.
- `sqlite_autoindex_storage_rates_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `storage_requests`

Owner/product/facility request, subtype origin details, and approval lifecycle.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `owner_id` | TEXT | No | - | `None` |
| `warehouse_id` | TEXT | No | - | `None` |
| `product_id` | TEXT | No | - | `None` |
| `requested_grams` | INTEGER | No | - | `None` |
| `harvest_on` | TEXT | Yes | - | `None` |
| `own_produce` | INTEGER | Yes | - | `None` |
| `supplier_lot_reference` | TEXT | Yes | - | `None` |
| `status` | TEXT | No | - | `None` |
| `submitted_at` | TEXT | No | - | `None` |
| `decided_by` | TEXT | Yes | - | `None` |
| `decision_reason` | TEXT | Yes | - | `None` |
| `notes` | TEXT | No | - | `''` |
| `preferred_storage_type` | TEXT | Yes | - | `None` |
| `estimated_cost_paisa` | INTEGER | Yes | - | `None` |
| `intended_storage_days` | INTEGER | Yes | - | `None` |
| `decided_at` | TEXT | Yes | - | `None` |
| `approval_inspection_id` | TEXT | Yes | - | `None` |

Foreign keys: `approval_inspection_id` -> `intake_inspections.id` (delete NO ACTION); `decided_by` -> `users.id` (delete NO ACTION); `product_id` -> `products.id` (delete NO ACTION); `warehouse_id` -> `warehouses.id` (delete NO ACTION); `owner_id` -> `customer_profiles.user_id` (delete NO ACTION).

Indexes/unique keys:

- `ix_requests_warehouse_status`: (warehouse_id, status).
- `ix_requests_owner_time`: (owner_id, submitted_at).
- `ix_requests_decider`: (decided_by).
- `ix_requests_product`: (product_id).
- `ix_requests_warehouse`: (warehouse_id, status).
- `ix_requests_owner_status`: (owner_id, status).
- `sqlite_autoindex_storage_requests_2`: (id, owner_id, product_id) UNIQUE.
- `sqlite_autoindex_storage_requests_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `storage_request_events`

Append-only ordered storage-request status transitions with actor, reason and timestamp.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `request_id` | TEXT | No | - | `None` |
| `from_status` | TEXT | Yes | - | `None` |
| `to_status` | TEXT | No | - | `None` |
| `actor_id` | TEXT | No | - | `None` |
| `occurred_at` | TEXT | No | - | `None` |
| `reason` | TEXT | No | - | `None` |
| `sequence_number` | INTEGER | No | - | `None` |

Foreign keys: `actor_id` -> `users.id` (delete NO ACTION); `request_id` -> `storage_requests.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_events_request_time`: (request_id, occurred_at).
- `sqlite_autoindex_storage_request_events_2`: (request_id, sequence_number) UNIQUE.
- `sqlite_autoindex_storage_request_events_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE storage_request_events (
 id TEXT PRIMARY KEY NOT NULL, request_id TEXT NOT NULL REFERENCES storage_requests(id),
 from_status TEXT, to_status TEXT NOT NULL CHECK (to_status IN ('SUBMITTED','APPROVED','REJECTED','DEPOSITED','CANCELLED')),
 actor_id TEXT NOT NULL REFERENCES users(id), occurred_at TEXT NOT NULL, reason TEXT NOT NULL,
 sequence_number INTEGER NOT NULL, UNIQUE(request_id,sequence_number)
) STRICT;
```

### `intake_inspections`

Append-only pre-deposit inspection evidence.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `request_id` | TEXT | No | - | `None` |
| `inspector_id` | TEXT | No | - | `None` |
| `inspected_at` | TEXT | No | - | `None` |
| `accepted` | INTEGER | No | - | `None` |
| `temperature_centi_c` | INTEGER | No | - | `None` |
| `condition` | TEXT | No | - | `None` |
| `notes` | TEXT | No | - | `None` |
| `received_grams` | INTEGER | No | - | `None` |
| `inspector_role` | TEXT | No | - | `None` |
| `sequence_number` | INTEGER | No | - | `None` |
| `stage` | TEXT | No | - | `None` |

Foreign keys: `inspector_id` -> `users.id` (delete NO ACTION); `request_id` -> `storage_requests.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_inspections_request_time`: (request_id, inspected_at).
- `ux_inspections_sequence`: (request_id, sequence_number) UNIQUE.
- `ix_intake_inspector`: (inspector_id).
- `ix_intake_request_time`: (request_id, inspected_at).
- `sqlite_autoindex_intake_inspections_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `stock_deposits`

One physical intake per request with initial cost and accepted quantity.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `request_id` | TEXT | No | - | `None` |
| `accepted_grams` | INTEGER | No | - | `None` |
| `initial_cost_paisa` | INTEGER | No | - | `None` |
| `received_by` | TEXT | No | - | `None` |
| `deposited_at` | TEXT | No | - | `None` |
| `inspection_id` | TEXT | No | - | `None` |

Foreign keys: `inspection_id` -> `intake_inspections.id` (delete NO ACTION); `received_by` -> `users.id` (delete NO ACTION); `request_id` -> `storage_requests.id` (delete NO ACTION).

Indexes/unique keys:

- `ux_deposit_inspection`: (inspection_id) UNIQUE.
- `ix_deposits_receiver`: (received_by).
- `sqlite_autoindex_stock_deposits_2`: (request_id) UNIQUE.
- `sqlite_autoindex_stock_deposits_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE stock_deposits (
    id TEXT PRIMARY KEY NOT NULL,
    request_id TEXT NOT NULL UNIQUE REFERENCES storage_requests(id),
    accepted_grams INTEGER NOT NULL CHECK (accepted_grams BETWEEN 1 AND 1000000000000),
    initial_cost_paisa INTEGER NOT NULL CHECK (initial_cost_paisa BETWEEN 0 AND 100000000000000),
    received_by TEXT NOT NULL REFERENCES users(id),
    deposited_at TEXT NOT NULL
, inspection_id TEXT NOT NULL REFERENCES intake_inspections(id)) STRICT;
```

### `storage_batches`

One allocated unit/rate per deposit, remaining-stock projection and billing cursor.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `deposit_id` | TEXT | No | - | `None` |
| `storage_unit_id` | TEXT | No | - | `None` |
| `rate_id` | TEXT | No | - | `None` |
| `expires_on` | TEXT | No | - | `None` |
| `remaining_grams` | INTEGER | No | - | `None` |
| `billed_until` | TEXT | No | - | `None` |
| `version` | INTEGER | No | - | `0` |

Foreign keys: `rate_id` -> `storage_rates.id` (delete NO ACTION); `storage_unit_id` -> `storage_units.id` (delete NO ACTION); `deposit_id` -> `stock_deposits.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_batches_rate`: (rate_id).
- `ix_batches_unit`: (storage_unit_id).
- `sqlite_autoindex_storage_batches_2`: (deposit_id) UNIQUE.
- `sqlite_autoindex_storage_batches_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `quality_inspections`

Periodic batch condition, temperature and shelf-life observations.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `batch_id` | TEXT | No | - | `None` |
| `inspector_id` | TEXT | No | - | `None` |
| `inspected_at` | TEXT | No | - | `None` |
| `temperature_centi_c` | INTEGER | No | - | `None` |
| `condition` | TEXT | No | - | `None` |
| `remaining_shelf_days` | INTEGER | No | - | `None` |
| `notes` | TEXT | No | - | `None` |

Foreign keys: `inspector_id` -> `users.id` (delete NO ACTION); `batch_id` -> `storage_batches.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_quality_inspector`: (inspector_id).
- `ix_quality_batch_time`: (batch_id, inspected_at).
- `sqlite_autoindex_quality_inspections_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `withdrawal_requests`

Single-batch quantity requests with approval state; no stock reservation.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `batch_id` | TEXT | No | - | `None` |
| `requested_by` | TEXT | No | - | `None` |
| `quantity_grams` | INTEGER | No | - | `None` |
| `status` | TEXT | No | - | `None` |
| `requested_at` | TEXT | No | - | `None` |
| `approved_by` | TEXT | Yes | - | `None` |
| `decision_reason` | TEXT | Yes | - | `None` |

Foreign keys: `approved_by` -> `users.id` (delete NO ACTION); `requested_by` -> `users.id` (delete NO ACTION); `batch_id` -> `storage_batches.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_withdrawals_approver`: (approved_by).
- `ix_withdrawals_requester`: (requested_by).
- `ix_withdrawals_batch_status`: (batch_id, status).
- `sqlite_autoindex_withdrawal_requests_2`: (id, batch_id, quantity_grams) UNIQUE.
- `sqlite_autoindex_withdrawal_requests_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `stock_releases`

One completed physical release per withdrawal, linked by composite quantity/batch identity.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `withdrawal_id` | TEXT | No | - | `None` |
| `batch_id` | TEXT | No | - | `None` |
| `quantity_grams` | INTEGER | No | - | `None` |
| `released_by` | TEXT | No | - | `None` |
| `released_at` | TEXT | No | - | `None` |

Foreign keys: `withdrawal_id` -> `withdrawal_requests.id` (delete NO ACTION); `batch_id` -> `withdrawal_requests.batch_id` (delete NO ACTION); `quantity_grams` -> `withdrawal_requests.quantity_grams` (delete NO ACTION); `released_by` -> `users.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_releases_staff`: (released_by).
- `ix_releases_batch`: (batch_id).
- `sqlite_autoindex_stock_releases_3`: (id, batch_id, quantity_grams) UNIQUE.
- `sqlite_autoindex_stock_releases_2`: (withdrawal_id) UNIQUE.
- `sqlite_autoindex_stock_releases_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `stock_movements`

Immutable deposit/release ledger; exactly-once source references.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `batch_id` | TEXT | No | - | `None` |
| `kind` | TEXT | No | - | `None` |
| `deposit_id` | TEXT | Yes | - | `None` |
| `release_id` | TEXT | Yes | - | `None` |
| `quantity_grams` | INTEGER | No | - | `None` |
| `occurred_at` | TEXT | No | - | `None` |

Foreign keys: `release_id` -> `stock_releases.id` (delete NO ACTION); `batch_id` -> `stock_releases.batch_id` (delete NO ACTION); `quantity_grams` -> `stock_releases.quantity_grams` (delete NO ACTION); `deposit_id` -> `stock_deposits.id` (delete NO ACTION); `batch_id` -> `storage_batches.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_movements_batch_time`: (batch_id, occurred_at).
- `sqlite_autoindex_stock_movements_3`: (release_id) UNIQUE.
- `sqlite_autoindex_stock_movements_2`: (deposit_id) UNIQUE.
- `sqlite_autoindex_stock_movements_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `invoices`

Owner/facility invoice aggregate header; payment state is derived, not duplicated.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `owner_id` | TEXT | No | - | `None` |
| `warehouse_id` | TEXT | No | - | `None` |
| `status` | TEXT | No | - | `None` |
| `currency` | TEXT | No | - | `'BDT'` |
| `issued_at` | TEXT | Yes | - | `None` |
| `due_on` | TEXT | Yes | - | `None` |
| `created_at` | TEXT | No | - | `None` |

Foreign keys: `warehouse_id` -> `warehouses.id` (delete NO ACTION); `owner_id` -> `customer_profiles.user_id` (delete NO ACTION).

Indexes/unique keys:

- `ix_invoices_warehouse`: (warehouse_id).
- `ix_invoices_owner`: (owner_id, status).
- `sqlite_autoindex_invoices_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `storage_charges`

Closed quantity/time billing segments, referenced once by invoice items.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `batch_id` | TEXT | No | - | `None` |
| `starts_at` | TEXT | No | - | `None` |
| `ends_at` | TEXT | No | - | `None` |
| `quantity_grams` | INTEGER | No | - | `None` |
| `amount_paisa` | INTEGER | No | - | `None` |

Foreign keys: `batch_id` -> `storage_batches.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_charges_batch_time`: (batch_id, starts_at).
- `sqlite_autoindex_storage_charges_2`: (batch_id, starts_at, ends_at) UNIQUE.
- `sqlite_autoindex_storage_charges_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `invoice_items`

Exclusively owned invoice lines for storage or explicit handling fees.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `invoice_id` | TEXT | No | - | `None` |
| `charge_id` | TEXT | Yes | - | `None` |
| `batch_id` | TEXT | Yes | - | `None` |
| `description` | TEXT | No | - | `None` |
| `amount_paisa` | INTEGER | No | - | `None` |
| `kind` | TEXT | No | - | `None` |

Foreign keys: `batch_id` -> `storage_batches.id` (delete NO ACTION); `charge_id` -> `storage_charges.id` (delete NO ACTION); `invoice_id` -> `invoices.id` (delete CASCADE).

Indexes/unique keys:

- `ix_items_batch`: (batch_id).
- `ix_items_invoice`: (invoice_id).
- `sqlite_autoindex_invoice_items_2`: (charge_id) UNIQUE.
- `sqlite_autoindex_invoice_items_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `invoice_payments`

Warehouse receipt records; not customer product-sale revenue.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `invoice_id` | TEXT | No | - | `None` |
| `amount_paisa` | INTEGER | No | - | `None` |
| `received_by` | TEXT | No | - | `None` |
| `receipt_reference` | TEXT | No | - | `None` |
| `paid_at` | TEXT | No | - | `None` |

Foreign keys: `received_by` -> `users.id` (delete NO ACTION); `invoice_id` -> `invoices.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_payments_receiver`: (received_by).
- `ix_payments_invoice`: (invoice_id).
- `sqlite_autoindex_invoice_payments_2`: (receipt_reference) UNIQUE.
- `sqlite_autoindex_invoice_payments_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE invoice_payments (
    id TEXT PRIMARY KEY NOT NULL,
    invoice_id TEXT NOT NULL REFERENCES invoices(id),
    amount_paisa INTEGER NOT NULL CHECK (amount_paisa BETWEEN 1 AND 100000000000000),
    received_by TEXT NOT NULL REFERENCES users(id),
    receipt_reference TEXT NOT NULL UNIQUE,
    paid_at TEXT NOT NULL
) STRICT;
```

### `sale_intents`

Owner-confirmed immutable terms for later staff-executed direct warehouse sales.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `withdrawal_id` | TEXT | No | - | `None` |
| `submitted_by` | TEXT | No | - | `None` |
| `status` | TEXT | No | - | `None` |
| `revenue_paisa` | INTEGER | No | - | `None` |
| `transport_paisa` | INTEGER | No | - | `None` |
| `other_cost_paisa` | INTEGER | No | - | `None` |
| `buyer_reference` | TEXT | No | - | `None` |
| `submitted_at` | TEXT | No | - | `None` |

Foreign keys: `submitted_by` -> `customer_profiles.user_id` (delete NO ACTION); `withdrawal_id` -> `withdrawal_requests.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_intents_submitter`: (submitted_by).
- `sqlite_autoindex_sale_intents_2`: (withdrawal_id) UNIQUE.
- `sqlite_autoindex_sale_intents_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `sales_transactions`

Completed sales consuming released quantities, never independently deducting inventory.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `release_id` | TEXT | No | - | `None` |
| `sale_intent_id` | TEXT | Yes | - | `None` |
| `origin` | TEXT | No | - | `None` |
| `quantity_grams` | INTEGER | No | - | `None` |
| `revenue_paisa` | INTEGER | No | - | `None` |
| `transport_paisa` | INTEGER | No | - | `None` |
| `other_cost_paisa` | INTEGER | No | - | `None` |
| `sold_at` | TEXT | No | - | `None` |
| `recorded_by` | TEXT | No | - | `None` |
| `buyer_reference` | TEXT | No | - | `None` |

Foreign keys: `recorded_by` -> `users.id` (delete NO ACTION); `sale_intent_id` -> `sale_intents.id` (delete NO ACTION); `release_id` -> `stock_releases.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_sales_recorder`: (recorded_by).
- `ix_sales_release`: (release_id).
- `sqlite_autoindex_sales_transactions_2`: (sale_intent_id) UNIQUE.
- `sqlite_autoindex_sales_transactions_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `market_sources`

Source references and license/provenance notes, no provider secrets.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `name` | TEXT | No | - | `None` |
| `source_reference` | TEXT | No | - | `None` |
| `license_notes` | TEXT | No | - | `None` |

Foreign keys: none.

Indexes/unique keys:

- `sqlite_autoindex_market_sources_2`: (name) UNIQUE.
- `sqlite_autoindex_market_sources_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE market_sources (
    id TEXT PRIMARY KEY NOT NULL,
    name TEXT NOT NULL UNIQUE,
    source_reference TEXT NOT NULL,
    license_notes TEXT NOT NULL
) STRICT;
```

### `market_price_records`

Dated actual/simulated BDT/kg observations, separate from predictions.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `product_id` | TEXT | No | - | `None` |
| `source_id` | TEXT | No | - | `None` |
| `market_name` | TEXT | No | - | `None` |
| `business_date` | TEXT | No | - | `None` |
| `provenance` | TEXT | No | - | `None` |
| `price_micros_per_kg` | INTEGER | No | - | `None` |
| `currency` | TEXT | No | - | `'BDT'` |
| `collected_at` | TEXT | No | - | `None` |

Foreign keys: `source_id` -> `market_sources.id` (delete NO ACTION); `product_id` -> `products.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_prices_source`: (source_id).
- `ix_prices_product_market_date`: (product_id, market_name, business_date, provenance).
- `sqlite_autoindex_market_price_records_2`: (product_id, source_id, market_name, business_date, provenance) UNIQUE.
- `sqlite_autoindex_market_price_records_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `price_forecasts`

Statistical prediction, evaluation metadata, and provenance of inputs.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `product_id` | TEXT | No | - | `None` |
| `market_name` | TEXT | No | - | `None` |
| `input_provenance` | TEXT | No | - | `None` |
| `method` | TEXT | No | - | `None` |
| `generated_at` | TEXT | No | - | `None` |
| `as_of_date` | TEXT | No | - | `None` |
| `target_date` | TEXT | No | - | `None` |
| `sample_count` | INTEGER | No | - | `None` |
| `predicted_micros_per_kg` | INTEGER | No | - | `None` |
| `backtest_mae_micros` | INTEGER | Yes | - | `None` |

Foreign keys: `product_id` -> `products.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_forecasts_product_date`: (product_id, target_date).
- `sqlite_autoindex_price_forecasts_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `forecast_inputs`

Exact observation membership for reproducible forecasts.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `forecast_id` | TEXT | No | 1 | `None` |
| `price_record_id` | TEXT | No | 2 | `None` |

Foreign keys: `price_record_id` -> `market_price_records.id` (delete NO ACTION); `forecast_id` -> `price_forecasts.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_forecast_inputs_price`: (price_record_id).
- `sqlite_autoindex_forecast_inputs_1`: (forecast_id, price_record_id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE forecast_inputs (
    forecast_id TEXT NOT NULL REFERENCES price_forecasts(id),
    price_record_id TEXT NOT NULL REFERENCES market_price_records(id),
    PRIMARY KEY (forecast_id,price_record_id)
) STRICT;
```

### `ai_recommendations`

Advisory output/fallback with sanitized input snapshot and batch version.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `batch_id` | TEXT | No | - | `None` |
| `forecast_id` | TEXT | Yes | - | `None` |
| `provider` | TEXT | No | - | `None` |
| `model_name` | TEXT | Yes | - | `None` |
| `outcome` | TEXT | No | - | `None` |
| `status` | TEXT | No | - | `None` |
| `input_batch_version` | INTEGER | No | - | `None` |
| `suggested_grams` | INTEGER | Yes | - | `None` |
| `explanation` | TEXT | No | - | `None` |
| `input_snapshot_json` | TEXT | No | - | `None` |
| `generated_at` | TEXT | No | - | `None` |

Foreign keys: `forecast_id` -> `price_forecasts.id` (delete NO ACTION); `batch_id` -> `storage_batches.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_recommendations_forecast`: (forecast_id).
- `ix_recommendations_batch_time`: (batch_id, generated_at).
- `sqlite_autoindex_ai_recommendations_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `notifications`

In-app per-user alerts and read state.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `recipient_id` | TEXT | No | - | `None` |
| `batch_id` | TEXT | Yes | - | `None` |
| `kind` | TEXT | No | - | `None` |
| `message` | TEXT | No | - | `None` |
| `created_at` | TEXT | No | - | `None` |
| `read_at` | TEXT | Yes | - | `None` |

Foreign keys: `batch_id` -> `storage_batches.id` (delete NO ACTION); `recipient_id` -> `users.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_notifications_batch`: (batch_id).
- `ix_notifications_recipient_time`: (recipient_id, created_at).
- `sqlite_autoindex_notifications_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
CREATE TABLE notifications (
    id TEXT PRIMARY KEY NOT NULL,
    recipient_id TEXT NOT NULL REFERENCES users(id),
    batch_id TEXT REFERENCES storage_batches(id),
    kind TEXT NOT NULL CHECK (kind IN ('QUALITY','BILLING','INVENTORY','MARKET','SYSTEM')),
    message TEXT NOT NULL,
    created_at TEXT NOT NULL,
    read_at TEXT
) STRICT;
```

### `idempotency_requests`

Committed actor/operation/key/hash results for retry deduplication.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `actor_id` | TEXT | No | - | `None` |
| `operation` | TEXT | No | - | `None` |
| `request_key` | TEXT | No | - | `None` |
| `request_hash` | TEXT | No | - | `None` |
| `result_type` | TEXT | No | - | `None` |
| `result_id` | TEXT | No | - | `None` |
| `created_at` | TEXT | No | - | `None` |

Foreign keys: `actor_id` -> `users.id` (delete NO ACTION).

Indexes/unique keys:

- `sqlite_autoindex_idempotency_requests_2`: (actor_id, operation, request_key) UNIQUE.
- `sqlite_autoindex_idempotency_requests_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

### `audit_events`

Immutable safe actor/operation/target history; no passwords, tokens, or keys.

| Column | SQLite type | Nullable | PK order | Default |
| --- | --- | --- | --- | --- |
| `id` | TEXT | No | 1 | `None` |
| `actor_id` | TEXT | No | - | `None` |
| `operation` | TEXT | No | - | `None` |
| `entity_type` | TEXT | No | - | `None` |
| `entity_id` | TEXT | No | - | `None` |
| `occurred_at` | TEXT | No | - | `None` |
| `correlation_id` | TEXT | No | - | `None` |
| `summary` | TEXT | No | - | `None` |

Foreign keys: `actor_id` -> `users.id` (delete NO ACTION).

Indexes/unique keys:

- `ix_audit_entity`: (entity_type, entity_id, occurred_at).
- `ix_audit_actor_time`: (actor_id, occurred_at).
- `sqlite_autoindex_audit_events_1`: (id) UNIQUE.

Validation and relationship constraints (canonical DDL):

```sql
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
```

## Schema triggers

```sql
CREATE TRIGGER audit_no_delete BEFORE DELETE ON audit_events
BEGIN SELECT RAISE(ABORT,'Audit events are retained'); END;
```

```sql
CREATE TRIGGER audit_no_update BEFORE UPDATE ON audit_events
BEGIN SELECT RAISE(ABORT,'Audit events are immutable'); END;
```

```sql
CREATE TRIGGER batch_capacity_guard BEFORE INSERT ON storage_batches BEGIN
 SELECT CASE WHEN NEW.remaining_grams != (SELECT accepted_grams FROM stock_deposits WHERE id=NEW.deposit_id)
 THEN RAISE(ABORT,'Initial batch quantity must match deposit') END;
 SELECT CASE WHEN NEW.remaining_grams+COALESCE((SELECT SUM(remaining_grams) FROM storage_batches WHERE storage_unit_id=NEW.storage_unit_id),0)
 > (SELECT capacity_grams FROM storage_units WHERE id=NEW.storage_unit_id)
 THEN RAISE(ABORT,'Storage capacity exceeded') END;
 SELECT CASE WHEN (SELECT storage_unit_id FROM storage_rates WHERE id=NEW.rate_id) != NEW.storage_unit_id
 THEN RAISE(ABORT,'Rate unit mismatch') END;
END;
```

```sql
CREATE TRIGGER batch_no_quantity_edit BEFORE UPDATE ON storage_batches WHEN
 NEW.remaining_grams!=OLD.remaining_grams OR NEW.deposit_id!=OLD.deposit_id OR NEW.storage_unit_id!=OLD.storage_unit_id OR NEW.rate_id!=OLD.rate_id
 BEGIN SELECT RAISE(ABORT,'Phase06 batch quantities and identities are immutable'); END;
```

```sql
CREATE TRIGGER batches_no_delete BEFORE DELETE ON storage_batches BEGIN SELECT RAISE(ABORT,'Batch history is retained'); END;
```

```sql
CREATE TRIGGER deposit_link_guard BEFORE INSERT ON stock_deposits BEGIN
 SELECT CASE WHEN (SELECT request_id FROM intake_inspections WHERE id=NEW.inspection_id)!=NEW.request_id
 OR (SELECT accepted FROM intake_inspections WHERE id=NEW.inspection_id)!=1
 OR (SELECT received_grams FROM intake_inspections WHERE id=NEW.inspection_id)!=NEW.accepted_grams
 OR NEW.accepted_grams>(SELECT requested_grams FROM storage_requests WHERE id=NEW.request_id)
 THEN RAISE(ABORT,'Deposit receipt mismatch') END;
END;
```

```sql
CREATE TRIGGER intake_inspections_no_delete BEFORE DELETE ON intake_inspections BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
```

```sql
CREATE TRIGGER intake_inspections_no_update BEFORE UPDATE ON intake_inspections BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
```

```sql
CREATE TRIGGER movement_link_guard BEFORE INSERT ON stock_movements BEGIN
 SELECT CASE WHEN NEW.deposit_id!=(SELECT deposit_id FROM storage_batches WHERE id=NEW.batch_id)
 OR NEW.quantity_grams!=(SELECT accepted_grams FROM stock_deposits WHERE id=NEW.deposit_id)
 THEN RAISE(ABORT,'Movement deposit mismatch') END;
END;
```

```sql
CREATE TRIGGER movements_no_delete BEFORE DELETE ON stock_movements
BEGIN SELECT RAISE(ABORT,'Stock movements are retained'); END;
```

```sql
CREATE TRIGGER movements_no_update BEFORE UPDATE ON stock_movements
BEGIN SELECT RAISE(ABORT,'Stock movements are immutable'); END;
```

```sql
CREATE TRIGGER requests_no_delete BEFORE DELETE ON storage_requests BEGIN SELECT RAISE(ABORT,'Request history is retained'); END;
```

```sql
CREATE TRIGGER stock_deposits_no_delete BEFORE DELETE ON stock_deposits BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
```

```sql
CREATE TRIGGER stock_deposits_no_update BEFORE UPDATE ON stock_deposits BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
```

```sql
CREATE TRIGGER stock_movements_no_delete BEFORE DELETE ON stock_movements BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
```

```sql
CREATE TRIGGER stock_movements_no_update BEFORE UPDATE ON stock_movements BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
```

```sql
CREATE TRIGGER storage_rates_no_delete BEFORE DELETE ON storage_rates
BEGIN SELECT RAISE(ABORT,'Rate snapshots are retained'); END;
```

```sql
CREATE TRIGGER storage_rates_no_update BEFORE UPDATE ON storage_rates
BEGIN SELECT RAISE(ABORT,'Rate snapshots are immutable'); END;
```

```sql
CREATE TRIGGER storage_request_events_no_delete BEFORE DELETE ON storage_request_events BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
```

```sql
CREATE TRIGGER storage_request_events_no_update BEFORE UPDATE ON storage_request_events BEGIN SELECT RAISE(ABORT,'Retained immutable intake history'); END;
```

```sql
CREATE TRIGGER unit_capacity_guard BEFORE UPDATE OF capacity_grams ON storage_units BEGIN
 SELECT CASE WHEN NEW.capacity_grams<COALESCE((SELECT SUM(remaining_grams) FROM storage_batches WHERE storage_unit_id=OLD.id),0)
 THEN RAISE(ABORT,'Capacity below physical occupancy') END;
END;
```

## Phase07 migration V005

Adds invoices, storage_charges, invoice_items, invoice_payments, quality_inspections, notifications and billing_runs (24 deployed business tables plus schema_migrations). V001-V004 are unchanged; production targets5. The full reference schema has33 planned tables, including future workflows.

New metadata: invoice billing_run_id/issued_by; observed damaged grams, review_on and per-batch quality sequence; notification event/entity/dedupe/resolution. Money is INTEGER paisa; quality quantities remain INTEGER grams. Cursor/interval triggers require contiguous nonoverlapping segments, immutable unique charge allocation and legitimate issuance. Payment triggers prevent pre-issue receipts and overpayment; unique receipt references and IMMEDIATE transactions serialize competing payments. Issued invoice/item/payment/charge/inspection rows are retained. Notification recipient+event keys deduplicate alerts; full settlement resolves outstanding notices.

V005 has no stock adjustment table or movement kind; V004 quantity guards remain intact because disposal/loss policy is not approved. Application snapshots reconstruct original Java domain composition; persistent IDs/history are not rewritten. Full regression and schema/document reconciliation are pending the user's verification/Phase13 review.

## Phase08 migration V006

Production CURRENT_VERSION=6. V006__withdrawals_and_sales.sql adds withdrawal_requests, withdrawal_events, stock_releases, sale_intents and sales_transactions; it extends stock_movements to DEPOSIT/RELEASE while copying every prior deposit movement. V001-V005 remain unchanged. Existing checksum-verified databases upgrade transactionally; no reset or full reference-schema execution is involved. Deployed migrations are authoritative; database/schema.sql remains the earlier broader design draft, not an exact deployed-schema dump.

Withdrawals retain owner-derived association, approved quantity/time and immutable decision history. Releases retain unique withdrawal, pre-update batch version, resulting grams and allocated initial/storage paisa. Sales retain release, optional direct intent, immutable actual terms, allocated initial/storage paisa and per-release sequence. Quantities use INTEGER grams and money INTEGER paisa; no REAL arithmetic is introduced.

IMMEDIATE transactions encompass billing segment, release, guarded remaining/version/cursor update, movement, request/intent state, direct sale, audit and receipt. Occupancy remains SUM(storage_batches.remaining_grams). Unique batch/version and withdrawal/release links, aggregate sale quantity/cost guards, source-link checks and immutable financial/movement/event triggers protect races. Direct-sale terms must match the pending owner intent and physical release. V004's quantity guard is replaced only by a release-backed decrease guard. V005 segment, cursor, invoice, payment and retention guards remain enforced.

BatchDomainLoader replays original intake, charges, releases and ordered sales through unchanged core objects, verifies retained cost/quantity/cursor evidence and never writes transient IDs back to history. Invoice item persistence resolves reconstructed charges by unique batch/start/end identity. Historical reconstruction accommodates a later reduced unit capacity; current capacity enforcement still uses persisted values. Invoiced storage is allocated as an expense once, not deducted again as a payment. Confirmed disposal and handling allocation await explicit policy.

## Phase09 V007 market persistence - UNVERIFIED

V007__market_data_and_forecasts.sql adds market_locations, market_observations, market_imports, market_import_errors, market_forecasts and market_forecast_inputs. Production CURRENT_VERSION=7; V001-V006 are untouched. No existing database was opened/migrated during Phase09. Versioned migrations remain authoritative; the broad design draft is not executed.

Observation prices are exact INTEGER micro-BDT per normalized KG, compatible with core scale6 rates/market records; final scenario money uses scale2 paisa rounding. Product/market/type/provenance/date form a unique active observation key. Only attributed ACTIVE-to-RETRACTED updates are permitted; original price/source/identity remain immutable. Retraction permits a new corrected active observation without destroying evidence. Market identities, import results/errors, forecasts and input links are retained and immutable.

Forecast rows retain generation time, historical cutoff/target, algorithm, window/horizon/ratio, price type, provenance, predicted price, creator and NOT_EVALUATED status. Input links retain exactly the observation IDs consumed. Later observation retraction flags affected forecast views rather than rewriting historical output. Foreign keys and series-link guards prohibit mixed product/market/type/provenance or post-cutoff inputs. Existing IMMEDIATE transactions encompass mutations, audit and idempotent receipts. CSV imports persist only hash, counts and bounded row errors; uploads are not saved to user-selected paths. No REAL money, external API tables, generated datasets or evaluation accuracy values were introduced.

## Phase10 V008 advisor persistence - UNVERIFIED

V008__advisor_recommendations.sql adds advisor_contexts, advisor_context_forecasts, advisor_recommendations, advisor_jobs and advisor_usage. CURRENT_VERSION=8; V001-V007 remain unchanged and no database was opened/migrated for verification in this phase.

Contexts retain owner/batch, canonical request, sanitized fact snapshot/hash and exact forecast references. Immutable recommendations retain action/scenario/review date/decimal partial quantity, validated reason codes/rendered explanation, provider/model/language, origin/provider status, timestamps/TTL and UNVERIFIED_PENDING_PHASE12. No API key, raw prompt, customer contact or raw provider body is stored. Context facts explicitly label actual observations, calculated forecasts, potential profit and unverified limitations.

Short IMMEDIATE preparation transactions enforce actor/key uniqueness, single pending equivalent context and quota reservations. HTTP occurs after commit. A separate transaction reauthorizes actor and authentication revision, recomputes context, appends a result, completes the job and writes audit/idempotent receipt. State changes invalidate advice rather than rewriting history. Jobs may move only PENDING-to-COMPLETED/ABANDONED; context/recommendation/forecast-link/usage rows are immutable. Indexed time-based reserved usage persists across process restarts and bounds concurrent callers. Expired pending reservations are retained conservatively, not refunded as if a provider definitely did not charge. Latest/history ordering uses generation time then insertion order for same-second results. Existing money, inventory, rate and transaction tables are untouched.


## Phase12 migration V009

V001–V008 remain immutable. CURRENT_VERSION is9. V009 adds owner-keyed `user_ai_settings` (AES-GCM ciphertext, revision, update/test state), immutable single-row `credential_key_metadata` (SHA256 master-key identity only), and `user_ai_connection_tests` (owner/revision/time/safe status for quotas). Credential removal sets ciphertext to NULL and advances revision; audit/history survive. No plaintext key or master secret is stored in SQLite. Ciphertext authenticates the owner as additional data and uses a random nonce per write.

The master key is supplied externally or generated once in owner-protected local storage outside the repository. It must accompany secure database recovery; automatic replacement/rotation is prohibited. Invalid/missing/wrong master keys return a safe storage error. Backups, logs and isolated browser/test databases remain ignored. Fresh initialization, populated V008 upgrade, restart persistence, migration checksum preservation and `PRAGMA foreign_key_check` are exercised by Phase12 integration tests.


## V010 — owned storage and care

At the V010 checkpoint the migration target was **10**; the current target is **11**. V001–V009 are unchanged and checksum-verified. V010 adds `warehouse_ownership`, `personal_locations`, `owned_inventory`, `owned_conditions`, `owned_expenses`, `owned_sales`, `owned_movements`, `warehouse_expenses`, `v3_projections`, `v3_ai_jobs` and `v3_notifications`. Existing third-party tables and records remain unchanged.

Owned inventory belongs to one user and exactly one personal location or commercial storage unit (exclusive foreign keys). Quantity is integer grams; money is integer paisa; selling price is integer micro-BDT; optional temperature/humidity use nullable centi-units. Unknown values are never silently zero. Remaining cost pools conserve residual paisa through partial/final sales. Expense allocations apply to remaining stock; incomplete historic profit is not silently rewritten. New observation, expense, sale, movement and projection history is immutable.

Explicit warehouse ownership references an existing user/facility. Operational access also requires a current active manager assignment. Customer stock ownership is unchanged. Occupancy adds owned remaining grams to registered storage batches, including checks when receiving customer deposits and when changing unit capacity/configuration.

Warehouse expenses record paid operating outflows only. Product investment, product sales and customer-owned product values do not enter warehouse storage revenue. Projections are separate immutable snapshots; care jobs retain context/language/source/status and bounded provider usage. Alerts have a uniqueness key to prevent duplicate condition notifications. No API credentials are added to these tables.

An isolated populated V009 fixture upgrades to V010 with its original batch and foreign-key integrity intact. Existing demo data is migrated structurally without reseeding; only fresh initialization or the existing explicitly confirmed protected reset supplies V3 example records.


## V011 / Android schema 2 — market intelligence

V001–V010 remain unchanged. V011 rebuilds only the role-constrained user table and observation constraint table, copying all columns/IDs and restoring observation indexes/retention triggers. Connection-local foreign-key enforcement is restored after a full integrity check. User passwords, revisions, sessions and referencing records remain intact. The ACTUAL flag no longer asserts independent verification: reported status and demo context are separate.

New tables: `catalog_localizations`, `market_assignments`, `market_reports`, immutable `market_report_events`, `market_reporting_receipts`, `market_seed_members`, `market_seed_versions`. Published report values are protected from overwrites. Money/price precision remains integer micro-BDT and Java BigDecimal. A partial unique index enforces one active observation per product/market/type/provenance/date; compound indexes support latest/history queries. Candidates and unavailable reports do not invent effective numerical values.

Android 1 → 2 retains generic entities and indexes old/new observations in a dedicated SQLite table. Explicit demo markers gate the additive generator; prepared/batched inserts and one transaction avoid duplicate dates or overwritten observations. New generated coverage is 24 × 30 × 180 × 2 = 259,200 daily slots. Existing overlapping observations win; older/custom history can add records beyond that matrix. Restart markers prevent regeneration. No normal development or production database receives demo seeds. Protected reset remains a separate explicit operation.

Name references (names/regions only; **no prices were copied**, and no participation is implied): [Dhaka DAM](https://objectstorage.ap-dcc-gazipur-1.oraclecloud15.com/n/axvjbnqprylg/b/V2Ministry/o/office-dam/2024/12/47046fda55b74a31820edc5c96edb838.pdf), [Chattogram DAM](https://file-chittagong.portal.gov.bd/uploads/b33f623e-d8ee-4a89-aca5-1af4f88e8b0b/67d/bad/182/67dbad1828f73453624307.pdf), [Mymensingh DAM](https://file-mymensingh.portal.gov.bd/uploads/c8de84e4-af5a-4a4a-99ba-4927072a69d2/67c/577/548/67c577548ef05501339369.pdf), [Dinajpur municipality](https://www.dinajpurmunicipality.gov.bd/wp-content/uploads/2025/04/pouro-lease-notice-2.pdf), [Rangpur government](https://file-rangpur.portal.gov.bd/media/c6b90fe2-1b16-4be2-96e8-46a84f4196bc/uploaded-files/Rangpur%20Sadar.pdf), [Baneshwar BSS](https://www.bssnews.net/district/391920), [Bogura](https://jagoronnews.com/agriculture/15621/), [Tangail](https://www.jugantor.com/tp-bangla-face/434849), [Jashore](https://www.prothomalo.com/bangladesh/district/ov9nxdzqr8).

V6: immutable V001–V011 remain unchanged. V012 adds MARKET_ADMIN to the user-role constraint and local maintenance receipts. A backup precedes conservative seed cleanup; audit history, idempotency receipts and source metadata remain retained. Android schema 3 uses immutable fixture IDs plus full original-value matching, preserving any connected user/modified activity. Maintenance runs once and never resets SQLite.
