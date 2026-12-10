# Phase 03 completion report

Date: **2026-12-10, Asia/Dhaka**. Project: **Smart Storage and Market Prediction System / StockPilot AI**.

## 1. Implementation summary

**Phase 03 completed. Phase 04 has not started and requires explicit approval.** Implemented a framework-independent Java core in the explicitly requested `backend-java/` module: 74 production/demo source files, six JUnit test classes,78 passing tests and five runnable console scenarios. The complete clean build and all examples ran successfully on installed Microsoft Java 25.0.4.1 with release21 compilation.

No production Spring/HTTP/authentication, JWT/session API, SQLite persistence, React, external AI, live collection, production statistical forecasting, Swing or deployment was implemented. Existing Phase 01/02 design files and empty backend scaffold were reviewed and retained. No Git commit, remote or global tool setting change was made.

## 2. Build environment and pinned dependencies

| Item | Version/result |
| --- | --- |
| Installed runtime/compiler | Microsoft OpenJDK / javac25.0.4.1 |
| Compilation target | Java 21 via maven.compiler.release=21; all class files major 65 |
| Maven distribution | 3.9.11, verified through project wrapper |
| Maven Wrapper | 3.3.4 only-script, official scripts with Apache headers |
| Maven Compiler Plugin | 3.14.1 |
| Maven Surefire Plugin | 3.5.4 |
| JUnit Jupiter | 5.12.2, test scope only |
| Resources / Jar / Clean plugins | 3.3.1 / 3.4.2 / 3.4.1 |
| Encoding | UTF-8 source/reporting and local fixture I/O |
| Core runtime dependencies | Only standard java.base; no external runtime library |
| Java 21 runtime execution | Not performed: no configured Java 21 runtime available in inspected locations |

