# Canonical UML matching Phase 03 Java

Phase 04 adds the following separate integration view. Original domain diagrams below remain unchanged; database-backed execution is pending.

```mermaid
classDiagram
    class UserRepository {
        <<interface>>
        +findById(id)
        +findByEmail(email)
        +insert(user, hash, at)
    }
    class JdbcUserRepository {
        +findById(id)
        +findByEmail(email)
        +insert(user, hash, at)
    }
    class UserFactory {
        +create(id, email, name, role, status, phone, address)
        +updateProfile(current, name, phone, address)
    }
    class AccountService {
        +register(email, password, name, role, phone, address)
        +ownProfile(actorId)
        +changePassword(actorId, currentPassword, newPassword)
        +changeStatus(actorId, targetId, newStatus, reason, key)
    }
    class UserController {
        +own(principal)
        +updateOwn(principal, body, key)
    }
    class SessionAuthenticationService {
        +login(email, password, request, response)
    }
    class ActiveAccountFilter
    class StoredAccount
    UserRepository <|.. JdbcUserRepository
    AccountService --> UserRepository
    AccountService --> UserFactory
    JdbcUserRepository --> UserFactory
    UserFactory ..> User
    StoredAccount --> User
    UserController --> AccountService
    SessionAuthenticationService --> AccountService
    ActiveAccountFilter --> UserRepository
```

The User hierarchy is reused. Arrows show Java dependencies/associations; Spring configuration wires objects. [Source/test/viva evidence](SPRING_SECURITY_INTEGRATION.md).

These are **implemented core classes**, not future production adapters. Names, selected fields, constructor parameters and method signatures are read from actual source; the complete API remains in linked Java files. `+` public, `-` private, `#` protected, `~` package visibility. Abstract methods are those declared abstract in source; interface methods are implicitly public. Generics use Mermaid tilde notation. [Class catalog](JAVA_CLASS_EXPLANATION.md).

## User generalization

```mermaid
classDiagram
    class User {
        <<abstract>>
        -String id
        -String email
        -String displayName
        -AccountStatus status
        #User(String id, String email, String displayName, AccountStatus status)
        +getRole() Role*
        +canPerform(Operation operation) boolean*
        #isActive() boolean
        +changeDisplayName(String name) void
        +changeStatus(AccountStatus status) void
    }
    class Customer {
        <<abstract>>
        -String phone
        -String address
        #Customer(String id, String email, String name, AccountStatus status, String phone, String address)
        +canPerform(Operation operation) boolean
        #validateOwnership(StorageRequest request) void
        +validateStorageRequest(StorageRequest request) void*
    }
    class Farmer {
        +Farmer(String id, String email, String name, AccountStatus status, String phone, String address)
        +getRole() Role
        +validateStorageRequest(StorageRequest request) void
    }
    class Trader {
        +Trader(String id, String email, String name, AccountStatus status, String phone, String address)
        +getRole() Role
        +validateStorageRequest(StorageRequest request) void
    }
    class WarehouseStaff {
        +WarehouseStaff(String id, String email, String name, AccountStatus status)
        +getRole() Role
        +canPerform(Operation operation) boolean
    }
    class WarehouseManager {
        +WarehouseManager(String id, String email, String name, AccountStatus status)
        +getRole() Role
        +canPerform(Operation operation) boolean
    }
    class SystemAdmin {
        +SystemAdmin(String id, String email, String name, AccountStatus status)
        +getRole() Role
        +canPerform(Operation operation) boolean
    }
    User <|-- Customer
    Customer <|-- Farmer
    Customer <|-- Trader
    User <|-- WarehouseStaff
    User <|-- WarehouseManager
    User <|-- SystemAdmin
```

## Storage, product and aggregation

