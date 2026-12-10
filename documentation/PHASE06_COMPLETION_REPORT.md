# Phase06 completion report

**Phase06 complete and verified — 2026-12-11 (Asia/Dhaka).** Phase07 has not started. Existing main checkpoint a0a0873, tags v0.4.0/v0.5.0 and ignore protections are preserved. No commit/tag/push, production DB reset, global installation or Windows policy change was performed.

## 1. Implementation summary

Implemented persistent customer storage requests, intake and receiving inspection, manager decisions, cancellation, deterministic allocation suggestions, atomic physical deposits, owner-separated batch inventory, exact capacity, immutable rate references, movement/history reads and scoped summaries.

The existing StorageRequest, Customer subtypes, Warehouse/StorageUnit hierarchy, StockDeposit, StorageBatch and InventoryService.deposit remain the authoritative domain foundation. All74 original pure core files and original80 source/test hashes remain unchanged. There are129 production/demo Java files. Dependencies/Java21 target are unchanged.

## 2. Created and modified files

New Java boundary: InventoryData, InventoryFilter, IntakeService, InventoryRepository/JdbcInventoryRepository, IntakeRequests, InventoryResponses, InventoryController and InventoryConfiguration. Added V004, three test/helper files, smoke_phase06.py, prior-source manifest and academic/manual/report documents. Existing configuration/security/error translation and verification/docs/schema were extended.

The exact Git-relative changed-file inventory is at the end. Previously applied V001/V002/V003 were not edited; no original174 test method/helper source was changed.

## 3. Storage request functionality

Active Farmer/Trader identity comes from the principal, never a body ownerId. Real subtype validation requires Farmer own-produce/nonfuture harvest or Trader supplier-lot evidence. Product/category and warehouse must be active, quantity positive and exact to grams. Optional preferred type must be allowed by product configuration.

Requests retain original quantity, product/owner/warehouse, submission, subtype origin details, optional bounded notes, estimated initial cost, intended storage days and preferred type. Estimate/duration are metadata, not a reservation or a billing formula. Actual accepted-lot cost is explicitly provided at deposit.

Lifecycle: SUBMITTED -> APPROVED/REJECTED/CANCELLED; APPROVED -> DEPOSITED/CANCELLED. Rejection/cancellation/deposit are terminal. Every transition has an immutable ordered event with actor/time/reason. Reads/search/filter support own or assigned-warehouse scope, status/product/customer/warehouse/date and pagination.

## 4. Product receipt and inspection workflow

Accepted intake inspection must precede approval, as required by the existing approved core. Authorized staff/managers record received quantity, condition, temperature, notes, server time and inspector/role. A later postapproval receiving confirmation is supported without resetting persisted approval. The pinned preapproval inspection reconstructs approval; the latest receipt controls physical accepted quantity/condition.

Received quantity may be lower than requested; original request quantity is retained. Accepted quantity cannot exceed requested quantity and deposit must equal the latest accepted measurement. Rejected overage may be recorded as rejected goods, but never deposited. SPOILED cannot be accepted. Accepted measured temperature must fit the product's configured envelope; no real agricultural threshold was invented. GOOD/AT_RISK follow existing domain acceptance behavior.

Append-only per-request sequence numbers settle same-second ordering independently of SQLite rowid/VACUUM. Notes explain rejection; all free text is private and omitted from logs/audit summaries.

## 5. Storage allocation behavior

Assigned active operators request allocation suggestions for an approved request. The response has items, suggestedUnitId, reason and reservationCreated=false. Each item shows eligibility, physical available quantity and reasons such as UNIT_INACTIVE, WRONG_WAREHOUSE, PREFERRED_TYPE_MISMATCH, INCOMPATIBLE_STORAGE, INSUFFICIENT_CAPACITY, NO_EFFECTIVE_RATE or RECEIPT_REJECTED.

Units are ordered by immutable UUID; the first eligible unit is the deterministic suggestion. NO_UNITS_CONFIGURED and NO_ELIGIBLE_UNITS are explicit. No AI, reservation or actual stock allocation occurs during suggestions. Compatibility is delegated to actual StorageUnit.isCompatible; it is not duplicated in SQL/controllers.

A requested preferred storage type, when supplied, is enforced during selection. Operators can select any eligible unit; conditions, rate and capacity are rechecked during the actual transaction.

## 6. Physical deposit transaction

A single SQLite IMMEDIATE transaction:

