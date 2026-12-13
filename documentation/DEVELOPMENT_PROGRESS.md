# Development progress

Last updated: **2026-12-10 (Asia/Dhaka)**.

## Current state

**Phase06 complete and verified (2026-12-11):** customer requests, intake/receiving, atomic deposits, scoped batch inventory and movement history;217 passing tests and Phase04/05/06 packaged smokes PASS. Original174 tests and74 pure core files are preserved. Phase07 is not started and requires approval. Java21 runtime and visual UML remain unverified.

## Environment inspection

The authorized project directory was empty, including hidden entries. No applicable `AGENTS.md` was found in the project or inspected ancestor paths. `git rev-parse --show-toplevel` and `git status --short` initially reported that the directory was not a repository. A fresh local repository was initialized on `main`; there was no existing history to modify. No commit, remote, or push was created.

| Check | Observed result |
| --- | --- |
| `java -version` | Microsoft OpenJDK 25.0.4.1 LTS (build 25.0.4.1+1-LTS) |
| `javac -version` | 25.0.4.1 |
| `mvn -version` / command lookup | Not found on PATH |
| `node --version` | v26.13.0 |
| `npm --version` | 11.20.0 |
| `git --version` | 2.55.0.windows.3 |
| `JAVA_HOME` | `C:\Program Files\Microsoft\jdk-25.0.4.101-hotspot` |

Standard JDK roots inspected: `C:\Program Files\Microsoft`, `C:\Program Files\Java`, and `C:\Program Files\Eclipse Adoptium`. Only the Microsoft Java 25 installation was found. This is not an exhaustive disk search: Maven or Java 21 could exist elsewhere without being configured. No global tool configuration was changed.

## Phase 01 checklist

- [x] Inspect the existing project directory and applicable ancestor instructions.
- [x] Check Java, javac, Maven, Node.js, npm, and Git; report versions and missing setup.
- [x] Check Git repository status and initialize only because no repository existed.
- [x] Create separate backend, frontend, database, datasets, documentation, and scripts directories.
- [x] Create permanent project instructions in `AGENTS.md`.
- [x] Create README and all six required documentation files.
- [x] Create `.gitignore` and placeholder-only `.env.example`.
- [x] Document proposed boundaries, compatibility findings, risks, and unresolved decisions.
- [x] Review deliverables for required content, valid relative links, placeholder-only configuration, Git ignore behavior, and Phase 01 scope.
- [x] Report completion and stop at the Phase 02 approval gate.

## Deliverables and review

`README.md` provides orientation, environment findings, directory tree, and documentation links. `PROJECT_OVERVIEW.md` defines goals/users/workflows. `REQUIREMENTS.md` covers all fifteen modules, integrity and AI constraints, planned acceptance scenarios, and pending inputs. `DEVELOPMENT_ROADMAP.md` preserves all thirteen phases. `OOP_CONCEPT_MAPPING.md` maps each preliminary concept to a meaningful possible use and future evidence. `ARCHITECTURE_DECISIONS.md` separates accepted stack constraints, proposals, risks, and unresolved design choices. `AGENTS.md` preserves working rules. Empty folders are tracked through `.gitkeep` files.

Verification is limited to initialization: required files/folders, documentation links and consistency, repository status, whitespace, and ignore rules. No Java/React build or business tests were run because there are no build manifests or implementations. No API was called, dataset downloaded, dependency installed, or schema generated.

The sandbox process runner failed during final review, so read-only checks used the host runner. Git reported that the sandbox account owns the new repository; verification used a command-scoped `safe.directory` exception for this exact project, without changing global configuration. A future host-side Git ownership warning may require an explicitly reviewed local setup fix. Ignore-rule review caught and corrected the exception for a future backend Maven Wrapper JAR.

## Phase 01 missing setup and pending inputs (historical)

- Maven executable or a reviewed Maven Wrapper before backend builds.
- Java 21 runtime/toolchain for target-runtime verification; installed Java 25 does not change the requested target.
- Confirmed compatible dependency versions before manifests are generated.
- Official university OOP list and grading requirements before detailed Java implementation.
- Business decisions listed in the architecture decision register, especially ownership permissions, units/currency, billing, transaction lifecycle, and market provenance.

## Permanent academic rules update — 2026-12-10 (before syllabus receipt)

This user-authorized documentation-only follow-up adds all sixteen mandatory academic Java rules to `AGENTS.md` for every subsequent phase. Requirements, roadmap gates, architecture planning, and README now reflect explicit readable Java, descriptive names, short English concept-purpose comments, real business behavior, framework independence, modern frontend freedom within Java authority, and confident student explanations.

Created `documentation/academic/` with all six required documents. The preliminary concept mapping moved there; its original path remains a navigation entry. The canonical mapping defines required concept/source/class/method/implementation/rationale/business/viva fields with evidence and honest status. The five other documents are planning templates for class explanations, UML, business rules, viva questions/answers, and presentation/console demonstrations. No actual class, method, relationship, run command, or implementation-specific answer is claimed to exist.

Academic documentation must be maintained alongside Java changes in every phase and reviewed at every phase gate. The console package is planned only and will reuse actual domain classes without Spring, persistence or provider dependencies. At this earlier update the syllabus had not yet been supplied; it has since been received and mapped in Phase 02, with actual Java validation still pending.

That update reviewed six academic files, links, rule coverage and documentation-only scope. No source/schema was introduced by that update; Phase 02 was still awaiting approval at that time. The user's subsequent Phase 02 request authorized the design work recorded below.

## Phase 02 completion — 2026-12-10