```mermaid
classDiagram
    class Warehouse {
        -String id
        -String operatorId
        -String name
        -String location
        -List~StorageUnit~ units
        -Set~String~ assignedUsers
        +Warehouse(String id, String operatorId, String name, String location)
        +assignStaff(User user) void
        +requireAssigned(User actor, Operation operation) void
        +attachUnit(StorageUnit unit) void
        +detachEmptyUnit(String unitId) StorageUnit
    }
    class StorageConditions {
        -BigDecimal minimumCelsius
        -BigDecimal maximumCelsius
        -boolean airflow
        +StorageConditions(BigDecimal minimumCelsius, BigDecimal maximumCelsius, boolean airflow)
        +hasAirflow() boolean
    }
    class StorageUnit {
        <<abstract>>
        -String id
        -BigDecimal capacityKg
        -StorageConditions conditions
        -Warehouse warehouse
        -List~StorageBatch~ batches
        -List~StorageRate~ rates
        #StorageUnit(String id, BigDecimal capacityKg, StorageConditions conditions)
        +getStorageType() StorageType*
        +isCompatible(Product product) boolean*
        +additionalRate(StorageRate rate) BigDecimal*
        #environmentMatches(Product product, boolean airflow) boolean
        +effectiveRate(StorageRate rate) BigDecimal
        +registerRate(StorageRate rate) void
        +store(String batchId, StockDeposit deposit, LocalDate expiresOn) StorageBatch
    }
    class GeneralStorage {
        +GeneralStorage(String id, BigDecimal capacityKg, StorageConditions conditions)
        +getStorageType() StorageType
        +isCompatible(Product product) boolean
        +additionalRate(StorageRate rate) BigDecimal
    }
    class ColdStorage {
        +ColdStorage(String id, BigDecimal capacityKg, StorageConditions conditions)
        +getStorageType() StorageType
        +isCompatible(Product product) boolean
        +additionalRate(StorageRate rate) BigDecimal
    }
    class RefrigeratedStorage {
        +RefrigeratedStorage(String id, BigDecimal capacityKg, StorageConditions conditions)
        +getStorageType() StorageType
        +isCompatible(Product product) boolean
        +additionalRate(StorageRate rate) BigDecimal
    }
    class VentilatedStorage {
        +VentilatedStorage(String id, BigDecimal capacityKg, StorageConditions conditions)
        +getStorageType() StorageType
        +isCompatible(Product product) boolean
        +additionalRate(StorageRate rate) BigDecimal
    }
    class ProductCategory {
        -String id
        -String name
        +ProductCategory(String id, String name)
    }
    class Product {
        -String id
        -String name
        -ProductCategory category
        -StorageConditions requirements
        -Set~StorageType~ allowedStorageTypes
        -int shelfLifeDays
        +Product(String id, String name, ProductCategory category, StorageConditions requirements, Set~StorageType~ allowedStorageTypes, int shelfLifeDays)
        +allows(StorageType type) boolean
    }
    class StorageBatch {
        -String id
        -StockDeposit deposit
        -StorageUnit unit
        -StorageRate rate
        -LocalDate expiresOn
        -BigDecimal remainingKg
        -BigDecimal remainingInitialCost
        -BigDecimal remainingStorageCost
        ~StorageBatch(String id, StockDeposit deposit, StorageUnit unit, StorageRate rate, LocalDate expiresOn)
        +closeCharge(Instant end, BillingService billing) Optional~StorageCharge~
        +withdraw(String releaseId, WithdrawalRequest request, User staff, Instant at, BillingService billing) StockRelease
        +withdrawForSale(String releaseId, SaleIntent intent, String saleId, User staff, Instant at, BillingService billing) StockRelease
        +recordQuality(QualityInspection inspection) void
        +getOwner() Customer
    }
    StorageUnit <|-- GeneralStorage
    StorageUnit <|-- ColdStorage
    StorageUnit <|-- RefrigeratedStorage
    StorageUnit <|-- VentilatedStorage
    Warehouse "0..1" o-- "0..*" StorageUnit : independent units
    Customer "1" -- "0..*" StorageBatch : owns goods
    Product "1" -- "0..*" StorageBatch : describes
```

## Intake, withdrawal and sale evidence

