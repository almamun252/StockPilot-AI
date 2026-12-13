# Implemented core business logic - Phase 03

This document explains **tested plain Java behavior**, not a production workflow. Full future workflow policy remains in [BUSINESS_WORKFLOWS.md](../BUSINESS_WORKFLOWS.md). Exact excerpts, methods, tests and viva answers are in the [concept mapping](OOP_CONCEPT_MAPPING.md). All demonstrations use synthetic data.

## 1. Identity, origin evidence and contextual permissions

[User](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/User.java) validates UUID, email structure and display name, with private identity and controlled name/status modification. Customer shares contact data and capability behavior. Farmer.validateStorageRequest requires own-produce declaration and a nonfuture harvest date; Trader requires supplier/lot reference. Inheritance reuses actual behavior; the subclasses are not empty labels.

Warehouse.requireAssigned checks both active role capability and warehouse assignment for inspection, approval, receipt and release. Customer ownership is checked for withdrawals/sale terms/recording. These are local guards, **not authentication or a complete production authorization layer**. Public constructors/status methods are for trusted local application code; future HTTP/DTO inputs must never set authority directly.

## 2. Request, physical intake and capacity

StorageRequest transitions SUBMITTED -> APPROVED only after an acceptable preceding intake inspection and assigned manager approval. Rejection/cancellation/deposit are explicit state changes. StockDeposit validates positive accepted kg <= requested kg, nonnegative exact initial cost, approved state, active owner, staff assignment and receipt time.

StorageUnit.store checks requested warehouse identity, mode allowlist, entire configured equipment temperature range, airflow, current approval/owner state, existing identities and remaining capacity. A registered rate effective at receipt is selected; the accepted batch retains that immutable object. InventoryService also rejects duplicate batch/deposit/request IDs in its local registry.

Capacity is derived by summing the remaining kg of retained batches. There is no public occupied-capacity setter. Different customers storing the same Product get separate batch/deposit/request ownership links. Units are independently constructed, attached and detached only when empty; a detached object survives with identity/history intact.

All environmental ranges and shelf lives are constructor inputs. ColdStorage requires a configured subzero profile and RefrigeratedStorage a configured nonfreezing profile to preserve the mode distinction; there are no hardcoded crop-specific safety thresholds. Fixture values are synthetic and unverified.

## 3. Billing segments and immutable rate snapshots

[BillingService.calculateCharge](../../backend-java/src/main/java/bd/edu/diu/stockpilot/service/BillingService.java) implements:

`quantityKg * applicableRateBdtPerKgPerPeriod * elapsedWholeSeconds / periodSeconds`

DAILY = 86400 seconds; MONTHLY_30_DAY = 2592000 seconds. Monthly means a fixed 30-day period, not a calendar month. BigDecimal intermediate division uses DECIMAL128, then each closed charge rounds once to 2 BDT decimals with HALF_UP. Quantity scale3, input money scale2 and component rate scale6 are enforced without silent input rounding. Money/quantity/rate ranges match the SQL draft's intended integer representation. DecimalCodec performs exact paisa/gram/micro-rate conversions without database I/O.

Polymorphism chooses the rate component: General=base; Cold/Refrigerated=base+energy; Ventilated=base+ventilation. One common formula prevents divergent arithmetic. The default estimate overload delegates to the explicit handling-cost overload. Estimates do not create charges or advance the cursor.

StorageBatch.closeCharge only closes a forward interval at constant remaining quantity and advances billedUntil; identical cutoffs produce no duplicate segment. New rates affect only later deposits. The old rate object has final fields and no setters. Charge rounding can create a paisa difference when intervals are segmented; this is the approved per-segment policy, not hidden calendar rounding.

## 4. Partial and full physical releases

[StorageBatch.executeRelease](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java) is the guarded mutation path:

1. Validate release/withdrawal identity, canonical batch, approved state, active owner, assigned staff and time ordering.
2. Reject a quantity exceeding private remainingKg, including a previously executed logical withdrawal UUID.
3. Calculate the old quantity's pending charge and validate monetary bounds.
4. Allocate remaining acquisition/storage cost pro-rata to the release, with the last release receiving rounding residuals.
5. Construct the release, optional direct sale and movement before changing batch state.
6. Commit quantity/cost residuals, charges, billing cursor, version and immutable history; mark the withdrawal/intent executed.

The nonpersistent core stages validations before mutation. Tests prove excessive quantity, monetary overflow, stale time, duplicate request and failed direct-sale execution leave state unchanged. This is **not** a substitute for later database rollback, durable idempotency or cross-process locking.

Worked synthetic case: 1000kg at BDT0.50/kg/day; release400kg after 3 days -> charge1500.00, release storage share600.00,600kg remains with 900.00 carried cost. Release final600kg after 2 more days -> new charge600.00 and final share1500.00. Total storage charges2100.00. Zero remaining quantity restores unit capacity and stops subsequent accrual. Movement/charge collections are immutable copies.

## 5. Invoice composition and receipts

[Invoice](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/Invoice.java) creates its own package-constructed InvoiceItem instances, validates real batch-owned closed charges and claims each charge once. Caller-created unrecorded charges and foreign-owner/warehouse charges are rejected. Draft item removal releases its charge claim; issued items cannot be changed or removed. Immutable returned lists and immutable item fields prevent inconsistent direct edits or sharing.

Issue requires at least one line, an assigned manager and a time not preceding its charges. A failed issue leaves both status and timestamp unchanged. Payment recording requires issued status, valid receipt identity/time and amount <= outstanding; duplicate receipt/ID and overpayment are rejected. A BDT2100.00 invoice paid 1000.00 leaves1100.00 outstanding.

Only DRAFT/ISSUED and bounded receipt behavior are implemented. VOID/waivers/refunds/credit notes are later Phase 07/08 work. Handling lines currently represent explicitly described owner-level fees. Batch-linked handling allocation is deferred; do not silently include these owner-level lines in a particular sale's cost. Do not interpret a draft estimate as earned revenue.

## 6. Release-linked sales and customer profit

[StockRelease.recordSale](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StockRelease.java) consumes only unsold quantity from an already physical release. It validates owner/capability, sale time, positive quantity, amount precision and duplicate identities before allocation. It **never calls batch.withdraw**. Cumulative sales cannot exceed release quantity. Initial/storage cost residuals are conserved across split sales; the last sale receives the remaining rounding residual.

For direct warehouse sales, the owner creates a SaleIntent for an approved withdrawal, submits it to InventoryService, then staff executeDirectSale. The pending intent blocks an ordinary release until cancelled or fulfilled. Successful execution creates one release/movement and a complete sale; re-execution fails. The service also rejects unknown/noncanonical releases and duplicate global sale IDs for its local lifetime.

ProfitAnalysisService.analyze(SalesTransaction) calculates:

`salesRevenue - allocatedInitialCost - allocatedStorageCost - transportCost - otherSaleCost`

Synthetic400kg release after 3 days: revenue14000.00, acquisition8000.00, storage600.00, transport100.00 -> profit 5300.00. A loss remains a negative BigDecimal; it is not clamped to zero. Warehouse invoice totals/receipts are never customer product-sale revenue, and payments are not subtracted again as a second copy of storage expense.

## 7. Forecast dependency, file input and local AI contracts

[ProfitAnalysisService](../../backend-java/src/main/java/bd/edu/diu/stockpilot/service/ProfitAnalysisService.java) uses an immutable PriceForecast parameter temporarily; it owns no forecast lifetime. Its scenario projection uses remaining initial/storage costs and an explicit Dhaka target-midnight assumption. Transport is provided or explicitly labeled zero-assumed. Scenarios cannot mutate stock and are not guaranteed profit.

CsvPriceReader/CsvMarketDataProvider read a strict bounded UTF-8 local fixture, normalize market strings, reject malformed dates/precision/provenance/duplicates, and preserve checked IOException causes. SyntheticScenarioStrategy only accepts matching SIMULATED inputs and returns a configured classroom price labeled NOT_A_PREDICTION; it does not implement the Phase 09 statistical baseline. UnavailableAIProvider returns INSUFFICIENT_DATA/PROVIDER_UNAVAILABLE and has only a copied read-only quantity/version context.