- Received user-supplied DIU CSE221 Fall2026 official topics, related topics, Java GUI objective and four CLOs. Canonical mapping separates official/related/supplementary topics; all have planned evidence. Syllabus receipt is complete; no implemented academic compliance is claimed.
- Designed plain Java domain/services and package layout, meaningful user/storage hierarchies, every required object relationship, full class catalog and canonical UML. Planned console demonstrations reuse real domain behavior; Swing remains optional until necessity confirmed.
- Designed all fifteen workflows, state transitions, owner/facility permissions, BDT/Asia-Dhaka conventions, exact persistence scales, immutable rates, partial/full release billing, invoice receipts, cost attribution and release-linked sales.
- Designed normalized SQLite draft with 31 tables, local constraints, indexes and retention triggers; dictionary is generated from actual DDL. Explicitly separated Java cross-row invariants from SQL local guarantees.
- Designed REST DTO/endpoints and role/resource rules, sessions/CSRF/password encoding, market data collection, Java MA7 baseline/backtesting, deterministic finance, provider abstraction and explicit fallbacks.
- Rechecked environment: Java/javac25.0.4.1; Node26.13.0; npm11.20.0; Git2.55.0.windows.3; Python3.12.10 with SQLite3.49.1. Maven/SQLite CLI not on PATH; no wrapper installed yet. Plan pinned Maven Wrapper and release21, not global Maven installation. Java 25/global settings unchanged; Java 21 runtime validation pending.
- `python scripts/verify_phase02.py --write-docs`: 39 checks passed in a disposable SQLite database. Checked schema execution, local constraints, FK/integrity, duplicate protection, invoice issue/void/cascade rules, rate/ledger/audit retention, atomic rollback, and competing writer blocking/release. Temporary database removed. [Full report](PHASE02_VERIFICATION.md).
- Current design uses one role per account; one request/deposit/batch; no reservations; grandfathered rates; fixed 30-day monthly basis; owner sale intents and staff release confirmation. These explicit defaults require review before implementation.

Remaining decisions: exact wrapper/library versions/checksums, Java 21 runtime, grading rubric/Swing requirement, validated environmental thresholds, licensed market sources, provider model/privacy/budget, production operations/retention, and later corrections/refunds/disposal/transfers. Detailed current register: [architecture decisions](ARCHITECTURE_DECISIONS.md).

Documentation review checks required deliverables, links, official-topic/CLO coverage, six relationship notations/lifecycles, table coverage and consistency. No Java/React/API or provider implementation is claimed. SQL validation is not a test of future Java services or security.

Static design checks passed: all 18 required deliverables; all 25 explicit official topics; four CLOs; six required UML relationship patterns; all 31 tables and every FK edge represented in ER diagrams;42 explicit indexes and six retention triggers. Markdown links/fences/encoding and documentation-only scope were checked. Mermaid notation and relationship meaning were reviewed; diagrams were not rendered or compared against nonexistent Java source. The [completion report](PHASE02_COMPLETION_REPORT.md) summarizes current deliverables and the approval gate.

Final review passed across 24 Markdown files and 85 local links, all 16 permanent academic rules, and FK child-index coverage. No persistent temporary database or implementation files remained. Git history/global configuration was unchanged; no commit or remote was created.

## Phase 03 completion - 2026-12-10

- Reviewed approved rules/designs, Git and existing files. User explicitly authorized backend-java; the empty backend scaffold and all existing history were preserved. No commits/remotes/global configuration were changed.
- Established Maven Wrapper 3.3.4 only-script and SHA256-pinned Maven 3.9.11 (archive checked against official SHA512), UTF-8, compiler release21, Compiler 3.14.1, Surefire 3.5.4 and JUnit 5.12.2. Build/cache/temp output remains project-local through scripts/Test-JavaCore.ps1.
- Implemented74 explicit production/demo Java source files: user/product/storage hierarchies and configurable requirements, owner associations, unit aggregation, requests/intake, inventory/capacity, quantity/time billing with immutable rates, invoice composition/receipts, releases/sale intents/sales/cost allocation, deterministic profit and typed local provider contracts.
- Local CSV input, configured SIMULATED scenario and PROVIDER_UNAVAILABLE fallback are honest classroom implementations. No live market, production forecast, external AI, authentication/HTTP/SQL persistence, frontend, Swing or deployment was implemented.
- First suite ran71 tests and found three defects: failed invoice issue timestamp mutation, unwrapped date parse error and display-name length mismatch. Fixed them, added further owner/allocation/sale-record regressions, then clean-verified78 tests: 0 failures,0 errors,0 skipped across six test classes.
- Every console scenario ran through JUnit and directly through RunAllDemos. Observed worked billing2100.00 BDT, paid 1000.00, outstanding 1100.00; partial withdrawal1000->600kg; no duplicate sale deduction; synthetic file/scenario/fallback output; specific exception handling and real UTF-8 file round trip. Interactive Scanner was also tested with bad/400 piped input.
- Inspected compiled classes: major 65 only, matching Java 21 target. jdeps reports only java.base. Tests/demos run on Microsoft JDK25.0.4.1; Java 21 runtime is not installed/configured in inspected locations and was not executed. Maven's bundled Guice emitted a non-failing deprecated Unsafe warning, separate from core dependencies.
- Updated all six academic documents and added a short Java walkthrough. Mapping has38 real source/excerpt/test/viva records: 25 official lecture topics,8 related topics and 5 supplementary features. Java GUI objective and full multithreading example remain deferred; no full course sign-off is claimed.
- Canonical UML now uses implemented class/member signatures and local provider realizations, with future Gemini/statistical strategy classes explicitly deferred. Source-text/relationship checks and local documentation links are verified by scripts/verify_academic_docs.py; visual Mermaid rendering is not claimed.

Current limitations: trusted local in-memory operation boundary, no durable idempotency/recovery/database transactions or production authorization; invoice void/refund and batch-linked handling allocation deferred; no disposal/transfers; real environmental policies, market licenses, forecast evaluation and teacher/rubric/Swing decisions remain outstanding. [Full Phase 03 report](PHASE03_COMPLETION_REPORT.md).

## Next authorized boundary