```mermaid
classDiagram
    class StorageRequest {
        -String id
        -Customer owner
        -Product product
        -Warehouse warehouse
        -BigDecimal requestedKg
        -Instant submittedAt
        -LocalDate harvestOn
        -boolean ownProduce
        +StorageRequest(String id, Customer owner, Product product, Warehouse warehouse, BigDecimal requestedKg, Instant submittedAt, LocalDate harvestOn, boolean ownProduce, String supplierLotReference)
        +inspect(User staff, ProductCondition condition, boolean accepted, Instant at, String notes) void
        +approve(WarehouseManager manager, Instant at) void
        +reject(WarehouseManager manager, String reason) void
        +cancel(Customer actor) void
        +getOwner() Customer
        +isOwnProduce() boolean
    }
    class IntakeInspection {
        -String inspectorId
        -ProductCondition condition
        -boolean accepted
        -Instant inspectedAt
        -String notes
        ~IntakeInspection(String inspectorId, ProductCondition condition, boolean accepted, Instant inspectedAt, String notes)
        +isAccepted() boolean
    }
    class StockDeposit {
        -String id
        -StorageRequest request
        -BigDecimal acceptedKg
        -BigDecimal initialCost
        -String receivedBy
        -Instant depositedAt
        +StockDeposit(String id, StorageRequest request, BigDecimal acceptedKg, BigDecimal initialCost, User staff, Instant at)
    }
    class QualityInspection {
        -String batchId
        -String inspectorId
        -ProductCondition condition
        -BigDecimal temperatureCelsius
        -int remainingShelfDays
        -Instant inspectedAt
        -String notes
        +QualityInspection(StorageBatch batch, User inspector, ProductCondition condition, BigDecimal temperature, int remainingShelfDays, Instant at, String notes)
    }
    class WithdrawalRequest {
        -String id
        -StorageBatch batch
        -BigDecimal quantityKg
        -Instant requestedAt
        -WithdrawalStatus status
        -Instant approvedAt
        +WithdrawalRequest(String id, StorageBatch batch, Customer owner, BigDecimal quantityKg, Instant at)
        +approve(WarehouseManager manager, Instant at) void
        +cancel(Customer owner) void
        +reject(WarehouseManager manager, String reason) void
    }
    class StockRelease {
        -String id
        -WithdrawalRequest withdrawal
        -BigDecimal quantityKg
        -Instant releasedAt
        -String releasedBy
        -BigDecimal initialCost
        -BigDecimal storageCost
        -BigDecimal unsoldKg
        ~StockRelease(String id, WithdrawalRequest withdrawal, BigDecimal quantityKg, Instant at, String actorId, BigDecimal initialCost, BigDecimal storageCost)
        +recordSale(String saleId, Customer seller, BigDecimal quantity, BigDecimal revenue, BigDecimal transport, BigDecimal other, Instant at) SalesTransaction
    }
    class StockMovement {
        -String batchId
        -String sourceId
        -MovementKind kind
        -BigDecimal quantityKg
        -Instant occurredAt
        ~StockMovement(String batchId, String sourceId, MovementKind kind, BigDecimal quantityKg, Instant at)
    }
    class SaleIntent {
        -String id
        -WithdrawalRequest withdrawal
        -BigDecimal revenue
        -BigDecimal transportCost
        -BigDecimal otherCost
        -Instant submittedAt
        -boolean executed
        -boolean cancelled
        +SaleIntent(String id, WithdrawalRequest withdrawal, Customer owner, BigDecimal revenue, BigDecimal transport, BigDecimal other, Instant at)
        +validateExecution(Instant at) void
        +markExecuted(StockRelease release) void
        +cancel(Customer owner) void
        +isPending() boolean
        +isExecuted() boolean
    }
    class SalesTransaction {
        -String id
        -StockRelease release
        -String intentId
        -SaleOrigin origin
        -BigDecimal quantityKg
        -BigDecimal revenue
        -BigDecimal transportCost
        -BigDecimal otherCost
        +SalesTransaction(String id, StockRelease release, String intentId, SaleOrigin origin, BigDecimal quantity, BigDecimal revenue, BigDecimal transport, BigDecimal other, BigDecimal initialCost, BigDecimal storageCost, Instant at)
    }
    StorageRequest "1" -- "0..1" StockDeposit : fulfilled once
    StockDeposit "1" -- "1" StorageBatch : allocated on success
    StorageBatch "1" -- "0..*" WithdrawalRequest : requested
    WithdrawalRequest "1" -- "0..1" StockRelease : executes once
    StockRelease "1" -- "0..*" SalesTransaction : sold from release
    WithdrawalRequest "1" -- "0..1" SaleIntent : registered terms
```

## Invoice composition and billing