Actual prices, live collection, forecasting evaluation, provider SDKs, complete recommendation schemas and production AI validation are deferred. No Gemini/OpenAI/Claude API call or credential is used.

## 8. Exceptions, evidence and current limits

IllegalArgumentException represents invalid supplied values; NullPointerException identifies missing required object inputs; ArithmeticException exposes unsupported precision/exact-conversion failure; IllegalStateException protects invalid attachment state; StockPilotException subclasses describe specific business failures; IOException carries file failures. Catch at the relevant boundary, explain the failure and never silently ignore it. Console finally reports completion; try-with-resources closes readers.

The six test classes run 78 tests; all pass. The [walkthrough](JAVA_WALKTHROUGH.md) gives source presentation order. Phase03 did not implement production integration. Phase04 account persistence/authentication/authorization/API and transactional receipts are verified; Phase05 catalog/facility persistence is also verified. UI, concurrent multi-instance operations, quality-risk automation, transfers/disposal/corrections and Swing remain future work. Do not claim final syllabus validation while the Java GUI objective/rubric decision remains outstanding.

## Phase04 integration supplement

[Actual code, method/test evidence and viva answers](SPRING_SECURITY_INTEGRATION.md) explain hierarchy/constructor reuse, capability dispatch, DTO encapsulation, repository realization, explicit dependencies and exceptions. Password/security metadata stays outside domain User. Controllers delegate; Java services own rules/transactions. Framework annotations do not themselves prove OOP.

Phase04 all121 tests and authentication smoke passed in user-executed verification; Phase05 reran them successfully. Use [manual verification](../PHASE04_MANUAL_VERIFICATION.md); never present pending tests as passes. [Run-CoreDemos.ps1](../../scripts/Run-CoreDemos.ps1) compiles/runs the independent Java core. Java21 runtime and GUI/rubric sign-off remain outstanding.

## Phase05 implemented configuration

[Source/method/test/viva mapping](CATALOG_AND_FACILITY_OOP.md) explains persisted domain reconstruction, abstract StorageUnit runtime behavior, immutable overloaded rate constructors, Warehouse aggregation, repository interfaces, explicit dependencies and exception/transaction rollback. Show the core demos first, then the isolated management smoke. Distinguish synthetic compatibility from verified crop safety and from capacity/allocation.

All174 tests pass; original121 regression source/helper files remain unchanged. Phase04 user-executed results are accepted; the new Phase05 run additionally confirms them. No stock workflow, invoice/payment, AI/frontend or Swing was added. Java21 runtime/visual UML and final GUI/rubric sign-off remain pending.

## Phase06 real intake/inventory

[Exact source/method/purpose/test/viva mapping](INVENTORY_OOP_EVIDENCE.md) explains original customer subtype rules, constructor/inspection/approval reconstruction, real StockDeposit/StorageBatch creation, storage polymorphism, Warehouse aggregation, repository realization and transaction/custom-exception behavior. Show the competing-deposit and rollback tests after the five unchanged console demos.

217 tests and all three packaged smokes pass. Customer stock remains separate from warehouse ownership; original versus measured quantity and physical versus suggested capacity are distinct. Historical evidence snapshots do not authorize today's user. No invoices/payments, ongoing quality, withdrawals/sales, AI/frontend/Swing/deployment added. Real Java21 runtime, visual diagrams and final GUI/rubric sign-off remain pending.

V6 incremental trace: `User <|-- MarketAdministrator`; shared reporting uses `MarketReportingRepository` with web/native adapters. Market-only authority, conservative maintenance and source-selection evidence/explanations are recorded in [OOP_CONCEPT_MAPPING.md](OOP_CONCEPT_MAPPING.md) under V6; no new academic validation claim.

### V12 advice and evidence

Each request reads the selected stock's current state. A past answer retains its original figures and timestamp, so advice after a sale can reflect the new quantity while older answers remain understandable.
