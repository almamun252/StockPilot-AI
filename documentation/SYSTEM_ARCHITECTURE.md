# System architecture — Phase 02 design

**Phase06 complete and verified (2026-12-11):** customer requests, intake/receiving, atomic deposits, scoped batch inventory and movement history;217 passing tests and Phase04/05/06 packaged smokes PASS. Original174 tests and74 pure core files are preserved. Phase07 is not started and requires approval. Java21 runtime and visual UML remain unverified.

## Boundaries and dependency direction

A single understandable backend Maven project is a modular monolith. Domain classes and core services depend only on Java and project domain interfaces. They contain no Spring, SQL, HTTP, provider SDK, reflection-based model generation, or Lombok dependencies. Explicit constructors/accessors and short concept-purpose comments keep academic mechanisms visible.

```text
React/TypeScript -> REST DTO/controllers -> application use cases
                                             |
                                   Java domain + core services
                                             |
                         repository/provider/forecast interfaces
                                             ^
                     JDBC SQLite / Gemini / CSV / security adapters
Console demos -> the same domain and core services (no Spring or database)
Optional Swing demo -> the same BillingService (necessity not confirmed)
```

Application integration coordinates authorization, transactions, idempotency, repositories, and audit. Plain Java business services calculate/validate behavior. Controllers translate and delegate, never calculate balances or money. Infrastructure implements I/O interfaces. The React UI may use advanced UI libraries and animation, but Java remains authoritative. Secrets never enter DTOs or frontend configuration.

## Planned package layout

Active root: `backend-java/src/main/java/bd/edu/diu/stockpilot/`. The table describes the complete target package architecture; implemented versus deferred classes are distinguished in the current class catalog. Each public type has its same-named `.java` file; local Phase 03 adapters use `local/`, and configured scenario strategy lives in `demo/provider/` rather than masquerading as production forecasting.

| Package suffix | Responsibilities and examples |
| --- | --- |
| `domain.user` | `User`, `Customer`, `Farmer`, `Trader`, `WarehouseStaff`, `WarehouseManager`, `SystemAdmin` |
| `domain.storage` | `Warehouse`, `StorageUnit`, four storage subclasses, `StorageRequest`, `StockDeposit`, `StorageBatch`, `StockMovement`, `StockRelease`, `WithdrawalRequest`, `QualityInspection` |
| `domain.product` | `Product`, `ProductCategory` |
| `domain.billing` | `StorageRate`, `StorageCharge`, `Invoice`, `InvoiceItem`, `InvoicePayment` |
| `domain.market` | `MarketPriceRecord`, `MarketSource`, `PriceForecast`, `AIRecommendation`, `ProfitAnalysis` |
| `domain.sales` | `SalesTransaction` |
| `domain.notification` | `Notification`, `AuditEvent` |
| `domain.enums` | `Role`, `StorageType`, `BillingPeriod`, `ProductCondition`, statuses, `RecommendationAction`, `DataProvenance` |
| `domain.port` | `AIProvider`, `MarketDataProvider`, `PriceForecastingStrategy` |
| `domain.exception` | `StockPilotException`, `InsufficientStockException`, `CapacityExceededException`, `IncompatibleStorageException`, `InvalidInputException` |
| `service` | Plain Java `BillingService`, `InventoryService`, `ProfitAnalysisService`, `RecommendationService`, `QualityRiskService` |
| `repository` | Explicit `BatchRepository`, `WarehouseRepository`, `UserRepository`, `InvoiceRepository`, `MarketRepository`; add focused repositories with use cases, no generic base repository initially |
| `application` | `DepositUseCase`, `ReleaseUseCase`, `RecordSaleUseCase`, billing/registration/inspection/query use cases and transactional orchestration |
| `infrastructure.persistence` | JDBC repository implementations, row mappers, transaction executor, schema migration runner |
| `infrastructure.ai` | `GeminiProvider implements AIProvider`, provider DTO mapping and validation |
| `infrastructure.market` | `CsvMarketDataProvider`, future licensed actual-data adapter |
| `forecasting` | Plain Java `MovingAverageForecastingStrategy implements PriceForecastingStrategy` |
| `api.controller`, `api.dto` | `/api/v1` resource controllers, input/output DTOs and consistent error mapping |
| `security`, `config` | Spring Security session/CSRF rules, method/resource checks, bean wiring and environment config |
| `util` | Small `DecimalCodec`, `BusinessTime`, `CsvPriceReader`; no miscellaneous business-rule dumping ground |
| `demo` | Framework-independent console entry points described in the [presentation guide](academic/PRESENTATION_GUIDE.md) |
| `demo.swing` | Optional billing view/controller, only after necessity confirmation |

Current tests are six behavior-focused classes under `backend-java/src/test/java/bd/edu/diu/stockpilot/`, using JUnit 5 without Spring. Future integration tests verify JDBC transactions, production authorization, API DTOs and external provider failures. Frontend/schema/migration destinations remain unchanged.

## Hierarchy decisions and meaningful dispatch