```mermaid
classDiagram
    class StorageRate {
        -String id
        -String unitId
        -Instant effectiveFrom
        -BillingPeriod period
        -BigDecimal baseRate
        -BigDecimal energyRate
        -BigDecimal ventilationRate
        -String currency
        +StorageRate(String id, String unitId, Instant from, BillingPeriod period, BigDecimal base, BigDecimal energy, BigDecimal ventilation)
        +StorageRate(String id, String unitId, Instant from, BillingPeriod period, BigDecimal base, BigDecimal energy, BigDecimal ventilation, String currency)
    }
    class StorageCharge {
        -String id
        -StorageBatch batch
        -Instant start
        -Instant end
        -BigDecimal quantityKg
        -BigDecimal amount
        -String invoiceId
        +StorageCharge(StorageBatch batch, Instant start, Instant end, BigDecimal quantityKg, BigDecimal amount)
    }
    class Invoice {
        -String id
        -Customer owner
        -Warehouse warehouse
        -List~InvoiceItem~ items
        -List~InvoicePayment~ payments
        -InvoiceStatus status
        -Instant issuedAt
        +Invoice(String id, Customer owner, Warehouse warehouse)
        +addStorageCharge(StorageCharge charge) InvoiceItem
        +addHandlingCharge(String description, BigDecimal amount) InvoiceItem
        +removeDraftItem(String itemId) void
        +issue(WarehouseManager manager, Instant at) void
        +recordPayment(String paymentId, BigDecimal amount, String reference, WarehouseManager manager, Instant at) void
        +total() BigDecimal
        +paid() BigDecimal
    }
    class InvoiceItem {
        -String id
        -String invoiceId
        -String description
        -BigDecimal amount
        -StorageCharge charge
        ~InvoiceItem(String id, String invoiceId, String description, BigDecimal amount, StorageCharge charge)
    }
    class InvoicePayment {
        -String id
        -BigDecimal amount
        -String receiptReference
        -Instant paidAt
        ~InvoicePayment(String id, BigDecimal amount, String reference, Instant at)
    }
    class BillingService {
        +calculateCharge(StorageUnit unit, StorageRate rate, BigDecimal quantityKg, Instant start, Instant end) BigDecimal
        +estimate(StorageBatch batch, Instant asOf) BigDecimal
        +estimate(StorageBatch batch, Instant asOf, BigDecimal handlingCost) BigDecimal
    }
    Invoice "1" *-- "0..*" InvoiceItem : exclusive lifetime
    Invoice "1" -- "0..*" InvoicePayment : receipts
    StorageCharge "0..1" -- "0..1" InvoiceItem : claimed once
    StorageBatch "0..*" -- "1" StorageRate : immutable snapshot
    BillingService ..> StorageUnit : polymorphic rate
```

## Interfaces and forecast dependency