Final academic verification passed: 74 production/demo source files,78 passing tests,38 source/test evidence records,25 explicit lecture topics,51 actual UML classes/members and 418 local links across 27 Markdown files. All 16 academic rules and all 15 report sections are present. Class-file major 65 and java.base-only dependencies are verified; Java 21 runtime execution and visual diagram rendering are not claimed.

Historical Phase03 gate: Phase04 required explicit approval, which the subsequent user request supplied. Current gate: finish Phase04 acceptance, then await separate Phase05 approval.

## Phase 04 work and blocked verification - 2026-12-10

**Phase06 complete and verified (2026-12-11):** customer requests, intake/receiving, atomic deposits, scoped batch inventory and movement history;217 passing tests and Phase04/05/06 packaged smokes PASS. Original174 tests and74 pure core files are preserved. Phase07 is not started and requires approval. Java21 runtime and visual UML remain unverified.

Pinned Boot4.1.3, SQLite JDBC3.55.0.0, Bouncy Castle1.87; retained Java release21, Wrapper/Maven and JUnit5.12.2. Added account-only checksum migrations, parameterized JDBC, real user subtype restoration, safe DTOs, sessions/CSRF/CORS, Argon2id, revision invalidation, transactional audits/receipts and bounded abuse controls. Added Windows run/init/bootstrap/core-demo scripts, isolated synthetic smoke and policy diagnostics. No production database or global/security settings changed; no commits.

The full test attempt failed during HTTP setup because Windows blocked SQLite. Current source has 121 test methods; compiled tests do not count as passes. Python SQL draft verification still passes39 checks/31 tables, separately from Java persistence. The original80 source/test files are byte-identical. [Report](PHASE04_COMPLETION_REPORT.md), [manual verification](PHASE04_MANUAL_VERIFICATION.md), [policy evidence](PHASE04_SQLITE_DIAGNOSTICS.md).

## Final Phase 04 acceptance - user-executed verification

**COMPLETE AND VERIFIED.** The user reports execution in their normal Windows environment on **2026-12-10**: clean Maven build and all121 tests passed, zero failures/errors/skips; all five console demonstrations passed. The local Surefire files also contain121 passing results. These are user-executed results, not an earlier Codex runtime claim.

Verified snapshot:109 production/demo Java files,74 pure core files,80 original source/test files unchanged,38 academic evidence records,25 lecture topics,57 checked UML classes and591 local documentation links. Java21 compilation/class-file major65 verified on Java25; actual Java21 runtime and visual UML rendering remain unverified.

User-executed smoke: startup/health200; Farmer registration201/PENDING; administrator login/activation200; customer login/profile200; unauthorized admin403; logout204; subsequent protected profile401; overall PASS. The previous native-loader blocker is resolved in that environment. Codex did not modify Windows security policy. The [SQLite investigation](PHASE04_SQLITE_DIAGNOSTICS.md) remains historical evidence. Phase05 is explicitly authorized by the subsequent user request; Phase06 is not.

## Phase05 completion - 2026-12-11

Completed database-backed category/product/warehouse/unit/rate/compatibility management, explicit DTO/controllers/repositories and V003 subset migrations. No stock workflows or frontend/AI added. Metadata stays outside the unchanged core; constructor reconstruction and polymorphic compatibility/charges are reused.

Clean Maven verify:174 tests, zero failures/errors/skips;121 existing unchanged plus53 new. All five demos passed both the full script and independent javac/core-only execution. Both packaged-server smokes passed in isolated synthetic DBs. V002 upgrade/account preservation, V003 checksum, restart, rollback and future-history guards passed. A valid immutable-set null-check defect was fixed before the final clean run. The canonical design39 checks pass; no temporary design DB remains.

Academic source/catalog/UML/link verification is maintained by the full verifier and requires all174 tests. Actual runtime Java25, target21/major65; Java21 runtime, visual UML and final GUI/rubric sign-off remain outstanding. [Complete report and file inventory](PHASE05_COMPLETION_REPORT.md). Stop here; Phase06 not started. No Git commit/tag/push or global/Windows policy change.

## Phase06 completion - 2026-12-11

Implemented private customer storage requests, intake/receiving inspections, manager decisions, owner cancellation, no-reservation allocation suggestions, atomic domain-based physical deposit, owner-separated persistent batches, movements/history and exact scoped quantities/summaries. Capacity is authoritative from batch remaining grams; rates and billing activation are retained.

Complete clean Maven verify:217 methods,0 failures/errors/skips (174 unchanged plus43 new). Both real competing-capacity and duplicate-intake races admitted exactly one result. Forced audit failure rolled back every deposit effect. V003 upgrades preserved prior users/catalog/facilities/rates/audits/checksums, restart retained inventory, and SQL retention/capacity guards passed. All five demos ran; core-only independent compilation remains framework/JDBC-free.

Phase04/05/06 packaged smokes passed on V004 with synthetic isolated DBs. Phase06 observed requested500.000/received480.125kg, occupied480.125/available519.875kg, duplicate409 and foreign-customer404. Testing fixed new-migration ALTER UNIQUE syntax, nullable numeric JDBC mapping and trader null-origin error handling before final verification. Canonical32-table target SQL passes39 checks; no disposable design DB remains.

Updated academic evidence/catalog/UML/ER and full verifier without weakening old checks. Original74 core files,80 hashes,13 prior test/helper sources,38 records and25 lecture topics preserved. Java21 target/major65 on Java25; actual Java21 runtime, visual UML and GUI/rubric sign-off remain pending. [Complete report/files](PHASE06_COMPLETION_REPORT.md), [PowerShell5.1 commands](PHASE06_MANUAL_VERIFICATION.md). Stop here; Phase07 not started. No commit/tag/push or Windows security change.

## Phase07 implementation — 2026-12-11; full verification PENDING

Implemented V005-backed pinned-rate accrual/estimates, manual owner-grouped billing runs, composed invoices and approved owner-level fees, issuance, manual partial/full/multiple payments, exact outstanding/revenue/cash summaries, ongoing quality observations/history, configured review/expiry/risk checks and persistent own notifications. Domain core and original217 tests remain unchanged. No scheduling policy, physical disposal/stock-loss adjustments, gateway, withdrawals, sales or Phase08 implemented.