The Maven ZIP was downloaded from Maven Central, checked against its published SHA512, and pinned with SHA256 `0d7125e8c91097b36edb990ea5934e6c68b4440eef4ea96510a0f6815e7eeadb`. Distribution checksum and version are in the project wrapper properties; no commit has been created. [Maven Wrapper documentation](https://maven.apache.org/tools/wrapper/), [release targeting guide](https://maven.apache.org/guides/mini/guide-java-target.html), [JUnit 5 guide](https://docs.junit.org/5.12.2/user-guide/).

`scripts/Test-JavaCore.ps1` keeps wrapper/dependency/temp output in the module, checks native exit codes, and restores process environment variables. No globally installed Maven is required. Maven's bundled Guice emits a Java 25 deprecated Unsafe warning; it did not fail verification and is not a core-domain/runtime dependency.

## 3. Actual Java package structure

Root: `backend-java/src/main/java/bd/edu/diu/stockpilot/`.

```text
domain/
  user/        User, Customer, Farmer, Trader, staff/manager/admin
  product/     ProductCategory, Product
  storage/     Warehouse, configurable conditions, unit hierarchy,
               requests/intake, batch, quality, withdrawal/release, movements
  billing/     immutable rates/charges, Invoice, owned items, payments
  sales/       SaleIntent, SalesTransaction
  market/      observations, scenario/forecast value, financial result,
               immutable recommendation snapshot/fallback
  enums/       typed roles, capabilities, storage/period/provenance/states
  exception/   meaningful domain runtime-exception family
  port/        AIProvider, MarketDataProvider, PriceForecastingStrategy
service/       BillingService, InventoryService, ProfitAnalysisService
local/         CSV observations and explicit unavailable-AI implementation
util/          checks, exact decimal codecs, strict fixture CSV reader
demo/          five runnable scenarios, shared synthetic fixtures, runner
  provider/    configured SIMULATED scenario, not a prediction algorithm
```

Tests are under `backend-java/src/test/java/bd/edu/diu/stockpilot/`. No empty controller/repository/framework classes were added merely to match a package diagram.

## 4. Created and updated files

Created module build files: `backend-java/pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/maven.config`, `.mvn/wrapper/maven-wrapper.properties`, `.mvn/wrapper/maven-distribution.sha512` and module `README.md`. Added74 Java production/demo sources, six Java test sources, and `src/main/resources/demo-market-prices.csv` (synthetic only). Exact source inventory is at the end of this report and the [class catalog](academic/JAVA_CLASS_EXPLANATION.md).

Created [Test-JavaCore.ps1](../scripts/Test-JavaCore.ps1), [verify_academic_docs.py](../scripts/verify_academic_docs.py), [JAVA_WALKTHROUGH.md](academic/JAVA_WALKTHROUGH.md), and this completion report.

Updated all six canonical academic documents: [mapping](academic/OOP_CONCEPT_MAPPING.md), [class explanations](academic/JAVA_CLASS_EXPLANATION.md), [UML](academic/UML_CLASS_DIAGRAM.md), [business explanations](academic/BUSINESS_LOGIC_EXPLANATION.md), [viva questions/answers](academic/VIVA_QUESTIONS_AND_ANSWERS.md), [presentation guide](academic/PRESENTATION_GUIDE.md).

Updated `AGENTS.md`, root README, .gitignore, official syllabus record, requirements, roadmap, architecture decisions, system architecture, project overview, business workflows, navigation mapping and development progress to distinguish actual core behavior from future production integration. Existing SQL schema was not changed in Phase 03.

Generated caches, wrapper bootstrap downloads, test reports, JAR/class files and demo output are ignored build artifacts. They are not production data or separate business implementations.

## 5. Implemented classes and responsibilities

The [actual class catalog](academic/JAVA_CLASS_EXPLANATION.md) covers every source file and important methods. Highlights:

| Model/service | Actual responsibility |
| --- | --- |
| User/Customer hierarchy | Valid identity/contact, meaningful farmer/trader origin checks, coarse role capabilities |
| Product/StorageConditions/unit hierarchy | Configured requirements, mode allowlists, environment compatibility and overridden charge components |
| Warehouse | Independent-unit aggregation, operational assignment and derived capacity |
| StorageRequest/StockDeposit/StorageBatch | Approval/intake evidence, owner association, guarded stock, immutable accepted rate and history |
| WithdrawalRequest/StockRelease/StockMovement | Physical release once, approval/time/quantity checks and traceable immutable movement evidence |
| BillingService/StorageRate/StorageCharge | Exact quantity/time segment calculation and stable historical terms |
| Invoice/InvoiceItem/InvoicePayment | Exclusive line ownership, draft/issue invariants, receipt/overpayment/duplicate checks |
| SaleIntent/SalesTransaction | Owner-confirmed direct terms; release-bounded sales with residual cost conservation |
| InventoryService | Canonical local registries and duplicate-operation identity checks, not durable transaction infrastructure |
| ProfitAnalysisService/PriceForecast/ProfitAnalysis | Temporary forecast dependency and deterministic realized/scenario finances |
| Three ports and local implementations | Replaceable contracts, actual local fixture I/O, honest synthetic scenario and unavailable-provider fallback |

## 6. Implemented OOP concepts

All important mechanisms are visible in explicit source: private fields, constructors/accessors, validated mutation, extends, implements, @Override, abstract declarations, this/super, overloads, safe exception syntax and simple loops. No Lombok, reflection, annotation-heavy domain, stream-heavy logic or generated accessors are used.

Six relationships have actual source and behavior evidence: Customer–StorageBatch association; Warehouse–StorageUnit aggregation; Invoice–InvoiceItem composition; User/storage generalization; provider realization; ProfitAnalysisService–PriceForecast dependency. Actual lifecycle semantics are documented and tested. Invoice composition does not imply deleting issued financial history.

## 7. Official syllabus coverage matrix

The [canonical mapping](academic/OOP_CONCEPT_MAPPING.md) contains one evidence record per topic below. This report is a dated summary, not a competing mapping.

| Explicit supplied lecture topic | Actual example / verification status |
| --- | --- |
| Java programming fundamentals | Scanner loop, branches, validation, arithmetic; verified |
| Classes and objects | Allocated owner-linked batch and product objects; verified |
| Class members and methods | Explicit Product and batch fields/behavior; verified |
| Constructors | Validated StorageRate and identity construction; verified |
| Encapsulation | Private remaining quantity and guarded release; verified |
| Inheritance | User/Customer/Farmer/Trader and storage hierarchies; verified |
| Abstraction | Abstract identity/customer/equipment contracts; verified |
| Polymorphism | Equipment dispatch through StorageUnit reference; verified |
| Method overloading | Billing estimate default/explicit handling; verified |
| Method overriding | Compatibility/operating-rate and origin validation; verified |
| Interfaces | Three ports realized by local implementations; verified |
| Scanner class | Actual interactive and sample input/retry; verified |
| Math class | Approximate nonmonetary relative percentage only; verified |
| String class | Normalization/nonblank validation and parsing; verified |
| Arrays | Four actual equipment objects in StorageUnit[]; verified |
| Basic Java I/O | Bounded UTF-8 CSV read and file round trip; verified |
| Type casting | instanceof-guarded console downcast; verified |
| Super keyword | Parent invariant constructor initialization; verified |
| Association | Derived customer ownership through deposit/request; verified |
| Aggregation | Same empty equipment object survives detach/reassign; verified |
| Composition | Invoice-only item construction/editing/charge ownership; verified |
| Dependency | Temporary immutable forecast parameter in analysis; verified |
| Exception handling | Specific stock failures and checked I/O handling; verified |
| UML class modeling | Canonical actual member/visibility/relationship diagrams; source-checked |
| UML to Java code conversion | Approved abstractions/relations translated into explicit source, compared with current UML and behavior tests; verified at core level |

Eight related topic groups and five supplementary features also have actual evidence: constructor overloading; abstract classes/methods; compile/runtime polymorphism; modifiers; this; try/catch/finally/throw/throws; exception inheritance; collections, generics, enums, static and final. A full multithreading example is deferred until useful scheduling/concurrency work.

The separate official **event-driven Java GUI objective is not implemented**. Swing was explicitly prohibited in this phase and still requires academic-necessity confirmation. Therefore **complete official-course coverage/final academic validation is not claimed**, despite evidence for the25 explicitly listed lecture topics.

CLO1 is supported by real model/relationship evidence; CLO2 by readable structured Java and I/O/exception examples; CLO3 by inheritance/dispatch; CLO4 by business invariants/calculations. Final university grading/rubric validation remains external.

## 8. Actual source evidence for each concept

The mapping has **38 evidence records**, each containing concept name, official/related/supplementary reference, status, exact Java path, class/method/member, copied source excerpt, how/why, real business purpose, simple viva explanation, relevant **executed passing test**, and expected viva question/answer. Test references and excerpts are machine-checked against actual files/Surefire results by verify_academic_docs.py.

The canonical [UML](academic/UML_CLASS_DIAGRAM.md) lists actual constructors/selected members and uses proper relationship/cardinality notation. Future GeminiProvider/production forecasting classes are not drawn as implemented. Diagrams are statically source-reviewed; visual rendering is not claimed.

The academic verifier passed 38 excerpt/test records and 51 UML class/member definitions, all inheritance/realization edges and the six required relationship patterns. It checked 418 local links across 27 Markdown files, including the complete source inventory. Runtime source has no Spring/persistence/Lombok/reflection/HTTP/Swing imports or stream pipelines.

## 9. Unit tests and results

Final command: `.\scripts\Test-JavaCore.ps1 -Clean`.

| Test class | Tests | Failures/errors/skips |
| --- | ---: | --- |
| BillingAndInvoiceTest |15|0/0/0|
| DemoExecutionTest |5|0/0/0|
| PortsAndFileTest |11|0/0/0|
| SalesAndProfitTest |12|0/0/0|
| StorageAndInventoryTest |23|0/0/0|
| UserAndProductTest |12|0/0/0|
| **Total** |**78**|**0/0/0**|

The first71-test run exposed three real defects: failed issue left a timestamp, malformed dates escaped IOException wrapping, and oversized display names were accepted. All were fixed. Additional owner/capacity/sale-record regressions were added and the complete clean suite rerun successfully. Surefire XML/text reports are under ignored backend-java/target/surefire-reports; assertions use deterministic inputs/timestamps.

Tests cover invalid identity/quantity/rates/precision/capacity; origin/capability behavior; allocation/compatibility; owner and assignment guards; partial/full/excessive/duplicate releases; failed-operation invariants; rate changes; elapsed-time/monthly/rounding policies; invoice ownership/payment state; direct/later sales, duplicates/excess allocation and cost residuals; profit/loss; local contracts and I/O failures. They do not substitute for future production integration/security/concurrency tests.

## 10. Console demonstration results

All five individual mains were run by DemoExecutionTest and directly through RunAllDemos; the runner itself executed successfully. Additional piped `bad`/`400` input exercised the interactive Scanner retry path.

| Demo | Verified outcome |
| --- | --- |
| StorageConsoleDemo | Constructs Farmer/Trader; partial withdrawal1000->600kg, charge1500.00 BDT |
| StoragePolymorphismDemo | Four configured modes;1000kg/day charges500.00/700.00/700.00/600.00; compatibility and safe cast |
| BillingConsoleDemo | Partial/full segments total 2100.00, receipt1000.00, outstanding 1100.00; detached empty unit survives |
| ForecastConsoleDemo | Reads3 SIMULATED file rows; configured35.00 scenario,16.67% relative display, scenario net12525.00; explicit unavailable AI |
| ExceptionAndFileDemo | Excessive1001kg rejected,1000kg retained; catch/finally and UTF-8 file round trip |

Commands and expected output are in the [presentation guide](academic/PRESENTATION_GUIDE.md); teacher source order is in the [walkthrough](academic/JAVA_WALKTHROUGH.md). Every product, crop-like condition, shelf life and price is synthetic; no live forecast/AI accuracy is implied.

## 11. Java 21 compatibility verification status

- Release21 compilation succeeded on installed Java 25.
- Binary inspection found class-file major 65 only, the Java 21 format.
- jdeps reports only java.base for the packaged core; no Spring or external runtime dependency.
- Build,78 tests and all demos executed on Microsoft Java 25.0.4.1.
- **A Java 21 runtime was not executed.** No such configured runtime was found in inspected locations; no JDK was uninstalled and no global Java setting changed. Bytecode/API targeting is not misrepresented as target-runtime testing.

## 12. Business rules implemented

Positive bounded scale3 kg and exact scale2 BDT/scale6 rates; UUID/text/time validation; configured storage compatibility; derived capacity and owner-separated batches; accepted quantity <= approved request; lifetime immutable rates; old-quantity elapsed-time billing before partial/full release; no negative or duplicate inventory deduction; typed immutable movement history; exclusive invoice lines and stable issued content; bounded receipt balances; owner-intent direct sale; post-withdrawal sale allocation without stock mutation; cumulative sold<=released; cost residual conservation; deterministic profit including losses and separation from warehouse receipts. Time inputs are explicit whole-second instants; Dhaka business dates are explicit.

## 13. Known limitations

The core is a trusted local in-memory library. Use InventoryService/canonical aggregate objects as the local operation boundary. It does not authenticate callers, reconstruct untrusted DTOs, persist state, provide durable idempotency, database rollback/recovery, or cross-process concurrency guarantees. Synchronized guards are not claimed as production multi-aggregate transaction proof.

Storage profiles/shelf lives need verified business configuration. Current quality records do not automate spoilage deductions or production sale eligibility. Invoice void/waivers/refunds/credit notes and batch-linked handling attribution are deferred; handling lines are owner-level costs and are not silently allocated into sale profit. Complete source/provenance/evaluation/provider metadata belongs to later market/AI phases. No performance, security penetration or statistical accuracy claim is made.

## 14. Deferred features and syllabus gaps

Phase 04 authentication/user integration; later JDBC/SQLite migrations and production transaction/idempotency behavior; operational notification/quality automation; complete invoice corrections/handling allocation; disposal/transfers/ownership changes; REST/API integration; React/dashboard; licensed live market collection and evaluated MA7 baseline; Gemini/provider SDKs and complete validated recommendation schema; deployment and backups. Java GUI objective/Swing remains unimplemented pending necessity confirmation. A full supplementary multithreading example remains deferred; actual Java 21 runtime test remains pending.

## 15. Recommended Phase 04 next steps

After explicit approval, review supported Spring/security dependency versions and the approved session/CSRF/password-encoding plan, design safe user DTOs/account activation/assignment boundaries, enforce contextual ownership/capabilities outside trusted constructors, and add meaningful security/use-case tests. Keep the current plain Java core independent. Preserve later persistence/frontend/AI work in their own approved phases. Obtain Java 21 runtime and instructor/rubric/Swing decisions when available; update source-linked academic records with every change.

**Stop after Phase 03. Await user approval for Phase 04.**

## Exact created Java source inventory

This inventory is an index; responsibilities and important methods remain canonical in the class catalog.

- [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/BillingConsoleDemo.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/BillingConsoleDemo.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/DemoData.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/DemoData.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ExceptionAndFileDemo.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ExceptionAndFileDemo.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ForecastConsoleDemo.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ForecastConsoleDemo.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/provider/SyntheticScenarioStrategy.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/provider/SyntheticScenarioStrategy.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/RunAllDemos.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/RunAllDemos.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StorageConsoleDemo.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StorageConsoleDemo.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/Invoice.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/Invoice.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/InvoiceItem.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/InvoiceItem.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/InvoicePayment.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/InvoicePayment.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageCharge.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageCharge.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/AccountStatus.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/AccountStatus.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/BillingPeriod.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/BillingPeriod.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/DataProvenance.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/DataProvenance.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/InvoiceStatus.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/InvoiceStatus.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/MovementKind.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/MovementKind.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/Operation.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/Operation.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/ProductCondition.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/ProductCondition.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/RecommendationAction.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/RecommendationAction.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/RequestStatus.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/RequestStatus.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/Role.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/Role.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/SaleOrigin.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/SaleOrigin.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/StorageType.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/StorageType.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/WithdrawalStatus.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/WithdrawalStatus.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/CapacityExceededException.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/CapacityExceededException.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/IncompatibleStorageException.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/IncompatibleStorageException.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/InsufficientMarketDataException.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/InsufficientMarketDataException.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/InsufficientStockException.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/InsufficientStockException.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/InvalidTransactionException.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/InvalidTransactionException.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/StockPilotException.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/StockPilotException.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/market/AIRecommendation.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/market/AIRecommendation.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/market/MarketPriceRecord.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/market/MarketPriceRecord.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/market/PriceForecast.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/market/PriceForecast.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/market/ProfitAnalysis.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/market/ProfitAnalysis.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/market/RecommendationContext.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/market/RecommendationContext.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/port/AIProvider.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/port/AIProvider.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/port/MarketDataProvider.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/port/MarketDataProvider.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/port/PriceForecastingStrategy.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/port/PriceForecastingStrategy.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/product/Product.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/product/Product.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/product/ProductCategory.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/product/ProductCategory.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/sales/SaleIntent.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/sales/SaleIntent.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/sales/SalesTransaction.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/sales/SalesTransaction.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/ColdStorage.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/ColdStorage.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/GeneralStorage.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/GeneralStorage.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/IntakeInspection.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/IntakeInspection.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/QualityInspection.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/QualityInspection.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/RefrigeratedStorage.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/RefrigeratedStorage.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StockDeposit.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StockDeposit.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StockMovement.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StockMovement.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StockRelease.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StockRelease.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageConditions.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageConditions.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageRequest.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageRequest.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/VentilatedStorage.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/VentilatedStorage.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/Warehouse.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/Warehouse.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/WithdrawalRequest.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/WithdrawalRequest.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Customer.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Customer.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Farmer.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Farmer.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/SystemAdmin.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/SystemAdmin.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Trader.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Trader.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/User.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/User.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/WarehouseManager.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/WarehouseManager.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/WarehouseStaff.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/WarehouseStaff.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/local/CsvMarketDataProvider.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/local/CsvMarketDataProvider.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/local/UnavailableAIProvider.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/local/UnavailableAIProvider.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/service/BillingService.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/service/BillingService.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/service/InventoryService.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/service/InventoryService.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/service/ProfitAnalysisService.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/service/ProfitAnalysisService.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/util/Checks.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/util/Checks.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/util/CsvPriceReader.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/util/CsvPriceReader.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/util/DecimalCodec.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/util/DecimalCodec.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/DemoExecutionTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/DemoExecutionTest.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/PortsAndFileTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/PortsAndFileTest.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/SalesAndProfitTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/SalesAndProfitTest.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/StorageAndInventoryTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/StorageAndInventoryTest.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/UserAndProductTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/UserAndProductTest.java)