```mermaid
classDiagram
    class AIProvider {
        <<interface>>
        +recommend(RecommendationContext context) AIRecommendation*
    }
    class MarketDataProvider {
        <<interface>>
        +fetchPrices(Product product, String market, LocalDate from, LocalDate to) List~MarketPriceRecord~*
    }
    class PriceForecastingStrategy {
        <<interface>>
        +forecast(List~MarketPriceRecord~ observations, LocalDate targetDate) PriceForecast*
    }
    class CsvMarketDataProvider {
        -Path file
        +CsvMarketDataProvider(Path file)
        +fetchPrices(Product product, String market, LocalDate from, LocalDate to) List~MarketPriceRecord~
    }
    class UnavailableAIProvider {
        +recommend(RecommendationContext context) AIRecommendation
    }
    class SyntheticScenarioStrategy {
        -BigDecimal configuredPrice
        +SyntheticScenarioStrategy(BigDecimal configuredPrice)
        +forecast(List~MarketPriceRecord~ observations, LocalDate targetDate) PriceForecast
    }
    class MarketPriceRecord {
        -String productId
        -String market
        -LocalDate businessDate
        -BigDecimal pricePerKg
        -DataProvenance provenance
        +MarketPriceRecord(String productId, String market, LocalDate date, BigDecimal price, DataProvenance provenance)
    }
    class PriceForecast {
        -String productId
        -String market
        -LocalDate asOfDate
        -LocalDate targetDate
        -BigDecimal predictedPrice
        -DataProvenance inputProvenance
        -String method
        +PriceForecast(String productId, String market, LocalDate asOf, LocalDate target, BigDecimal price, DataProvenance provenance, String method)
    }
    class RecommendationContext {
        -String batchId
        -long batchVersion
        -BigDecimal availableKg
        +RecommendationContext(StorageBatch batch)
    }
    class AIRecommendation {
        -RecommendationAction action
        -String status
        -String explanation
        +AIRecommendation(RecommendationAction action, String status, String explanation)
    }
    class ProfitAnalysis {
        -BigDecimal revenue
        -BigDecimal initialCost
        -BigDecimal storageCost
        -BigDecimal transportCost
        -BigDecimal otherCost
        -String assumptions
        +ProfitAnalysis(BigDecimal revenue, BigDecimal initial, BigDecimal storage, BigDecimal transport, BigDecimal other, String assumptions)
        +getNetProfit() BigDecimal
    }
    class ProfitAnalysisService {
        -BillingService billing
        +ProfitAnalysisService(BillingService billing)
        +analyze(StorageBatch batch, PriceForecast forecast) ProfitAnalysis
        +analyze(StorageBatch batch, PriceForecast forecast, BigDecimal transportCost) ProfitAnalysis
        +analyze(SalesTransaction sale) ProfitAnalysis
    }
    AIProvider <|.. UnavailableAIProvider
    MarketDataProvider <|.. CsvMarketDataProvider
    PriceForecastingStrategy <|.. SyntheticScenarioStrategy
    ProfitAnalysisService ..> PriceForecast : temporary parameter
    ProfitAnalysisService ..> ProfitAnalysis : produces
```

## Local operation service and exceptions

```mermaid
classDiagram
    class InventoryService {
        -BillingService billing
        -Set~String~ requestIds
        -Set~String~ depositIds
        +InventoryService(BillingService billing)
        +deposit(String batchId, StockDeposit deposit, StorageUnit unit, LocalDate expiry) StorageBatch
        +submitSaleIntent(SaleIntent intent) void
        +release(String releaseId, WithdrawalRequest request, User staff, Instant at) StockRelease
        +executeDirectSale(String releaseId, SaleIntent intent, String saleId, User staff, Instant at) StockRelease
        +recordSale(String saleId, StockRelease release, Customer owner, BigDecimal quantity, BigDecimal revenue, BigDecimal transport, BigDecimal other, Instant at) SalesTransaction
    }
    class StockPilotException {
        <<abstract>>
        #StockPilotException(String message)
        #StockPilotException(String message, Throwable cause)
    }
    class CapacityExceededException {
        +CapacityExceededException(String message)
    }
    class InsufficientStockException {
        +InsufficientStockException(String message)
    }
    class IncompatibleStorageException {
        +IncompatibleStorageException(String message)
    }
    class InvalidTransactionException {
        +InvalidTransactionException(String message)
    }
    class InsufficientMarketDataException {
        +InsufficientMarketDataException(String message)
    }
    RuntimeException <|-- StockPilotException
    StockPilotException <|-- CapacityExceededException
    StockPilotException <|-- InsufficientStockException
    StockPilotException <|-- IncompatibleStorageException
    StockPilotException <|-- InvalidTransactionException
    StockPilotException <|-- InsufficientMarketDataException
    InventoryService ..> StorageBatch : coordinates
    InventoryService ..> StockRelease : registers
```

## Relationship semantics verified against source and tests

| Relationship | Actual source mechanism and business meaning | Test |
| --- | --- | --- |
| Association | StorageBatch.getOwner derives the Customer through deposit/request; operator never acquires goods | sameProductForTwoCustomersKeepsSeparateOwnedBatches |
| Aggregation | Warehouse.attachUnit accepts an existing unit; detachEmptyUnit returns the same object and refuses occupied units | aggregationPreservesDetachedUnitAndBlocksOccupiedDetach |
| Composition | Invoice creates package-constructed InvoiceItem instances, controls draft removal and returns immutable copies; charge ownership is exclusive | sameChargeCannotBelongToTwoInvoices |
| Generalization | Explicit extends on User/Customer and StorageUnit descendants with real validation/rate overrides | staffManagerAndAdminCapabilitiesDiffer; subtypeOverridesSelectOnlyApplicableSurcharge |
| Realization | Explicit implements on local CSV, unavailable AI and synthetic scenario providers | marketInterfaceReadsAndFiltersSyntheticLocalFile; unavailableAiIsExplicitAndCannotMutateItsSnapshot |
| Dependency | ProfitAnalysisService uses an immutable PriceForecast parameter and stores no forecast field | forecastDependencyIsASeparatedSyntheticScenario |