Maven compilation/package succeeded; BillingMonitoringTest:8 focused tests passed (0 failures/errors/skips), including real V004 upgrade, daily/monthly rounding and rate pinning, duplicate/overlap protection, concurrent payments, rollback, unauthorized finance/notifications and inspections without stock deduction. Added cursor/issuance SQL guards and reran only those focused tests. Full225-method regression, previous smokes, console demos and full academic verification were deliberately NOT rerun, per the Phase07 request. Static documentation checks are separate from full verification. No new smoke script; the focused test includes a real HTTP financial flow. No Windows policy change or Git commit/tag/push.

Local PowerShell verification from the project root:

~~~powershell
.\scripts\Test-JavaCore.ps1 -Clean
python .\scripts\verify_academic_docs.py
python .\scripts\smoke_phase04.py
python .\scripts\smoke_phase05.py
python .\scripts\smoke_phase06.py
~~~

Focused Phase07-only check: from backend-java run .\mvnw.cmd -B -ntp "-Dtest=BillingMonitoringTest" test with project-local MAVEN_USER_HOME/TEMP as in Test-JavaCore.ps1. Stop after Phase07; Phase08 requires approval. Java21 runtime and visual UML remain unverified.

## Phase08 implementation complete - 2026-12-11; full verification PENDING

User authorized Phase08 from verified aaa4f08/v0.7.0 and the 225-test baseline. Implemented persistent owned withdrawal requests/decisions/cancellation, partial/full physical releases, immutable movement/history, old-quantity billing segments, later exclusive manager invoicing, owner-confirmed atomic direct sales, partial/multiple release-linked later sales, residual product/storage cost allocation, actual profit/loss, previews and scoped paginated histories/summaries. Existing Java domain classes own the behavior. Sessions/CSRF/CORS, fresh scope/status checks, If-Match, IMMEDIATE transactions, audit and idempotency remain enforced.

One package check passed; final focused compilation and WithdrawalSalesTest passed all9 methods with zero failures/errors/skips. Focused fixes covered authenticated route registration/If-Match CORS and whole-second sale-date fixtures. Tests include real competing releases, partial/full capacity and segment conservation, no duplicate inventory deduction, excessive sale rejection, direct-sale atomicity, ownership, ordinary/direct audit-failure rollback, fee uncertainty, populated V005 preservation and real authenticated HTTP flow. No full regression, previous smoke or console demonstration was executed. The existing225 methods are unchanged; expected full total234. The earlier package artifact predates final focused fixes; the manual clean verify below rebuilds the final deliverable.

Static academic verification passed:145 production/demo files,74 unchanged pure core files,80 protected original hashes,38 existing evidence records,25 official topics,67 checked UML classes and785 local links. Existing suite reports are historical and explicitly stale: full_suite_passed=false. Verifier now requires234 tests without relaxing any previous check. Actual Java21 runtime, visual UML and GUI/rubric sign-off remain pending.

Unresolved policies remain explicit: physical disposal/loss authorization and billing/cost treatment are insufficiently defined; no adjustment route added and observations never deduct inventory. Issued owner-level handling fees lack approved allocation: expose contextual fees/provisional profit and set final realizedProfitBdt=null until resolved. No refunds/voids/scheduling, market/AI, frontend or Phase09. All16 permanent academic rules continue. No Git commit/tag/push, dependency/global setting or Windows policy change.

Manual verification from normal PowerShell (the first script rebuilds the final package, runs the full suite and console demos):

```powershell
Set-Location -LiteralPath 'D:\Academic curriculum\5th semester\OOP\Project'
.\scripts\Test-JavaCore.ps1 -Clean
python .\scripts\verify_academic_docs.py
python .\scripts\smoke_phase04.py
python .\scripts\smoke_phase05.py
python .\scripts\smoke_phase06.py
```

Expected Maven total:234 tests,0 failures/errors/skips. No separate smoke script is added; the new focused integration suite includes the withdrawal-to-sale HTTP flow. Phase08 full acceptance awaits user verification; stop before Phase09.

Changed/added files for this phase:

- backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/ApiExceptionHandler.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/WithdrawalSalesController.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/WithdrawalSalesRequests.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/BatchDomainLoader.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/BillingApplicationService.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/StaleBatchException.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/WithdrawalSalesService.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/config/StorageOperationsConfiguration.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/config/WebSecurityConfiguration.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/JdbcInventoryRepository.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/JdbcReleaseSalesRepository.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/JdbcStorageOperationsRepository.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/SchemaMigrationRunner.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/repository/ReleaseSalesRepository.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/repository/StorageOperationsRepository.java
- backend-java/src/main/resources/db/migration/V006__withdrawals_and_sales.sql
- backend-java/src/test/java/bd/edu/diu/stockpilot/integration/WithdrawalSalesTest.java
- documentation/API_DESIGN.md
- documentation/ARCHITECTURE_DECISIONS.md
- documentation/DATABASE_DESIGN.md
- documentation/DEVELOPMENT_PROGRESS.md
- documentation/academic/OOP_CONCEPT_MAPPING.md
- scripts/verify_academic_docs.py

## Phase09 implementation complete - UNVERIFIED; full acceptance pending Phase12

2026-12-11: user supplied bf45f55/v0.8.0 and verified234-test baseline, and explicitly authorized Phase09 only. Implemented SQLite market locations and attributed actual/simulated wholesale/retail history, correction by retained retraction, bounded Java CSV imports with mapping/normalization/duplicates/results, immutable forecasts with source observation IDs, descriptive trends/chart series, walk-forward evaluation capability and inventory-aware current/future profit scenarios. V007 is the only new migration; earlier migrations,234 tests and protected core sources were not edited.

