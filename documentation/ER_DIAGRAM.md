# Entity relationship diagrams

Status: **proposed relational design**, matching [schema.sql](../database/schema.sql). Column types, constraints, indexes, and FK actions are exhaustively listed in [database design](DATABASE_DESIGN.md). Diagrams use crow's-foot cardinality: `||` exactly one, `o|` zero/one, `o{` zero/many; parent existence does not require a child record. Derived ownership is a join, not a second owner column.

## Identity, facilities, intake and inventory

```mermaid
erDiagram
    users ||--o| customer_profiles : has
    users ||--o{ warehouses : operates
    users ||--o{ warehouse_assignments : receives
    warehouses ||--o{ warehouse_assignments : scopes
    warehouses o|--o{ storage_units : assigns
    product_categories ||--o{ products : classifies
    products ||--o{ product_storage_types : permits
    storage_units ||--o{ storage_rates : versions
    customer_profiles ||--o{ storage_requests : owns
    warehouses ||--o{ storage_requests : receives
    products ||--o{ storage_requests : describes
    users o|--o{ storage_requests : decides
    storage_requests ||--o{ intake_inspections : inspected
    users ||--o{ intake_inspections : inspects
    storage_requests ||--o| stock_deposits : fulfilled
    users ||--o{ stock_deposits : receives
    stock_deposits ||--o| storage_batches : allocates
    storage_units ||--o{ storage_batches : contains
    storage_rates ||--o{ storage_batches : snapshots
    storage_batches ||--o{ quality_inspections : monitored
    users ||--o{ quality_inspections : observes
    storage_batches ||--o{ withdrawal_requests : requested
    users ||--o{ withdrawal_requests : requests
    users o|--o{ withdrawal_requests : approves
    withdrawal_requests ||--o| stock_releases : executes
    storage_batches ||--o{ stock_releases : releases
    users ||--o{ stock_releases : fulfills
    storage_batches ||--o{ stock_movements : traces
    stock_deposits o|--o| stock_movements : intake_source
    stock_releases o|--o| stock_movements : release_source
```

DDL permits a deposit without a batch and a release without a movement during transaction construction. Java must commit these as complete one-to-one sets. Stock movement has exactly one deposit or release source (CHECK), not two. Its release FK also checks matching batch/quantity. A unit can be unassigned; reassignment of an occupied unit is forbidden by Java.

## Billing and sales

```mermaid
erDiagram
    customer_profiles ||--o{ invoices : billed
    warehouses ||--o{ invoices : earns
    invoices ||--o{ invoice_items : owns
    storage_batches ||--o{ storage_charges : accrues
    storage_charges o|--o| invoice_items : billed_once
    storage_batches o|--o{ invoice_items : allocates_cost
    invoices ||--o{ invoice_payments : receives
    users ||--o{ invoice_payments : records
    withdrawal_requests ||--o| sale_intents : authorizes
    customer_profiles ||--o{ sale_intents : submits
    stock_releases ||--o{ sales_transactions : fulfills
    sale_intents o|--o| sales_transactions : executes_direct
    users ||--o{ sales_transactions : records
```

Each invoice item belongs to exactly one invoice. STORAGE item has one unique charge; HANDLING has none. An optional batch reference supports cost allocation, validated against charge and invoice ownership by Java. Each direct sale has exactly one unique intent; after-withdrawal sale has none. All sales refer to one release; multiple sales may consume a previously withdrawn release only up to its released quantity. This cumulative bound is a Java transaction rule, not a cardinality guarantee.

## Market, AI, alerts and history

```mermaid
erDiagram
    market_sources ||--o{ market_price_records : supplies
    products ||--o{ market_price_records : priced
    products ||--o{ price_forecasts : predicted
    price_forecasts ||--o{ forecast_inputs : uses
    market_price_records ||--o{ forecast_inputs : contributes
    storage_batches ||--o{ ai_recommendations : advised
    price_forecasts o|--o{ ai_recommendations : informs
    users ||--o{ notifications : receives
    storage_batches o|--o{ notifications : concerns
    users ||--o{ idempotency_requests : retries
    users ||--o{ audit_events : acts
```

Actual/simulated observations and predicted records are separate. Forecast input provenance and product/date alignment must be checked in Java. Recommendations can exist without forecasts for explicit insufficient-data/provider-unavailable fallback. Audit target and idempotency result IDs are generic server-validated references, not relational FKs; all other FK edges are shown here. The schema dictionary is authoritative for member names and composite keys.

## Phase06 deployed additions and target-design distinction

The current application has17 business tables plus schema_migrations; the full target design has32 tables. V004 is DEPOSIT-only and deliberately has no stock_releases FK/table. The original diagrams above include future billing/release/sales structures that remain unimplemented.

```mermaid
erDiagram
    storage_requests ||--o{ storage_request_events : transitions
    users ||--o{ storage_request_events : acts
    intake_inspections o|--o{ storage_requests : pins_approval_evidence
    intake_inspections ||--o| stock_deposits : accepted_receipt
    storage_request_events {
        TEXT id PK
        TEXT request_id FK
        TEXT from_status
        TEXT to_status
        TEXT actor_id FK
        TEXT occurred_at
        TEXT reason
        INTEGER sequence_number
    }
```

Requests additionally store bounded notes/preferred type/estimate/duration, decision time and approval_inspection_id. Inspections store exact received grams, inspector role, INTAKE/RECEIPT stage and unique per-request sequence. Deposit inspection_id is unique. Application validation requires the pinned inspection to belong to its request. History actors/owners remain relational references; no duplicated mutable owner or occupancy balance. [Full column dictionary](DATABASE_DESIGN.md).