Multiplicity describes registered successful local operations. A draft invoice may contain zero lines; issue requires at least one. Issued invoices are retained, not deletable composition examples. Equipment can exist unassigned and only be reassigned when empty; historical batches retain original ownership/facility. Exact generic types and omitted getters/private helpers remain visible in source.

Phase 02 future classes such as GeminiProvider and the production MA7 strategy are deferred, not drawn as implemented. Source-to-UML checks verify class/method names and extends/implements edges; relationship lifecycle behavior is tested. Diagrams have been reviewed statically, not visually rendered.

## Phase05 implemented catalog integration

```mermaid
classDiagram
    class CatalogRepository {
        <<interface>>
        +category(id)
        +product(id)
        +warehouse(id)
        +unit(id)
        +rates(unitId)
    }
    class JdbcCatalogRepository {
        +category(id)
        +product(id)
        +warehouse(id)
        +unit(id)
        +rates(id)
    }
    class StorageUnitFactory {
        +create(id, type, capacity, conditions)
    }
    class CatalogService {
        +compatible(actorId, productId, unitId)
        +assignUnit(actorId, unitId, warehouseId, key)
        +addRate(actorId, unitId, from, period, base, energy, ventilation, key)
    }
    class CatalogController {
        +compatibility(p, id, productId)
    }
    CatalogRepository <|.. JdbcCatalogRepository
    CatalogController --> CatalogService
    CatalogService --> CatalogRepository
    JdbcCatalogRepository --> StorageUnitFactory
    StorageUnitFactory ..> StorageUnit
    CatalogService ..> StorageUnit
    CatalogService ..> StorageRate
```

The original Warehouse aggregation and Product-category association diagrams remain valid. Persistence reconstruction restores those relationships with actual objects; [source/test/viva evidence](CATALOG_AND_FACILITY_OOP.md). No stock allocation is performed.

## Phase06 implemented inventory boundary

```mermaid
classDiagram
    class InventoryRepository {
        <<interface>>
        +request(id)
        +batch(id)
        +insertBatch(batch, inspectionId)
    }
    class JdbcInventoryRepository {
        +request(id)
        +batch(id)
        +insertBatch(b, inspection)
    }
    class IntakeService {
        +completeDeposit(actorId, requestId, unitId, acceptedKg, cost, expiry, key)
        +allocations(actorId, id)
        +batch(actorId, id)
    }
    class InventoryController {
        +batch(p, id)
    }
    class InventoryData
    class InventoryFilter {
        +getWarehouseId()
        +getOwnerId()
    }
    InventoryRepository <|.. JdbcInventoryRepository
    InventoryController --> IntakeService
    IntakeService --> InventoryRepository
    IntakeService --> CatalogRepository
    InventoryRepository ..> InventoryData
    InventoryRepository ..> InventoryFilter
    IntakeService ..> StorageRequest
    IntakeService ..> StockDeposit
    IntakeService ..> StorageBatch
    IntakeService ..> InventoryService
```

The original user/storage hierarchies, Warehouse aggregation and batch/customer association remain unchanged. Persistence projections do not replace the domain objects used during successful intake. [Source/test/viva evidence](INVENTORY_OOP_EVIDENCE.md).

V6 incremental trace: `User <|-- MarketAdministrator`; shared reporting uses `MarketReportingRepository` with web/native adapters. Market-only authority, conservative maintenance and source-selection evidence/explanations are recorded in [OOP_CONCEPT_MAPPING.md](OOP_CONCEPT_MAPPING.md) under V6; no new academic validation claim.

### V12 conversation collaborators

ProductConversation depends on its ContextLoader, Storage and Provider interfaces. The web and Android adapters implement these interfaces for their respective runtimes.