Important new classes: SimpleMovingAverage, WeightedMovingAverage, LinearRegression, ForecastWindow, MarketAnalysis (framework-independent); MarketApplicationService, MarketCsvImporter, InventoryProfitProjectionService; MarketRepository/JdbcMarketRepository, PersistedMarketDataProvider, MarketController/MarketRequests and MarketConfiguration. Existing interfaces/domain profit/billing behavior are reused. New endpoints and formulas are documented in API_DESIGN.md; persistence in DATABASE_DESIGN.md.

A compilation-only Maven invocation (-Dmaven.test.skip=true compile) succeeded with release21 on installed Java25 to resolve integration signatures. No tests were created, modified or executed; no smoke, console demo, manual verification, SQL migration execution or evaluation run was performed. No measured accuracy or runtime correctness is claimed. Final numerical bounds remain subject to Phase12 verification. Full academic reconciliation is deliberately deferred to Phase13; the source inventory verifier will need the new class evidence then, without weakening existing checks.

Known limits: strict unquoted CSV max1MiB/1000 rows; source verification is manual administrator attestation; daily complete forecasting windows only; no external collector or fabricated dataset. Projections require explicit costs/freshness and adequate quality, and remain incomplete for unallocated owner handling fees or undefined loss models. Trend volatility is descriptive price-level standard deviation. Evaluation reports retrospective algorithm metrics only, never guaranteed forecast accuracy. No AI, frontend, Swing, deployment or Phase10. No dependencies/security/global configuration changed and no Git commit/tag/push was made. Stop after Phase09 pending further user approval.

## Phase10 implemented - UNVERIFIED, acceptance pending Phase12

2026-12-11: user authorized Phase10 from048e6ae/v0.9.0;234 existing regression tests are retained and Phase09 remains implemented/unverified. Added a real configurable Java Gemini generateContent HTTP adapter after consulting official API/authentication/structured-output documentation. Added minimized inventory/market/forecast/quality/cost context, Java-supported full/partial profit scenarios, strict structured response/action/date/quantity/fact validation, rendered English/Bangla explanations, safe availability/local fallback, persistent history/context references, fresh ownership/assignment/revision checks, pending-request coalescing, context/TTL cache and durable request/reserved-token quotas. Network calls run outside write transactions; changed contexts become nonactionable stale results. No automatic sale/withdrawal/payment/inventory behavior exists.

V008 is the only new migration; no existing migration,234 test sources or protected core source was edited. AdvisorProvider extends the original AIProvider contract while preserving its historical insufficient-data-only method. Key classes: GeminiProvider/AISettings, AdvisorContext/AdvisorDecision, AIRecommendationService, AdvisorContextBuilder/MarketAdvisorService, AdvisorRepository/JdbcAdvisorRepository, AdvisorRequest/AdvisorController and AIConfiguration. Configuration names are documented in AI_ARCHITECTURE.md and safe .env.example values; API_DESIGN.md lists the endpoints and status semantics.

Compilation-only Maven execution succeeded after resolving a Java regex escape; release21 remains unchanged on installed Java25. No test was created or executed, and no regression/smoke/demo/manual/live-AI/migration/evaluation verification was run. No actual key was requested, exposed or committed. All new functionality remains UNVERIFIED_PENDING_PHASE12; Phase09 correctness/provider compatibility/SQL startup/concurrency and bilingual rendering are not claimed verified. Comprehensive academic/source/UML documentation remains Phase13.

Limits: no free-form AI narrative or invented financial fields (reason-code templates instead); configurable model must support structured generateContent output; no live market data source or forecast-accuracy claim. Strict freshness/cost/quality gates can return insufficient data; rapidly accruing storage costs can invalidate snapshots/cache. Partial scenarios require explicit additional combined-sale expenses. Reserved quotas are conservative, not a billing meter, and external exactly-once delivery is not guaranteed across network/process failures. No new dependencies, global/security changes, Git commit/tag/push, frontend, additional provider or Phase11. Stop after Phase10 pending further user approval.

## Phase11 implementation complete - UNVERIFIED; full verification deferred to Phase12

2026-12-11: user authorized Phase11 from79c1e09/v0.10.0. The empty frontend scaffold now contains React19/TypeScript7/Vite8, Tailwind4, local shadcn-style Button/Radix Dialog primitives, Lucide, Recharts, React Router7 and TanStack Query5 with a dependency lockfile. Added an original emerald/neutral StockPilot text/icon identity, responsive/collapsible navigation, light/dark preference, English/Bangla primary labels and role-aware workspaces.

Implemented login/Farmer-Trader registration/pending screen/session restoration/logout/profile/password/unauthorized/not-found routes; administrator users/categories/products/facilities/units/assignments and provider availability; operational requests/inspection/decisions/allocation/receiving/deposits and scoped inventory/movements/quality; manager billing runs/drafts/fees/issuance/manual receipts, invoice history and print layout; owner withdrawals/intents/eligible-release sales with operator If-Match release/direct-sale controls; market observations/retraction/CSV/results, historical chart/trend filters, all Java forecasting controls/history/explicit evaluation/projection forms; advisor context/generation/latest/history/source/staleness and actual notifications/read actions.

Shared API code keeps credentials in backend sessions, obtains/resets CSRF correctly, sends idempotency and version headers, reports validation/authorization/rate/network errors, disables duplicate pending submissions and invalidates authoritative queries after successful writes. Unknown outcomes retain their in-memory retry key; navigation/reload requires inspecting the result before resubmission. No provider key exists in frontend configuration and no browser calls Gemini directly. No dashboard read triggers business mutations or advice generation. Chart-only numeric conversion and descriptive grouping do not replace Java financial/business rules; unavailable values remain missing rather than fabricated zeros.

Essential strict TypeScript/Vite build passed, with route chunks and a production bundle. Implementation fixes addressed TypeScript7 configuration compatibility, imports/JSX typing, signed temperature entry, exact batch-count response mapping, status coloring, compatible unit choices and explicit evaluation dates. Source was formatted for maintainability. No automated test was added, modified or executed. No Java regression, smoke, console demo, browser test, screenshot, academic verifier, backend startup, database migration or live AI verification was run. All234 Java tests and backend/core source remain untouched. Setup/start commands and current limitations are in the README; detailed academic/UML reconciliation remains Phase13.

