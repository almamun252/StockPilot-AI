# Presentation guide - runnable Phase 03 Java

All five console scenarios use actual domain classes. Java 25 currently runs the Java 21-targeted core. No Spring Boot, database, React, network service or API key is needed to run the demos after build dependencies are cached.

## Build and run in Windows PowerShell

From the project root:

```powershell
.\scripts\Test-JavaCore.ps1 -Clean
```

This runs the pinned Maven Wrapper clean verification,78 JUnit tests, and RunAllDemos. It uses only process-local settings and project-local caches; it restores environment variables afterwards. Initial Maven dependency downloads require HTTPS. Source encoding is UTF-8.

For individual demos after a successful build:

```powershell
Set-Location .\backend-java
java -cp target/classes bd.edu.diu.stockpilot.demo.StorageConsoleDemo
java -cp target/classes bd.edu.diu.stockpilot.demo.StorageConsoleDemo --interactive
java -cp target/classes bd.edu.diu.stockpilot.demo.StoragePolymorphismDemo
java -cp target/classes bd.edu.diu.stockpilot.demo.BillingConsoleDemo
java -cp target/classes bd.edu.diu.stockpilot.demo.ForecastConsoleDemo
java -cp target/classes bd.edu.diu.stockpilot.demo.ExceptionAndFileDemo
java -cp target/classes bd.edu.diu.stockpilot.demo.RunAllDemos
```

The interactive command waits for input; try `bad`, then `400` to show validation/retry. Other commands use deterministic synthetic fixtures. Run from backend-java so the local CSV resolves. File output is under ignored target/demo-output, never production data.

## Verified demonstration results

| Demo | Core concepts and actual observed result |
| --- | --- |
| StorageConsoleDemo | Constructs Farmer/Trader and owned batch; Scanner/encapsulation/partial release.1000kg ->600kg; closed charge1500.00 BDT |
| StoragePolymorphismDemo | Four real unit types in an array, overrides, safe guarded cast and configured compatibility.1000kg/day charges500.00/700.00/700.00/600.00 BDT |
| BillingConsoleDemo | Rate/estimate overloads, partial/full quantity segments, invoice composition, receipt balance and empty-unit aggregation. Total 2100.00, paid 1000.00, outstanding 1100.00 BDT; detached unit survives |
| ForecastConsoleDemo | Reads3 SIMULATED CSV rows through an interface; configured35.00 price, approximate16.67% relative display, scenario net12525.00 BDT; AI INSUFFICIENT_DATA/PROVIDER_UNAVAILABLE |
| ExceptionAndFileDemo | Rejects1001kg withdrawal while1000kg remains, explains custom exception/finally and completes a real UTF-8 file round trip |

RunAllDemos executes every listed noninteractive main method. DemoExecutionTest also executes each individually and asserts important outcomes. Scanner retry was additionally exercised with piped bad/400 interactive input. All products, prices, temperature ranges and shelf lives are synthetic; the scenario is **not a production forecast or AI prediction**.

## Explain the source in this order

Use the short [Java walkthrough](JAVA_WALKTHROUGH.md): checks/decimals -> user hierarchy -> product/conditions -> unit hierarchy/warehouse -> request/intake -> batch/release -> billing/invoice -> sale/profit -> interfaces/local providers -> tests/demos. Keep [actual UML](UML_CLASS_DIAGRAM.md) and [38 concept evidence records](OOP_CONCEPT_MAPPING.md) open. Explain each class purpose, important fields, constructor validation, method-call effects, collaboration and real business reason. Avoid relying on framework vocabulary.

## Academic readiness and deferred work

- Official25 lecture topics have actual source/test evidence; four CLOs have core examples.
- Constructor overloading, abstract methods, this/super, compile/runtime dispatch, modifiers and full exception syntax have explicit source.
- Collections/generics/enums/static/final are supplementary. A full multithreading example is deferred until meaningful scheduling/concurrency work.
- The separate event-driven Java GUI objective is **not implemented**. Optional Swing billing would use a button listener and the same BillingService; do not implement until academic necessity is confirmed. React remains primary.
- Source/class/method/test/excerpt links are verified. Diagrams are statically source-checked, not visually rendered.
- Java 21-target bytecode/API compatibility is verified by release21 compilation and class-file major 65. Actual execution tests ran on Java 25; Java 21 runtime execution is not verified.
- Students must still rehearse and obtain instructor/rubric confirmation; no full official-course sign-off is claimed.

Historical Phase03 scope excluded production integration. Phase04 later authorized account infrastructure, whose runtime acceptance remains pending. Frontend, live data/AI, production forecasts, Swing and deployment remain deferred.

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

### V12 demonstration

Open Smart Advice for one stock item, choose a suggested question, ask a follow-up, and reopen the saved discussion from Chat History. With the AI provider unavailable, use a suggested question to show the labeled local guidance.
