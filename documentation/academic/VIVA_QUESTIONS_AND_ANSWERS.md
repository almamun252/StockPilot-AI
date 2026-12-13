# Viva questions and answers - actual Phase 03 core

These answers refer to implemented source and executed tests, not hidden framework behavior. Use the [mapping](OOP_CONCEPT_MAPPING.md) for exact excerpts/methods and test links. Final teacher/rubric sign-off and the deferred GUI objective remain outstanding.

| Concept / source | Expected question | Simple answer | Real business purpose |
| --- | --- | --- | --- |
| Java programming fundamentals / [StorageConsoleDemo](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StorageConsoleDemo.java) | Why keep reading after bad input? | The input has not changed inventory; the user can correct it. | Prevent malformed stock requests. |
| Classes and objects / [StorageBatch](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java) | What does a batch represent? | One accepted owner/product deposit stored in one unit. | Trace separately owned goods. |
| Class members and methods / [Product](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/product/Product.java) | Is a Product the customer's inventory? | No; it is the shared definition. Each batch tracks ownership and quantity. | Reject unsupported storage modes. |
| Constructors / [StorageRate](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java) | Why validate in the constructor? | Every usable rate starts valid, before calculations or allocation. | Keep lifetime billing terms trustworthy. |
| Encapsulation / [StorageBatch](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java) | Why no setRemainingKg? | It could silently erase stock without a release and movement. | Prevent negative stock and half-completed operations. |
| Inheritance / [Farmer](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Farmer.java) | What is inherited? | User identity/contact behavior; Farmer overrides its role and request validation. | Separate own-harvest and acquired-lot evidence. |
| Abstraction / [StorageUnit](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java) | Why abstract? | A generic unit cannot choose a real storage mode's compatibility and charges. | Use a shared allocation contract. |
| Polymorphism / [StoragePolymorphismDemo](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java) | What determines the method executed? | The object's concrete runtime class. | Calculate applicable operating costs through one flow. |
| Method overloading / [BillingService](../../backend-java/src/main/java/bd/edu/diu/stockpilot/service/BillingService.java) | Overloading versus overriding? | Overloads differ in parameters; overrides replace an inherited method. | Provide clear cost estimates. |
| Method overriding / [ColdStorage](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/ColdStorage.java) | What does @Override check? | The method implements or overrides an existing contract. | Charge the appropriate component. |
| Interfaces / [UnavailableAIProvider](../../backend-java/src/main/java/bd/edu/diu/stockpilot/local/UnavailableAIProvider.java) | Is this Gemini? | No; it is an explicit disabled-provider fallback. Gemini is deferred. | Handle unavailable AI honestly without changing stock. |
| Scanner class / [StorageConsoleDemo](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StorageConsoleDemo.java) | Does reading input change stock? | No; only a later validated release changes stock. | Collect a valid withdrawal quantity. |
| Math class / [ForecastConsoleDemo](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ForecastConsoleDemo.java) | Why not use Math for BDT? | Money uses BigDecimal; only a nonmonetary display percentage uses double. | Display the difference between synthetic scenario and reference. |
| String class / [CsvPriceReader](../../backend-java/src/main/java/bd/edu/diu/stockpilot/util/CsvPriceReader.java) | Why Locale.ROOT? | Normalization should not depend on a machine's display locale. | Select the requested local market records. |
| Arrays / [StoragePolymorphismDemo](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java) | Can an abstract type be the array element type? | Yes; the actual elements are concrete subclass objects. | Inspect compatibility and charges across modes. |
| Basic Java I/O / [CsvPriceReader](../../backend-java/src/main/java/bd/edu/diu/stockpilot/util/CsvPriceReader.java) | What closes the reader if parsing fails? | Try-with-resources closes it automatically. | Provide labeled synthetic market observations. |
| Type casting / [StoragePolymorphismDemo](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java) | Should authorization depend on this cast? | No; capabilities and resource checks are separate. | Show the configured frozen profile; rules still use polymorphism. |
| Super keyword / [Farmer](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Farmer.java) | Does super create another independent user? | No; it initializes the parent portion of the same object. | Construct valid customer identities. |
| Association / [StorageBatch](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java) | Who owns the stored goods? | The request's farmer/trader, never the warehouse operator. | Keep identical products from different owners separate. |
| Aggregation / [Warehouse](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/Warehouse.java) | What survives detachment? | The same unit object, its identity and retained history. | Reassign empty infrastructure without deleting it. |
| Composition / [InvoiceItem](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/InvoiceItem.java) | Does composition mean delete paid invoices? | No; only draft items can be removed. Issued history is retained. | Preserve invoice-line ownership and prevent duplicate charges. |
| Dependency / [ProfitAnalysisService](../../backend-java/src/main/java/bd/edu/diu/stockpilot/service/ProfitAnalysisService.java) | Does the service store a forecast field? | No; it uses the supplied immutable forecast during the call. | Compute a deterministic labeled financial scenario. |
| Exception handling / [ExceptionAndFileDemo](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ExceptionAndFileDemo.java) | Why catch a specific exception? | It distinguishes an expected stock failure from unrelated defects. | Reject excessive withdrawals without corrupting inventory. |
| UML class modeling / [User](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/User.java) | What does a hollow triangle show? | Generalization toward the superclass, or dashed realization toward an interface. | Document how roles and inventory objects interact. |
| UML to Java code conversion / [GeneralStorage](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/GeneralStorage.java) | How is conversion checked? | Source inheritance/methods are compared with UML, then behavior is tested. | Preserve equipment-specific behavior in readable Java. |
| Constructor overloading / [StorageRate](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java) | Does this duplicate validation? | No; this delegates to the full constructor. | Make initial-currency defaults clear. |
| Abstract classes and abstract methods / [Customer](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Customer.java) | Can Customer be instantiated? | No; instantiate Farmer or Trader. | Avoid meaningless customer instances. |
| Compile-time polymorphism / [BillingService](../../backend-java/src/main/java/bd/edu/diu/stockpilot/service/BillingService.java) | What selects an overload? | The compile-time parameter types and argument count. | Offer readable cost-estimate calls. |
| Runtime polymorphism / [StorageUnit](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java) | Is this a large switch? | No; each concrete unit overrides its own behavior. | Use correct energy or ventilation charges. |
| Access modifiers / [StorageBatch](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java) | Why is the batch constructor not public? | A unit creates it only after compatibility and capacity checks. | Prevent unallocated or freely editable batches. |
| This keyword / [StorageRate](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java) | What does this(...) mean? | Call another constructor on the same object. | Build correct immutable rate snapshots. |
| Try, catch, finally, throw, and throws / [ExceptionAndFileDemo](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ExceptionAndFileDemo.java) | Why not catch generic Exception? | That would hide unrelated programming and I/O errors. | Explain rejection and propagate unexpected I/O failure. |
| Custom exceptions using inheritance / [InsufficientStockException](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/InsufficientStockException.java) | Why a custom exception? | Insufficient stock is more meaningful than a generic failure. | Tell callers why a release cannot proceed. |
| Collections / [Invoice](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/Invoice.java) | Why use this feature here? | Callers cannot mutate internal aggregate collections. | Protect invoice contents. |
| Generics / [StorageUnit](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java) | Why use this feature here? | Avoid casts and mixed record types in inventory. | Keep the unit's occupancy inputs typed. |
| Enums / [BillingPeriod](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/BillingPeriod.java) | Why use this feature here? | Avoid ambiguous period strings and month-length guesses. | Calculate reproducible billing. |
| Static / [DecimalCodec](../../backend-java/src/main/java/bd/edu/diu/stockpilot/util/DecimalCodec.java) | Why use this feature here? | There is no per-object conversion state. | Encode money exactly without database access. |
| Final / [StorageRate](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java) | Why use this feature here? | Later rate changes must not alter existing charges. | Preserve billing history. |

## Additional practical questions

- **Is a simulated scenario an accurate forecast?** No. The local strategy is configured input, explicitly labeled SIMULATED/NOT_A_PREDICTION. Production forecasting is Phase 09.
- **Are Java 21 runtime tests complete?** No. The build uses release21 and bytecode major 65, but tests/demos ran on installed Java 25.
- **Does a class capability authorize an HTTP user?** No. These are local domain guards; authentication, DTO validation and production authorization are Phase 04/later.
- **Why does a later sale not reduce stock?** The physical release already reduced it. Sale allocation is bounded by unsold released quantity.
- **What happens to a failed release?** Validation, money calculation and record preparation occur before batch changes. Tests prove insufficient quantity/overflow leave stock, history and charges unchanged.
- **What remains incomplete?** Phase04 accounts and Phase05 catalog/facility persistence are verified. Production inventory/deposit/withdrawal workflows remain future work. Frontend, live data/AI/production forecasts, Swing, invoice void/refunds, disposal/transfers and batch-linked handling allocation are future work.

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

### V12 product conversations

**How does StockPilot stop an answer from changing inventory?** ProductConversation gives the provider a bounded context and accepts text and evidence card labels. Existing application workflows handle authorized inventory changes after user confirmation.