Unsupported backend capabilities are not invented: existing-role reassignment, mark-unread, assignment membership listing, disposal/refunds/voids and live market collection. Catalogue capacity is labeled visible rather than assigned; queue/resource/mutation scope remains backend-enforced. Some references require an authorized UUID because enumeration is not available to that role. Secondary explanatory copy is primarily English; primary navigation/status/workflow labels support Bangla. Quality distribution is explicitly a returned sample, not a global classification. Visual/accessibility/runtime integration and earlier forecast/advisor correctness remain pending Phase12. No Java/SQLite/dependency stack replacement, global/security changes, commits/tags/pushes, or Phase12 work.


## Phase12 — partially verified; startup policy and live/runtime limits remain

2026-12-11: authorized from a2b4706/v0.11.0. Added personal write-only Gemini settings (save/replace/remove/explicit test, masking and last successful test), owner-scoped REST/CSRF/DTO authorization, AES-GCM encrypted SQLite persistence, V009, external or owner-protected local master-key management, hot credential selection and owner/revision-scoped advice caches. Personal keys precede explicitly enabled deployment fallback; local rules remain available. Connection tests and advice share conservative global quotas; connection tests also have an owner/hour limit. The model is server-managed. Real Gemini keys/calls were not used.

Important fixes: reference fields now bind their labels to the actual selector; datetime inputs accept seconds for releases/sales; shared action receipts remain mounted until dismissed before refreshing changed-status records; provider failures receive error styling; Bangla lookup handles field-name casing. Empty total inventory summaries now return a Java-calculated zero row, preserving owner scope instead of showing Unavailable after full withdrawal. Repeated browser verification exposed clock-tick invalidation of unchanged advice. Financial calculations now retain the saved context time (`financialAsOf`); current authorization, inventory, quality, market, credential revision and TTL still revalidate. A delayed-provider test confirms valid advice remains current across elapsed billing, while a concurrent SPOILED quality inspection produces nonactionable STALE_CONTEXT.

Executed verification: original234 Java tests passed before changes. Latest Maven verify:253 tests,0 failures/errors/skips (original234 plus19 new). New tests cover independent SMA/WMA/regression and walk-forward metrics, source provenance/gaps/retraction/normalization/import validation, actual Java profit scenarios, encrypted settings/CSRF/owner isolation/replacement/removal, master permissions/recovery failure, restart persistence, populated V008 upgrade/checksums/FKs, mock provider success/failures/timeouts/schema validation, cache isolation, quotas and disabled/fallback selection. Frontend strict TypeScript/Vite build and all five pure console demos PASS. Packaged Phase04/05/06 authentication/catalog/intake smokes PASS on isolated databases. Three Playwright scenarios passed after the advisor timing fix: full multi-role storage/billing/payment/market/advisor/withdrawal/sales workflow, personal credential lifecycle, and mobile theme/Bangla/protected routes/session revocation. Final Playwright run:3 passed,0 failed in1.4minutes, including explicit AI_GENERATED/PROVIDER_OK/CURRENT assertions and authoritative zero inventory rendering after full withdrawal. End-to-end assertions reconcile100kg deposited/released/sold, remaining0kg, BDT1000.01 original cost, BDT4000 recorded revenue and exact paisa profit/cost pools. Browser checks capture unexpected API/console/JavaScript/network failures; expected initial authentication401 and exact no-recommendation404 are explicit. Screenshots were inspected; final browser database passed integrity/FK checks and all9 migrations, and keys were absent from backend logs.

Startup script parses under Windows PowerShell5.1 and contains no policy override. A preliminary isolated startup/lifecycle harness incorrectly used a process-only execution-policy override; it started both applications and its processes ended, but this is excluded from policy-compliant acceptance. No persistent policy setting changed. Subsequent execution without the override was blocked with `PSSecurityException / UnauthorizedAccess`: running scripts is disabled. Read-only diagnostics in the Codex Windows PowerShell5.1 environment report effective Restricted with undefined scopes; the normal desktop user's effective policy remains unverified. Preserve Windows policies and use an already administrator-approved script execution environment. No signing, unblock, registry or policy-changing workaround was applied. This environment blocker keeps startup acceptance incomplete.

Live Gemini validation and Java21 runtime execution remain not verified. Provider calls used only loopback HTTP mocks and clearly synthetic keys/market fixtures. Local tests establish software behavior, not real-world prediction accuracy or production readiness.

Preservation: all original80 hashes and74 framework-independent core files match; tracked pre-existing test/helper files and V001–V008 are unchanged. Compiler/API target remains Java21 (class version65); runtime tested is Microsoft OpenJDK25.0.4.1, Node26.13.0/npm11.20.0. No Java21 runtime is installed in the inspected locations. Original academic evidence remains intact. The academic verifier passes the required executed-suite gate but reports source inventory/mapping incomplete for the later-phase classes; full academic reconciliation is explicitly deferred to Phase13, and the verifier was not weakened.

Entry points: `scripts/Start-StockPilot.ps1`, `frontend/src/features/settings/AISettingsPage.tsx`, `UserAISettingsService`, `CredentialEncryptionService`, `JdbcUserAISettingsRepository`, `UserAISettingsController`, V009, `MarketAlgorithmsTest`, `MarketAdvisorSystemTest`, and `frontend/e2e/`. Commands and recovery instructions are in README; endpoint/storage changes are in API_DESIGN.md and DATABASE_DESIGN.md. Generated browser files, local databases, caches, keys and logs remain ignored. Earlier phase status entries are historical and are superseded by this executed record. No commit/tag/push or Phase13 work.


### UI/UX V2 — focused verification