1. Rechecks active operator capability and warehouse assignment.
2. Rechecks current request APPROVED state and active customer/product/category/warehouse/unit.
3. Reconstructs the actual approved domain request from retained facts and pinned inspection.
4. Confirms latest accepted receipt, actual quantity, condition and requested limit.
5. Rechecks compatibility, authoritative occupied quantity and applicable rate.
6. Calls existing unit.checkCapacity with DB occupancy, registers the selected immutable rate and constructs StockDeposit.
7. Calls actual InventoryService.deposit/StorageUnit.store to create StorageBatch and its DEPOSIT movement.
8. Persists deposit, batch, rate ID/billing cursor, movement and DEPOSITED transition/history.
9. Commits safe audit and durable idempotency receipt atomically.

Any failure rolls back every write, including occupancy projection effects, transition, audit and receipt. Repeated same actor/key/input returns the same batch; conflicting key input409. A different key cannot create another deposit for the same request due to lifecycle and unique request/deposit/receipt references. Current authorization is rechecked before replay.

## 7. Batch inventory and ownership

Every intake produces its own batch and deposit IDs. Ownership follows batch -> deposit -> request -> customer, never warehouse operator. Same product/customer intakes retain distinct dates, quantities, costs and rate IDs.

Batch responses expose product/owner/facility/unit, original/remaining quantity, actual accepted-lot cost, receipt condition/inspection, receiver/time, expiry, retained rate components/period/currency and billing activation/cursor. ACTIVE/EMPTY are derived read statuses from remaining quantity, not a new mutable domain enum.

Search/filter supports batch ID substring, owner/product/warehouse/unit/status/date with bounded page/size. Summaries group exact grams by product, warehouse, unit or customer, or total; authorization scope precedes grouping/pagination. No direct balance edit endpoint exists. Phase06 creates positive balances only; no stock-decrement workflow is implemented.

## 8. Capacity consistency rules

Authoritative physical occupancy is SUM(storage_batches.remaining_grams) per unit. There is no separate editable occupancy/reservation balance. Available physical capacity is configured capacity minus that sum. Requests and approvals reserve nothing.

The write transaction serializes capacity check-plus-insert across connections/processes. SQL triggers also reject overcapacity on batch insertion and capacity reduction below physical stock. Quantity/identity edits and batch deletion are blocked in this phase. Existing catalog guards prevent occupied deactivation and history-bearing moves.

Two real concurrent deposits of700kg into1000kg admit exactly one; remaining capacity is300kg and one movement exists. Two concurrent deposits of the same request create one deposit/batch/movement. The losing operation returns a conflict. No merely pre-transaction/frontend capacity claim is trusted.

## 9. Storage rate snapshot behavior

Resolve latest rate effective at the server deposit instant and retain its immutable rate_id for the batch lifetime. Existing immutable StorageRate preserves BDT, DAILY/MONTHLY_30_DAY and base/energy/ventilation components; subtype polymorphism determines applicable charge behavior.

Billing activates at deposited_at; billed_until begins at the same whole-second UTC instant, and remaining quantity initializes to accepted grams. This represents the initial open quantity/time segment. No invoice, payment, recurring billing endpoint or new charging formula is implemented.

A new effective rate changes new deposits only; tests verify the earlier batch still references its original DAILY rate while a later batch receives MONTHLY_30_DAY. Request cost estimate does not overwrite explicit accepted-lot cost.

## 10. Stock movement history

Each successful deposit creates exactly one UUID DEPOSIT movement with batch/source deposit, quantity/time and derived product/customer/warehouse/unit/operator identities. Unique source references and link guards protect consistency. Movement, deposit, inspection, transition and batch evidence cannot be deleted; initial history rows cannot be updated.

Authorized readers can list/read movements and request/inspection history. Owner/assigned-warehouse scope is enforced before pagination. No movement-writing endpoint is exposed. Withdrawals, releases, transfers, damage adjustments and sales remain out of scope.

## 11. Database migrations

V004 adds storage_requests, intake_inspections, stock_deposits, storage_batches, stock_movements and storage_request_events:17 deployed business tables plus schema_migrations in total. New metadata covers receipt quantity/role/stage/sequence, pinned approval inspection, status events and optional request details.

Integer grams, paisa and existing rate micro-BDT are retained. Foreign keys, unique intake sources, capacity/link guards and retention triggers supplement domain checks. V001-V003 and checksums remain unchanged. The upgrade test seeds/preserves existing accounts, categories/products, warehouses/units, rates, audits and migration rows; unknown/newer schema targets/checksum drift remain fail-closed.

Production/dev always selects CURRENT_VERSION4. The original two-argument runner retains target2. Existing174 tests intentionally retain their approved V003 fixtures through a test-profile-only target property; new intake tests explicitly target4. This preserves tests that create future-reference fixtures or assert earlier schema counts. All three packaged-server smokes run the integrated current V004 schema.

