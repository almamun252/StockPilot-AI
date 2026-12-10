# StockPilot framework-independent Java core

**Phase06 complete and verified (2026-12-11):** customer requests, intake/receiving, atomic deposits, scoped batch inventory and movement history;217 passing tests and Phase04/05/06 packaged smokes PASS. Original174 tests and74 pure core files are preserved. Phase07 is not started and requires approval. Java21 runtime and visual UML remain unverified.

Java 21 compilation target; no Spring, JDBC, HTTP, frontend, external AI, live market feed or production forecast is required. Runtime dependency set is empty. The only library dependency is JUnit 5 for tests.

From the repository root in Windows PowerShell:

```powershell
.\scripts\Test-JavaCore.ps1 -Clean
```

The helper uses process-local Maven/cache/temp settings inside this module, runs the pinned Maven Wrapper, checks native exit codes, runs all JUnit tests and all five console scenarios, then restores the original environment. Initial execution needs HTTPS access to Maven Central for build dependencies. No global Maven installation or global Java change is performed.

Equivalent explicit commands:

```powershell
Set-Location .\backend-java
$env:MAVEN_USER_HOME = Join-Path (Get-Location).Path '.maven'
New-Item -ItemType Directory -Path (Join-Path $env:MAVEN_USER_HOME 'tmp') -Force | Out-Null
$env:TEMP = Join-Path $env:MAVEN_USER_HOME 'tmp'
$env:TMP = $env:TEMP
.\mvnw.cmd -B -ntp clean verify
java -cp target/classes bd.edu.diu.stockpilot.demo.RunAllDemos
java -cp target/classes bd.edu.diu.stockpilot.demo.StorageConsoleDemo --interactive
```

Run the last command only for interactive input; enter a positive quantity, for example400. Each of StorageConsoleDemo, StoragePolymorphismDemo, BillingConsoleDemo, ForecastConsoleDemo and ExceptionAndFileDemo also has an individual main method. Run them from this module directory so the CSV fixture resolves correctly. All sample products, temperatures, shelf lives and prices are synthetic, not verified agricultural policy or actual AI/forecast results.

Pinned build: Maven 3.9.11; Maven Wrapper 3.3.4 only-script; Compiler 3.14.1; Surefire 3.5.4; JUnit Jupiter5.12.2; Resources 3.3.1; Jar 3.4.2; Clean 3.4.1. The Maven ZIP was checked against the repository SHA512; its SHA256 is pinned in `.mvn/wrapper/maven-wrapper.properties`. Wrapper scripts retain Apache license headers and originate from the official wrapper3.3.4 distribution. See [Maven Wrapper](https://maven.apache.org/tools/wrapper/) and [JUnit 5 guide](https://docs.junit.org/5.12.2/user-guide/).

The installed Java 25 runtime executes the build/tests/demos; compiler release21 produces Java 21 bytecode/API compatibility. A separate Java 21 runtime has not been available for execution testing. Maven's bundled Guice emits a Java 25 deprecated Unsafe warning; the warning is from the build tool, not a core-domain dependency. It did not fail compilation/tests. No claim of Java 21 runtime-tested compatibility is made.

Domain services are a local in-memory foundation. Use InventoryService as the canonical local operation boundary; production authorization, database transactions, durable idempotency, cross-process concurrency and recovery remain later work. Invoice void/refund, batch-linked handling allocation, transfers/disposal and production forecast/AI metadata are deferred. Read the [walkthrough](../documentation/academic/JAVA_WALKTHROUGH.md) and [Phase 03 report](../documentation/PHASE03_COMPLETION_REPORT.md) for exact supported behavior and evidence.

## Account integration

StockPilotApplication, config, api, security, infrastructure, application/account and repository form the account integration boundary. AccountService uses Spring transactions/password encoding outside the pure core. Original domain/service/local/util/demo packages are unchanged. The regular JAR remains; the server classifier is executable. JUnit5 owns real embedded-server lifecycle using Boot TestPropertyValues; no Spring JUnit6 extension is loaded. [Current report](../documentation/PHASE04_COMPLETION_REPORT.md).

## Phase05 runtime

CatalogConfiguration wires CatalogService through CatalogRepository/JdbcCatalogRepository and StorageUnitFactory. V003 adds only catalog/facility tables and configuration metadata. Server selects migration CURRENT_VERSION3; the original two-argument runner remains target2 for backward-compatible tools/tests. Applied V001/V002 are unchanged.

Full clean verification:174 tests pass, including all121 unchanged regressions. [Management smoke](../scripts/smoke_phase05.py) and [commands](../documentation/PHASE05_MANUAL_VERIFICATION.md) use isolated synthetic data. Core-only javac/demos remain available.

## Phase06 intake boundary

IntakeService coordinates InventoryRepository/JdbcInventoryRepository and unchanged StorageRequest/StockDeposit/StorageBatch/InventoryService.deposit behavior. DatabaseConfiguration always selects migration CURRENT_VERSION4 in production/dev. Test-only target-version3 retains original174 fixture semantics; new intake fixtures explicitly select4. Packaged smokes exercise the integrated V004 schema.

The database itself serializes physical check-plus-write using IMMEDIATE transactions. Occupancy sums persisted remaining grams; no second mutable balance. [Deposit/ownership lifecycle](../documentation/PHASE06_COMPLETION_REPORT.md) and [exact commands](../documentation/PHASE06_MANUAL_VERIFICATION.md).