Implemented role-specific task homes, default light/optional neutral dark styling, guided storage requests and tracking, product cards, collection/selling guidance, plain market/advice views, essential Bangla translations and authorized name selectors. Existing detailed operations remain accessible. A minimal read-only lookup boundary replaces internal-ID entry; core Java, migrations, authentication and existing test sources are preserved. Verification: backend packaging and two lookup tests, frontend TypeScript/production build, and two isolated multi-role browser scenarios covering storage/inspection/approval, collection, advice and mobile/theme/localization. No full regression, live provider call, commit or subsequent phase.

Academic verification limitation: the full academic verifier requires fresh full-suite results (intentionally not generated by this focused task); static-only verification also flags pre-existing missing source-inventory entries from earlier market/AI/recovery/demo work. The original 80 hashes match and existing test/core/migration sources are unchanged. New lookup concepts and paths are documented without claiming final academic validation.


### Approved V3 extension — implementation and focused checks

Implemented personal/owner-commercial storage, unified registration, explicit warehouse ownership on assigned manager accounts, append-only conditions/expenses/movements/sales, residual-cost allocation, separate product/warehouse financial summaries, default Java forecasting, market/storage comparisons, care/quick-question history and bounded deterministic alerts. V2 layout, existing third-party workflows, encrypted personal settings and the five demo accounts remain in place.

Principal classes: `OwnedStock`, `ProductCareGuide`, `OwnedInventoryService`, `OwnedAnalysisService`, `WarehouseBusinessService`, `ProductCareService`, `OwnedAlertsService`, `OwnedStorageRepository`/`JdbcOwnedStorageRepository`, `ProductCareProvider` and `OwnedStorageController`. Existing `ProfitAnalysis`, forecast strategies, compatibility checks, mutation receipts, audits and Gemini transport are reused. Core classes remain framework-independent. V010 is incremental; no applied migration or real database was reset.

Verification records: 12 focused V3 methods passed, then the added aggregate-summary check and affected owner-unit check passed (14 distinct V3 methods, including the final missing-quantity validation check). Existing two demo-environment compatibility checks passed earlier. Backend packaging and frontend TypeScript/Vite build passed. Isolated farmer and owner browser journeys use clearly labeled controlled provider responses; no live Gemini requests. Final browser checks passed for the updated aggregate screens and owner unit editing. A third targeted display check passed for BDT/kg price formatting, route titles and readable mobile summary cards. Existing tests are retained; no full regression was requested or repeated.

Limitations: no validated local agricultural care reference rules, no live market scraping, no food-safety or profit guarantees, no offline/background monitoring, and warehouse cash results are limited to recorded paid expenses. Existing populated demos require explicit ownership setup or an optional protected reset for new sample records. No real keys seeded, no security-policy changes, no commit/tag/push and no Phase13. Comprehensive academic validation remains a separate pending activity; this extension does not claim it.


### UI/UX V4 — 2026-12-12
Implemented shared product-centered screens, Java-generated sale reviews, market price lists and owner accounts. Focused verification passed: 3 backend tests, 2 Android SQLite tests and 4 browser journeys across targeted runs, plus production builds. Android 0.13.2-demo (1302) upgraded and launched on the connected phone with an unchanged SQLite fingerprint. Existing schemas, records and prior APK were retained. Detailed device interactions and live Gemini calls were not exercised; Phase 13 academic documentation was not started.


### V5 market intelligence — 2026-12-13
Implemented persisted bilingual catalog metadata, 16 public market names plus 8 retained generic demo markets, 30 products, the Market Representative specialization, many-to-many assignments, drafts/bulk reporting, anomaly confirmation, reviewed corrections and immutable audit history. Java selects effective source-separated prices; advisor contexts now reject mixed forecast origins. Explicit demo upgrades are additive (web V011, Android 1→2); owner databases were not opened/reset and existing migrations remain unchanged.

Verified across focused runs: 5 backend test methods, 2 native SQLite test methods, and 3 browser journeys. Coverage includes preserved entity/password/financial/forecast/encrypted-setting records, idempotent upgrades, all 1,440 product-market-type historical windows, current permissions, partial errors/unavailable values, source/verification history, all three forecast algorithms, bilingual selection, mobile width and persisted drafts. Isolated fixtures contain exactly 259,200 SIMULATED observations for 2026-06-17 through 2026-12-13. Measured upgrade/startup: approximately 15.3 s web and 7.8 s emulated Android on this host, not physical-device timing. Full regression and live Gemini calls were not run.

Java/backend packaging, TypeScript, web/mobile production builds and APK assembly passed. APK `StockPilot-AI-v0.13.3-demo.apk`: versionCode 1303, minSdk 33, 11,842,456 bytes, SHA-256 `3a281991cccff6dea0071f58bf29b6919e483a8c1dc606f49068172b26927315`. Signature verifies against the existing debug certificate/application ID. Previous 0.13.2 APK hash is unchanged; runtime databases/secrets are absent from the APK. No connected device was available, so actual installation/startup on the owner phone remains unverified. No synchronization, security-policy changes, commits, tags, pushes or academic-documentation phase.


### Android demo capture support — 2026-12-13
0.13.4-demo (1304) adds an explicit demo-only window capture policy. Production/debug stay protected; credential routes, secret inputs and background remain secure. Four focused native tests and isolated DOM/navigation checks passed; demo/release compiled and the APK signature matched. Vivo V2126 updated in place from 1303, launched, and captured an ordinary demo screenshot; the database hash stayed identical throughout. Existing UI assets, datasets and prior APKs are unchanged. No full regression, separate live recording, schema/business changes or Git checkpoint.

### V6 market management and controlled cleanup — 2026-12-13
Implemented MARKET_ADMIN specialization and representative-only account management, all-market reporting/review, task dashboard, compact bilingual customer market rows/details/comparisons, and Java ACTUAL-first selection with separate forecast series and precise movement calculations. Fresh demo initialization creates catalogs/accounts/history without business activity. Web V012 and Android schema 3 run a backed-up, one-time conservative cleanup; modified or user-linked seed components remain retained in isolated tests.