The canonical32-table full-system design is synchronized for intake metadata/history but still describes future RELEASE references. Deployed V004 movement kind is DEPOSIT-only and does not create a stock_releases table. A later approved migration must add release support; no Phase08 structure is implemented now.

## 12. REST API endpoints

Base /api/v1. All private reads require active authentication and scope; all mutations require CSRF and bounded Idempotency-Key. DTOs reject unknown owner/operator/balance/status/time fields; decimals return as strings.

| Method/path | Capability |
| --- | --- |
| POST /storage-requests | Customer submits own request |
| GET /storage-requests | Scoped list/search/filter |
| GET /storage-requests/{id} | Scoped request |
| POST /storage-requests/{id}/inspections | Assigned staff/manager intake or receiving confirmation |
| GET /storage-requests/{id}/inspections | Scoped receipt history |
| POST /storage-requests/{id}/decision | Assigned manager approve/reject with reason |
| POST /storage-requests/{id}/cancel | Owner cancel eligible request |
| GET /storage-requests/{id}/history | Ordered transition events |
| GET /storage-requests/{id}/allocations | Assigned operator suggestions/reasons |
| POST /deposits | Assigned operator completes physical deposit |
| GET /deposits/{id} | Scoped deposit/receipt/batch details |
| GET /batches | Scoped inventory list/filter/search |
| GET /batches/{id} | Scoped batch and rate snapshot |
| GET /batches/{id}/movements | Scoped paginated batch ledger |
| GET /warehouses/{id}/inventory | Assigned operator warehouse inventory |
| GET /storage-units/{id}/inventory | Assigned operator unit inventory |
| GET /inventory/summary | Scoped grouped/total quantities |
| GET /stock-movements | Scoped paginated movement list |
| GET /stock-movements/{id} | Scoped movement details |

Requests: productId,warehouseId,quantityKg,harvestOn/ownProduce or supplierLotReference, optional preferredStorageType/estimatedInitialCostBdt/intendedStorageDays/notes. Inspection: receivedKg,condition,accepted,temperatureCelsius,notes. Decision: approve,reason. Cancellation: reason. Deposit: requestId,unitId,acceptedKg,initialCostBdt,expiresOn.

Lists use ownerId,warehouseId,productId,status,q,from/to,page0,size20/max100; inventory/movements additionally unitId. Dates are whole-second UTC instants. Summary accepts group=total/product/warehouse/unit/customer and the same identity/status/page filters. Foreign IDs never broaden the authenticated scope.

Success201 creation/200 reads/commands;400 malformed input/precision;401 unauthenticated;403 forbidden capability;404 hidden/absent private resource;409 state/compatibility/capacity/duplicate;428 missing/invalid key. Existing centralized error shape remains code/message/fieldErrors/correlationId. Domain failures have safe generic409 output.

## 13. Authorization matrix

| Capability | Farmer/Trader | Assigned staff | Assigned manager | SystemAdmin |
| --- | --- | --- | --- | --- |
| Submit/cancel storage request | Own only | No | No | No |
| Read requests/batches/movements | Own only | Assigned scope | Assigned scope | No default private-stock access |
| Inspect/receive/deposit | No | Assigned scope | Assigned scope | No default |
| Approve/reject | No | No | Assigned scope | No default |
| Warehouse/unit inventory endpoint | No; own batches filter is available | Assigned scope | Assigned scope | No default |
| Catalog/capacity management | No | No | Existing permitted rates only | Existing Phase05 infrastructure rules |

The approved matrix is preserved rather than granting administrator access to private goods. Unassigned resource IDs are hidden/rejected; customers cannot approve/receive/edit quantities. Deactivated actors cannot use protected routes. Approval/deposit require an active customer; inactive customer state is a409 business conflict for an otherwise authenticated operator.

Historical ACTIVE-at-the-time user snapshots are used only to validate committed domain evidence. They never authorize today's actor. Revoking an inspector does not erase their valid previous inspection; another currently authorized operator may receive the goods.

## 14. Java OOP evidence

[Inventory OOP mapping](academic/INVENTORY_OOP_EVIDENCE.md) records exact source/classes/methods, implementation/why/business purpose, viva explanations/questions and passing tests for encapsulation, constructors, inheritance/abstraction, subtype overriding, runtime polymorphism, association/aggregation, repository interface realization, method overloading, dependencies, custom exceptions and transactions.

The original38 records and25 official lecture topics are unchanged. All74 pure core sources remain framework-independent; no Lombok/reflection/domain framework dependency was added. Historical reconstruction is explained explicitly instead of using setters/reflection to force domain state.