`User` is abstract; `Customer extends User` is abstract. `Farmer` and `Trader` override `validateStorageRequest(StorageRequest)` using different eligibility: Farmer requires harvest date and own-produced declaration on submission; Trader requires supplier/lot reference. Those submission details are validated from request DTOs and stored as request origin metadata (see database design). Both share ownership rights and billing rules; subtype never grants access by itself.

`WarehouseStaff`, `WarehouseManager`, and `SystemAdmin` extend `User` and override `canPerform(Operation)` with role capabilities: intake/release; assignment-scoped approvals/rates; platform account/facility administration respectively. `canPerform` is only a coarse capability; Java application checks active account, resource ownership, warehouse assignment, and operation state too. `SystemAdmin` is justified by distinct account/facility administration, with no default privilege to sell someone else's goods. One account has one role in this version; a second identity or future role-composition design is needed for multiple concurrent roles. Roles cannot be changed after transactions in the initial model.

`StorageUnit` is abstract with `isCompatible(Product)` and `additionalRate(StorageRate)`. Phase 03 requires caller-configured StorageConditions, with no default agricultural temperatures or shelf lives. General selects base only; Cold/Refrigerated select base+energy with distinct frozen/nonfreezing mode/profile compatibility; Ventilated requires airflow and selects base+ventilation. Product ranges must contain the full configured unit range and pass the mode allowlist. Every supplied fixture profile is synthetic and **not food safety guidance**. `BillingService` owns common duration/quantity mathematics. This is the smallest correction requested by Phase 03 to replace Phase 02's illustrative fixed profiles with explicit configuration.

## Model decisions and integrity

One accepted request -> one deposit -> one batch -> one storage unit, one product, one owner, one immutable rate snapshot. Split a large intake into explicit requests; transfers/repacking/ownership transfer are outside the first implementation. Owner/product are obtained through batch -> deposit -> request, not a competing batch owner field.

`Warehouse` aggregates independently registered units; units can be unattached or reassigned when empty. Deactivating a warehouse does not delete units/history. `Invoice` composes items: create/remove draft items through the invoice only, no sharing/reparenting. Issued invoices are retained, never physically deleted. `ProfitAnalysisService` receives a `PriceForecast` parameter temporarily; this is a dependency, not owned lifetime state.

Inventory ledger is authoritative history; `storage_batches.remaining_grams` is a controlled projection updated in the same transaction. Occupancy is the sum of live batch balances per unit, not a separately editable counter. Every successful release has one withdrawal and one movement. Sales reference a release; they never independently decrement inventory. Reconcile batch projection to ledger and initial deposit quantities in integrity checks.

## Phase 02 toolchain planning (historical; now provisioned locally in Phase 03)

Rechecked 2026-12-10: Java/javac 25.0.4.1; Node 26.13.0; npm 11.20.0; Git 2.55.0.windows.3; Maven and SQLite CLI absent from PATH. Python 3.12.10 is available for temporary SQLite schema validation. `JAVA_HOME` still points to Microsoft Java 25; no global settings were changed.

Plan `backend/mvnw`, `backend/mvnw.cmd`, and `backend/.mvn/wrapper/maven-wrapper.properties` with a pinned Maven 3.9.x distribution and checksum. The [Maven Wrapper](https://maven.apache.org/tools/wrapper/) downloads/uses its configured distribution, so global Maven is not required. Bootstrap reviewed wrapper files in the approved Phase 03 build task; none were downloaded in Phase 02. Configure `maven.compiler.release=21`, a pinned compiler plugin, and JUnit 5. Maven's [Java target guide](https://maven.apache.org/guides/mini/guide-java-target.html) explains release targeting. Run on local Java 25 initially if the chosen build supports it, and verify tests on a Java 21 runtime before calling target-runtime compatibility tested.

Boot4.1.3 is selected after current support/Java compatibility review. JUnit5.12.2 is preserved using a real-server lifecycle instead of the Spring JUnit6 extension. The earlier Boot3.5 candidate was not selected; see current architecture decisions.

## Implemented Phase05 dependencies

CatalogController accepts explicit validated CatalogRequests and projects CatalogResponses; CatalogService coordinates authorization/transactions/replay/audit; CatalogRepository abstracts SQL; JdbcCatalogRepository restores actual core objects. StorageUnitFactory only maps constructors. Compatibility/effectiveRate/aggregation reuse existing domain methods. CatalogData keeps status/description/code outside immutable domain models. The original74 pure core files are unchanged. [OOP evidence](academic/CATALOG_AND_FACILITY_OOP.md).

## Implemented Phase06 transaction boundary

InventoryController translates IntakeRequests and InventoryResponses. IntakeService coordinates current account/warehouse authorization, historical domain evidence, compatibility/capacity/rates and one IMMEDIATE write transaction through InventoryRepository/JdbcInventoryRepository. It calls the original StockDeposit constructor and InventoryService.deposit to obtain the real StorageBatch/movement before persisting results.

InventoryData contains immutable typed database facts; API responses are explicit projections. Historical ACTIVE snapshots reconstruct committed inspection/approval facts only and never authorize a current actor. Current actor/customer status and assignment are rechecked independently. The entire deposit/history/audit/receipt rolls back together. No persistence setter/reflection/domain rewrite was introduced.