Focused verification across targeted runs: 2 backend upgrade/fresh-database tests, 2 native upgrade/fresh-database tests and 1 bilingual mobile browser journey passed. Checks include all original observation fields, password hashes/encrypted settings, modified/user-created rows, permissions/assignment revocation, reporting and three source-isolated Java forecasts. Backend packaging, TypeScript, web/mobile production builds and Android assembly passed. No full regression or live Gemini calls.

Existing web demo: 3,062 seed activity rows removed (including 2,160 forecast-input links); no ambiguous activity retained. All 21 original accounts and observations were preserved; the V5 market account was provisioned and promoted to Nusrat Jahan, market@stockpilot.demo, MARKET_ADMIN. Phone: in-place 1304→1305 update, schema 2→3, 728 unchanged canonical seed rows removed; all other 1,558 entity records and 22 original accounts/passwords/settings/audits/receipts preserved. Both databases retain 259,208 SIMULATED observations: the full 259,200-row V5 matrix plus 8 retained original observations from 2026-06-16. Backups exist in web database/demo/recovery and Android app-private files/recovery. No reset, uninstall, security-policy change or Git checkpoint. Final APK signature and packaging details are recorded in mobile-android/README.md.

### V7 mobile-first redesign — 2026-12-13

Responsive web and standalone Android share the compact navigation, customer overview and three-step product registration. All 30 catalog products have locally bundled WebP images. Focused checks passed for bilingual search, categories and recent products, explicit confirmation, unknown costs, partial sale, market display and role navigation. Java and Android catalog tests verified stable presentation metadata. Vivo installation and both database fingerprints were verified. The release maintains the existing Java business workflows and schemas.

### V8 market management redesign — 2026-12-13

Web and Android now use separate market dashboards, searchable market lists, compact bulk entry and review, paged reporting history, corrections, and representative management. The browser fixture exercised bilingual market search, stable IDs after editing, representative creation and assignment, draft resume, anomaly blocking, source retention, confirmation, and correction review. The native fixture verified read-only preview and auditable draft discard. The 30 locally bundled crop images and existing SQLite schemas are reused.

### V9 warehouse management redesign

The shared web and Android warehouse workspace includes a role-scoped dashboard, task center, intake and release details, inventory, facilities, quality inspections, and accounts. Owners can switch between warehouse services and their own product business. The interface reads Java-calculated figures and uses existing authorized operations. V9 requires no database migration or seed changes.

Focused browser verification covered intake inspection and approval without reserving capacity, quality observations without stock changes, authorized partial release, populated and empty inventory, staff access restrictions, and English and Bangla mobile layouts in light and dark themes. The Java backend and the web production bundle built successfully.

Android demo 0.13.8 (1308) passed the focused native capacity and role checks. The signed APK installed in place and launched on the connected Vivo. The device SQLite fingerprint matched before and after installation, and all 30 bundled crop images matched the previous APK.

### V10 warehouse booking and product overview

V013 and Android schema 4 add booking plans and event history. Legacy requests keep their original data. Consent records an agreement and allocation selects a unit without reserving its capacity. Physical deposit rechecks capacity, starts billing at the existing rate snapshot, and atomically moves accepted quantities and proportional costs from committed personal stock. Android creates a private SQLite backup before upgrading schema 3. Date-based reminders are displayed in the application.

Focused verification passed for the Java web migration, a browser booking and transfer through partial and full release, and offline Android migration and booking. The signed 0.13.9-demo APK installed in place on the connected Vivo and launched. The schema 3 backup and schema 4 database matched across all 19 legacy tables, including 6 accounts, 61 business entities, and 259,200 market observations. Existing inventory quantities and recorded financial totals matched. All 30 offline crop images match the previous APK.

### V11 validation and product cost recovery

Product registration collects acquisition, transport and handling costs in one step. A shared Java calculator previews the recorded total and validates explicit completeness on web and Android. Unknown amounts remain unknown, and a rejected declaration returns the user to the affected field with entered values preserved. Shared bilingual feedback guides correction across the existing forms. V11 adds no database migration.

Focused browser and Android tests passed for complete costs, partial costs, and a rejected complete declaration. The browser test also verified recovery focus and preservation of entered values. The web and Android builds passed. The signed 0.13.10-demo APK installed in place and launched on the Vivo with an unchanged SQLite fingerprint. All 30 crop images match the prior APK.

### V12 product conversations

Smart Advice opens a bilingual conversation tied to one authorized stock record. The web V014 migration and Android schema 5 add private conversation history and preserve earlier records. The existing AI configuration supplies optional online responses. Suggested questions also support labeled local guidance when the provider is unavailable.

The backend package, web build, isolated browser conversation, and Android upgrade and offline conversation tests passed. The signed 0.13.11-demo APK installed in place and launched on the Vivo. SQLite integrity checks passed and all 21 legacy tables matched the pre-upgrade backup. All 30 crop images match the previous APK.

### V12.1 Gemini configuration

Gemini credentials are validated as opaque header values. Model discovery, generation testing and encrypted saving are separate actions. Web migration V015 adds model preferences. Android keeps the preference in private metadata and the key protected by Android Keystore. The focused mock tests and production builds passed. APK 0.13.12-demo installed in place and launched with the same Android SQLite fingerprint.

### V12.2 Android chat runtime fix

On Android, the crop-name guard threw PatternSyntaxException before contacting Gemini. The shared guard now uses explicit Unicode boundaries without the unsupported flag. Focused browser and Android tests covered incomplete costs. The signed 0.13.13-demo APK installed in place with an unchanged SQLite fingerprint before the authorized device test.

### V12.3 product chat relevance

Recent user and model turns now keep their roles. Product chat selects context for the current topic and attaches only relevant Java evidence. Ordinary care questions can omit cards. Saved messages require no migration, and existing local fallback is reserved for supported suggested questions.