## 15. Original174 regression test results

All174 existing tests passed again; none was removed, skipped, weakened or edited. All13 previous test/helper source hashes and original80 Phase03 source/test hashes remain intact. Existing Phase04/05 packaged smokes also passed on V004.

## 16. New tests and total counts

IntakeHttpIntegrationTest:35 passing methods. IntakePersistenceTest:8 passing methods. **217 total; zero failures/errors/skips.**

Coverage includes Farmer/Trader rules, measurements/discrepancy, accepted/rejected goods, transitions, duplicate/replay, real domain batch creation, rate/cursor precision, compatible/inactive/overcapacity allocation, separate customers/batches, exact grouped totals, private reads, CSRF and unauthorized operations.

Database tests cover V003 upgrade, concurrency, duplicate intake race, audit-trigger rollback, retention/capacity guards, rate changes, real application restart and deactivated operator sessions. Testing found/fixed V004 UNIQUE-column ALTER syntax, nullable SQLite numeric mapping and null trader lot-reference response handling, then the affected and complete suites were rerun.

## 17. Packaged-server smoke results

All three scripts PASS on2026-12-11 with isolated synthetic databases. Phase04 auth and Phase05 management behavior remain verified on current V004.

Phase06: startup/login200; configuration201; Farmer request201; preapproval inspection201; manager approval200; receiving confirmation201; eligible allocation200; physical deposit201; owned batch/movement/summary200; occupied480.125kg and available519.875kg; duplicate409; cross-customer batch404; logout204. Requested500.000kg is retained independently from measured480.125kg.

Scripts privately generate credentials and stop only their own hidden child process in finally. DBs/result JSON/local logs remain ignored under target. No real personal information or production DB was used.

## 18. Academic documentation verification

The full verifier requires217 passing methods, all original hashes,38 records/25 topics, actual source excerpts, complete129-file class inventory, source-matched UML methods/relationships, Markdown links/fences/encoding and Java class-file major65.

All five console demos pass in the full script and compile/run independently through javac --release21 with no Spring/JDBC classpath. Current actual runtime is installed Java25; real Java21 execution and visual UML rendering remain unverified. Original GUI/rubric/final academic sign-off remains pending.

## 19. Known limitations and unresolved policies

- No ongoing quality monitoring, damage/expiry balance adjustments, invoice generation/payment, withdrawal/sale/transfer, market/AI/frontend/Swing/deployment feature.
- No capacity reservation: suggestions and approval do not guarantee capacity at execution.
- One request/deposit/batch has one owner/product/unit; split deposits, overage acceptance and transfers need explicit future policy.
- Preferred type is enforced if specified; changing it requires cancellation/new request.
- Inspection/history lists are complete ordered histories; paginated movements/requests/batches and grouped summaries are available.
- Configured temperature/shelf-life values remain unverified agricultural settings; expiry is explicit caller-supplied and validated by the existing core, without automated alerts.
- Phase06 locks quantity edits at SQL level; an approved withdrawal migration must deliberately extend the ledger/projection guard. No silent workaround is supplied.
- Phase04 single-instance sessions/abuse controls and production backup/recovery limitations remain. Java21 runtime, visual UML and GUI/rubric decisions remain pending.

## 20. Manual verification commands

[PowerShell5.1-compatible verification guide](PHASE06_MANUAL_VERIFICATION.md).

~~~powershell
.\scripts\Test-JavaCore.ps1 -Clean
python .\scripts\verify_academic_docs.py
.\scripts\Run-CoreDemos.ps1
python .\scripts\verify_phase02.py
python .\scripts\smoke_phase04.py
python .\scripts\smoke_phase05.py
python .\scripts\smoke_phase06.py
~~~

Existing development run/init scripts are retained. The older secure bootstrap helper requires PowerShell7; the guide provides Java console bootstrap for PowerShell5.1. Do not change execution/security policies or reset data. If native loading fails later, report actual failures and use the historical read-only diagnostics.

## 21. Recommended Phase07 plan — not started

After explicit approval, add approved storage billing runs/contiguous charge segments, invoice lifecycle and ongoing configured quality monitoring within that phase's exact requested scope. Reuse pinned batch rate, billing cursor and quantity/time calculations; design retention/correction rules before exposing mutations. Keep customer/facility authorization, atomic writes, exact money and academic evidence. Payments/withdrawals/sales remain deferred until separately authorized. No Phase07 work was begun.

## Final verification record

The full verifier checks129 production/demo files,74 pure core files,80 original hashes,13 unchanged previous test/helper files,217 passing methods,38 original records and25 official lecture topics. Source UML checking currently covers67 definitions across37 Markdown files. Final local-link count is emitted by the verifier. Canonical design:32 tables/39 SQL checks; deployed V004:17 business tables plus migration metadata. Independent core-only javac/demos pass. Git diff whitespace checks and runtime-artifact ignore checks pass.

## Exact changed-file inventory

- [AGENTS.md](../AGENTS.md)
- [README.md](../README.md)
- [backend-java/README.md](../backend-java/README.md)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/ApiExceptionHandler.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/ApiExceptionHandler.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/InventoryController.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/InventoryController.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/IntakeRequests.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/IntakeRequests.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/InventoryResponses.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/InventoryResponses.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/application/inventory/IntakeService.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/application/inventory/IntakeService.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/application/inventory/InventoryData.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/application/inventory/InventoryData.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/application/inventory/InventoryFilter.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/application/inventory/InventoryFilter.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/config/DatabaseConfiguration.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/config/DatabaseConfiguration.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/config/InventoryConfiguration.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/config/InventoryConfiguration.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/config/WebSecurityConfiguration.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/config/WebSecurityConfiguration.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/JdbcInventoryRepository.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/JdbcInventoryRepository.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/SchemaMigrationRunner.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/SchemaMigrationRunner.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/repository/InventoryRepository.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/repository/InventoryRepository.java)
- [backend-java/src/main/resources/db/migration/V004__deposits_and_inventory.sql](../backend-java/src/main/resources/db/migration/V004__deposits_and_inventory.sql)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/integration/IntakeFixture.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/integration/IntakeFixture.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/integration/IntakeHttpIntegrationTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/integration/IntakeHttpIntegrationTest.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/integration/IntakePersistenceTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/integration/IntakePersistenceTest.java)
- [backend-java/src/test/resources/application-test.properties](../backend-java/src/test/resources/application-test.properties)
- [database/schema.sql](../database/schema.sql)
- [documentation/API_DESIGN.md](API_DESIGN.md)
- [documentation/ARCHITECTURE_DECISIONS.md](ARCHITECTURE_DECISIONS.md)
- [documentation/BUSINESS_WORKFLOWS.md](BUSINESS_WORKFLOWS.md)
- [documentation/DATABASE_DESIGN.md](DATABASE_DESIGN.md)
- [documentation/DEVELOPMENT_PROGRESS.md](DEVELOPMENT_PROGRESS.md)
- [documentation/DEVELOPMENT_ROADMAP.md](DEVELOPMENT_ROADMAP.md)
- [documentation/ER_DIAGRAM.md](ER_DIAGRAM.md)
- [documentation/PHASE02_VERIFICATION.md](PHASE02_VERIFICATION.md)
- [documentation/PHASE06_COMPLETION_REPORT.md](PHASE06_COMPLETION_REPORT.md)
- [documentation/PHASE06_MANUAL_VERIFICATION.md](PHASE06_MANUAL_VERIFICATION.md)
- [documentation/REQUIREMENTS.md](REQUIREMENTS.md)
- [documentation/SECURITY_DESIGN.md](SECURITY_DESIGN.md)
- [documentation/SYSTEM_ARCHITECTURE.md](SYSTEM_ARCHITECTURE.md)
- [documentation/academic/BUSINESS_LOGIC_EXPLANATION.md](academic/BUSINESS_LOGIC_EXPLANATION.md)
- [documentation/academic/INVENTORY_OOP_EVIDENCE.md](academic/INVENTORY_OOP_EVIDENCE.md)
- [documentation/academic/JAVA_CLASS_EXPLANATION.md](academic/JAVA_CLASS_EXPLANATION.md)
- [documentation/academic/JAVA_WALKTHROUGH.md](academic/JAVA_WALKTHROUGH.md)
- [documentation/academic/OOP_CONCEPT_MAPPING.md](academic/OOP_CONCEPT_MAPPING.md)
- [documentation/academic/PRESENTATION_GUIDE.md](academic/PRESENTATION_GUIDE.md)
- [documentation/academic/UML_CLASS_DIAGRAM.md](academic/UML_CLASS_DIAGRAM.md)
- [documentation/academic/VIVA_QUESTIONS_AND_ANSWERS.md](academic/VIVA_QUESTIONS_AND_ANSWERS.md)
- [scripts/phase05-source-sha256.json](../scripts/phase05-source-sha256.json)
- [scripts/smoke_phase06.py](../scripts/smoke_phase06.py)
- [scripts/verify_academic_docs.py](../scripts/verify_academic_docs.py)
- [scripts/verify_phase02.py](../scripts/verify_phase02.py)
