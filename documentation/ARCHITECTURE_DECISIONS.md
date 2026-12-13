# Architecture decisions and open questions

Date: 2026-12-10 (Asia/Dhaka). Phase 01/02 constraints are preserved; Phase 03 implements the plain Java core while production integration remains planned. Current evidence: [Phase 03 report](PHASE03_COMPLETION_REPORT.md). Canonical designs: [system](SYSTEM_ARCHITECTURE.md), [database](DATABASE_DESIGN.md), [workflows](BUSINESS_WORKFLOWS.md), [security](SECURITY_DESIGN.md), [AI](AI_ARCHITECTURE.md).

## Accepted constraints from the brief

| ID | Constraint | Rationale/consequence |
| --- | --- | --- |
| ADR-001 | Java 21 LTS owns all core business logic; Spring Boot REST and Maven | Preserve academic focus and independently testable rules |
| ADR-002 | SQLite is the persistence target | Simple local deployment; serialize writes appropriately and verify concurrency behavior |
| ADR-003 | React/TypeScript presentation with Tailwind, shadcn/ui, Lucide, and Recharts | UI consumes authoritative Java API responses |
| ADR-004 | Gemini initially behind a provider-independent boundary | Keep SDK details outside domain logic; support later adapters |
| ADR-005 | Deterministic Java finances using `BigDecimal`; AI is advisory | Reproducible costs/profits and explicit authorized operations |
| ADR-006 | Product ownership and warehouse ownership are independent | Model and authorize owner/facility access separately |
| ADR-007 | Academic readability and explicit meaningful Java OOP are mandatory in every phase | Descriptive names, explicit source, short English concept-purpose comments, and actual business behavior; avoid Lombok and unnecessary indirection in core code |
| ADR-008 | Plan framework-independent console demonstrations using actual domain classes | Reuse rules without Spring, persistence, or live providers; defer concrete package/path until approved design |
| ADR-009 | Maintain six academic documents alongside implementation | Trace each concept to source, business purpose, explanations, viva answers, and evidence; validate official syllabus coverage before academic sign-off |

## Proposed architecture (not implemented)

Use a modular monolith rather than distributed services. Organize Java into domain, plain services, application, API and infrastructure boundaries using the Phase 02 package plan. Start with a single backend Maven project; domain/services remain framework-independent.

```text
React UI -> Java REST API -> application use cases -> framework-independent domain
                                     |
                                     +-> persistence ports -> SQLite adapters
                                     +-> market source ports -> validated observations
                                     +-> forecast port -> statistical forecasts
                                     +-> AI provider port -> Gemini adapter (later)
```

Dependencies point toward domain abstractions. Domain code must not depend on Spring, SQL drivers, HTTP, or provider SDKs. Application use cases own authorization coordination and transaction boundaries; domain objects enforce invariants. Infrastructure adapters implement persistence and external integrations. API DTOs prevent persistence and secret-bearing objects from leaking to clients.

Inventory, capacity, billing effects, and history updates need atomic transactions. Define concurrency control and idempotency alongside the schema. SQLite has constrained write concurrency; evaluate transactions, busy timeouts, foreign-key enforcement on connections, and journaling choices before deciding settings. These are design questions, not configured guarantees.

Market workflow: acquire and validate observations -> label provenance/freshness -> generate and evaluate forecasts -> calculate financial scenarios in Java -> request and validate AI advice -> display for a user decision. AI receives only necessary data; it does not obtain database mutation privileges.

The planned Java demonstration package depends on real domain classes, not controllers, Spring startup, database adapters or SDKs. Phase 02 chooses `bd.edu.diu.stockpilot.demo` and the entry-point plan in the presentation guide. Commands/results await an approved build and source. Examples use labeled fixtures, reuse business rules, and never mutate production data.

Prefer explicit constructors, necessary accessors, interfaces, justified abstract classes, overrides, and exception handling so students can see and explain OOP. Avoid Lombok, unnecessary reflection, excessive core annotations, and complicated patterns; preserve invariants when exposing setters. Advanced frontend techniques remain allowed, while Java remains authoritative. Maintain implementation-specific academic evidence in `documentation/academic/` throughout development.

## Phase 02 compatibility findings and dependency strategy (historical)

Local inspection found Java/javac 25.0.4.1, Node.js 26.13.0, npm 11.20.0, and Git 2.55.0.windows.3. Maven is absent from PATH. Only a Java 25 installation was found in the inspected standard JDK roots. No dependencies have been installed or resolved.

- Java 21 remains the target. A newer compiler's `--release 21` can constrain language/API output, but it does not replace testing on a Java 21 runtime. Configure a Java 21 toolchain before implementation verification.
- The [official Spring Boot system requirements](https://docs.spring.io/spring-boot/system-requirements.html), consulted 2026-12-10, list Java 21 within the supported range and Maven 3.6.3 as a minimum. Treat the page as a moving reference; select a supported release and verify its version-specific requirements before writing a POM.
- Plan a supported Maven 3.9.x release or reviewed wrapper, subject to release verification at setup. Do not pin a patch version or download a wrapper in this phase.
- The [official Vite guide](https://vite.dev/guide/), consulted 2026-12-10, lists Node.js 20.19+ / 22.12+ requirements. Node 26 exceeds those numeric floors; compatibility with the eventual template and package engines is unverified. Vite is a proposed build-tool choice awaiting confirmation, not an installed dependency.
- Defer exact Spring Boot, SQLite JDBC, migration tooling, React, TypeScript, Tailwind, shadcn/ui, Lucide, Recharts, AI SDK, and test dependency versions until scaffolding. Use the selected Boot dependency management for compatible Java libraries, preserve the JUnit 5 requirement, and review any Boot default that differs from it. Pin frontend direct dependencies and commit the generated lockfile at that time.

## Phase 01 question register (historical)

The following questions were open after Phase 01. This planning history is superseded by the current Phase 02 decisions below and canonical linked designs for resolved items; it is not a second current design.

| Topic | Required decision |
| --- | --- |
| Persistence | JDBC versus ORM; SQLite driver/dialect; migration tooling; IDs and timestamps |
| Security | Session versus token model, password storage, permission matrix, ownership/facility scope, multi-role users |
| Inventory | Units, precision, capacity basis, batch allocation, damaged/spoiled stock, concurrency and retry semantics |
| Billing | Currency, decimal scale/rounding, rates, partial days, billing time zone, partial withdrawal charge attribution |
| Sales | Sale reservation versus release, settlement, initial cost allocation, transportation, reversals, and audit trail |
| Quality | Condition measurements, remaining shelf life, risk thresholds, notification policy |
| Market | Geographic scope, sources/licenses, ingestion cadence, provenance schema, freshness thresholds, evaluation datasets |
| Forecasting | Baseline methodology, minimum data, horizon, seasonality handling, uncertainty and backtesting metrics |
| AI | Gemini model/SDK, structured output schema, data minimization, consent, timeouts/retries, quotas and failure handling |
| Frontend/API | Vite choice, DTOs/errors, pagination, CORS policy, UI/accessibility and reporting needs |
| Operations | Tool setup, deployment topology, backups/restores, retention, performance targets and logs |
| Academics | Official OOP rubric, presentation and submission requirements |

## Phase 02 decisions

| ID | Decision | Reason and limits |
| --- | --- | --- |
| ADR-010 | Bangladesh, BDT, Asia/Dhaka; UTC instants and Dhaka business dates | Consistent local context; Java validates dates and server assigns operation instants |
| ADR-011 | BigDecimal in Java; SQLite INTEGER paisa, grams and rate micro-BDT in STRICT tables | Exact checked conversions, no floating-point money; range-check aggregates too |
| ADR-012 | Explicit JDBC repositories and ordered SQL migrations later, no initial ORM | Understandable persistence without domain annotations; pin driver/runner versions during integration |
| ADR-013 | Single-role User/Customer hierarchy and four storage subtypes | Distinct origin/capability and environment/rate behavior; no role-only resource access |
| ADR-014 | One request/deposit/batch and immutable lifetime rate | Simple ownership and billing history; split large intakes explicitly; transfers deferred |
| ADR-015 | Daily or fixed 30-day monthly elapsed-second billing; half-open quantity segments and HALF_UP charge rounding | Close old quantity before release; new rates affect new deposits only |
| ADR-016 | Every sale references a physical release; owner intent and staff confirmation for direct sales | Prevent double inventory deduction and unauthorized sale terms |
| ADR-017 | Separate warehouse revenue/receipts from customer sales/profit; chronological cost allocation | Avoid double counting; unsupported refunds/reversals need approved extensions |
| ADR-018 | Foreign keys per connection, short IMMEDIATE writer transactions, WAL candidate, batch versions and idempotency | DDL local checks plus Java cross-row guards; temporary SQL locking/rollback tested, JDBC untested |
| ADR-019 | Same-origin sessions, CSRF and adaptive password encoding with contextual authorization | Simple Spring integration; review Argon2id integration/work factors in Phase 04 |
| ADR-020 | Java MA7 forecast baseline and provider-independent advisory AI | Provenance, freshness and evaluation; explicit insufficient-data/provider-failure fallback |
| ADR-021 | Maven Wrapper with release21/JUnit 5, no global Maven prerequisite or Java 25 uninstall | Pin distribution/checksum in Phase 03; verify Java 21 runtime later |
| ADR-022 | DIU CSE221 Fall2026 topics/CLOs received, official/related/supplementary separated | Design coverage complete; source evidence/final validation pending; Swing necessity unconfirmed |

## Phase 03 implementation refinements

| ID | Decision | Reason and verification |
| --- | --- | --- |
| ADR-023 | Active module backend-java per explicit Phase 03 request; old empty backend scaffold retained | No unnecessary redesign/deletion; Java package root unchanged |
| ADR-024 | Require configured environmental ranges/shelf lives; all classroom values synthetic | Replaces illustrative fixed agricultural profiles; no unverified crop thresholds hardcoded |
| ADR-025 | Plain Java domain aggregate staging plus canonical local InventoryService registry | Guard ownership/capacity/chronology and duplicate allocation; does not claim durable idempotency/authentication or production multi-process transactions |
| ADR-026 | Local CSV, SIMULATED-only configured scenario and unavailable-AI implementation | Demonstrates interfaces honestly without premature statistical forecasting or external SDKs |
| ADR-027 | Maven Wrapper 3.3.4, Maven 3.9.11, Compiler 3.14.1, Surefire 3.5.4, JUnit 5.12.2 | Clean build/tests/demos pass on Java 25, release21/class major 65; actual Java 21 runtime not available for testing |
| ADR-028 | Invoice core implements DRAFT/ISSUED and receipts; VOID/refunds and batch-linked handling allocation remain deferred | Avoid falsely implementing complete production billing/corrections; current handling fees are disclosed owner-level costs |

## Remaining current decisions

- Review defaults before implementation: fixed 30-day monthly billing, grandfathered rates, release despite outstanding debt, no reservations, single-role users, and product/equipment ranges.
- Core wrapper/compiler/Surefire/JUnit pins and checksum are verified. Later choose supported Boot/security, SQLite JDBC, migration runner and frontend versions. Boot3.5 remains a historical compatibility candidate, not a support-lifecycle guarantee.
- Verify JDBC transaction/foreign-key/WAL behavior, atomic migrations, backup/restore and Java 21 runtime. DDL alone cannot enforce cross-row capacity, ownership, temporal/lifecycle or aggregate-money rules.
- Confirm original grading rubric/page references and optional Swing necessity; official topic receipt is complete.
- Validate real environmental/quality/shelf-life thresholds and Bangladesh market source licenses; equipment examples are not a food safety standard.
- Select AI model/SDK, consent/privacy/budget, evaluated forecasting dataset, alert/report/export requirements, deployment, recovery and retention.
- Design refunds/credit notes, sale/release reversals, transfers and disposal before supporting them; do not edit retained history to simulate these features.

## Risks and mitigations to plan

- Java 21 runtime verification is still outstanding. The pinned wrapper build is verified on Java 25; Maven's bundled Guice emits a deprecated Unsafe warning that did not fail the core build. Core runtime depends only on java.base, not Guice.
- Unverified dependency combinations can conflict (including JUnit 5 expectations): perform a resolved dependency review and minimal build before features.
- Concurrent writes may violate stock/capacity invariants if checks are outside transactions: design atomic conditional updates and test competing operations.
- Undefined billing and stock lifecycle rules can produce double charges/deductions: agree worked examples and transition rules before implementation.
- Sparse, stale, simulated, or unlicensed market data can mislead: require provenance, explicit labels, freshness gates, and evaluated forecasts.
- LLM outputs may be invalid or misleading: validate structured results, constrain recommendations to computed scenarios, and require authorized user actions.
- Owner information and provider credentials require protection: minimize data sent externally and restrict backend access.

## Phase04 decisions - 2026-12-10

Boot4.1.3 / Security7.1.3 / Framework7.0.11, SQLite JDBC3.55.0.0 and Bouncy Castle1.87 are pinned. Java release21 and JUnit5.12.2 stay unchanged. JUnit5 owns embedded-server lifecycle with Boot testing utilities; no Spring JUnit6 extension. [Boot requirements](https://docs.spring.io/spring-boot/4.1/system-requirements.html), [supported versions](https://github.com/spring-projects/spring-boot/wiki/Supported-Versions), [Spring test support](https://docs.spring.io/spring-framework/reference/testing/testcontext-framework/support-classes.html).

Keep the approved session/CSRF architecture and actual User hierarchy. Add persistent authentication_version through V002 to revoke old sessions after password/status changes, including reactivation. Exempt password-bearing requests from durable idempotency fingerprints; nonsecret commands use receipts.

Use a small explicit account migration runner: ordered immutable SQL resources, SHA256 metadata, IMMEDIATE atomic transaction, unknown/checksum/order rejection and refusal to adopt unversioned DBs. No whole-schema startup or production data.

Official Maven checksum matches, but host Windows Code Integrity blocks the unsigned SQLite DLL. No downgrade, database substitution or policy bypass. Normal-user verification and approved-environment remediation are required. Original80 files and38 evidence records remain intact. Phase04 incomplete; no Phase05 authorization.

## Final Phase 04 acceptance - user-executed verification

**COMPLETE AND VERIFIED.** The user reports execution in their normal Windows environment on **2026-12-10**: clean Maven build and all121 tests passed, zero failures/errors/skips; all five console demonstrations passed. The local Surefire files also contain121 passing results. These are user-executed results, not an earlier Codex runtime claim.

Verified snapshot:109 production/demo Java files,74 pure core files,80 original source/test files unchanged,38 academic evidence records,25 lecture topics,57 checked UML classes and591 local documentation links. Java21 compilation/class-file major65 verified on Java25; actual Java21 runtime and visual UML rendering remain unverified.

User-executed smoke: startup/health200; Farmer registration201/PENDING; administrator login/activation200; customer login/profile200; unauthorized admin403; logout204; subsequent protected profile401; overall PASS. The previous native-loader blocker is resolved in that environment. Codex did not modify Windows security policy. The [SQLite investigation](PHASE04_SQLITE_DIAGNOSTICS.md) remains historical evidence. Phase05 is explicitly authorized by the subsequent user request; Phase06 is not.


## Phase05 decisions - 2026-12-11

- Preserve the published main checkpoint6dba0f3 and v0.4.0; no commit/tag/push. Dependency pins/Java21 target unchanged. SQLite works in this Codex session; no Windows policy change.
- Follow the existing matrix rather than broaden manager infrastructure access: administrator defines catalogs/facilities/units, assigned managers create rates. Operator is immutable and not a product owner; an operational operator receives an initial explicit warehouse assignment as part of creation.
- Add minimal V003 metadata absent in the draft: active/descriptions, fixed KG unit and persisted unit temperature/airflow. Preserve all previous migration bytes; server targets3 explicitly, legacy migration API retains2. No stock tables.
- Keep immutable domain classes unchanged; wrap persistence metadata, reconstruct real objects and delegate polymorphism/aggregation. Responses explicitly project safe fields; decimal persistence uses checked grams/micro-BDT.
- Rates are append-only, no backdating, unique start; effective intervals end at the next start. No invoice-level handling component added to StorageRate. Definition replacement is conservatively blocked once stock history exists; later versioned-product/transfer policy is deferred.
- Full174 tests, five pure demos, packaged auth and management smokes pass. The original38 evidence records,25 topics,80 core/source hashes and11 regression/helper files remain preserved. Phase06 requires explicit approval.

## Phase06 decisions - 2026-12-11

- Preserve stack, core and original174 tests. Add only V004 intake/deposit/inventory/history and keep V001-V003 unchanged. Production/dev target CURRENT_VERSION4; test-only legacy V003 fixture target preserves prior schema-specific regressions. All three smokes run V004.
- Follow existing inspect-before-approval domain policy, with optional receiving confirmation after approval. Pin approval evidence separately; latest receipt controls actual physical quantity. Stable per-request sequence numbers resolve same-second ordering.
- Historical domain users represent recorded active-at-the-time evidence, never current access. All current authorization is independently checked. No core persistence setter or reflection introduced.
- No reservation. Occupancy is SUM persisted remaining grams; SQLite IMMEDIATE plus insert/capacity/retention guards coordinates concurrent deposits. All physical writes/audit/receipt commit atomically.
- Each batch pins immutable rate ID and initial billed_until=deposit instant. Initial accepted-lot cost is explicit; estimate is not automatically prorated. No charging formula/invoice/payment added.
- Deployed movement schema is DEPOSIT-only; full canonical target design retains future RELEASE references. Future approved migrations must extend guards; do not create withdrawn-stock tables prematurely.
-217 clean tests, three packaged smokes and five demos pass. No global policy change or Git checkpoint. Phase07 requires explicit approval.

## Phase08 implementation choices - 2026-12-11

Approved workflow retained: one physical release executes the complete approved withdrawal quantity; partial withdrawal means requesting part of the batch. Request/approval reserve nothing. A pending owner-confirmed direct-sale intent blocks ordinary release; operator execution creates release plus sale atomically. Later sales allocate only released unsold quantity. Unpaid-release policy is retained.

Operators do not impersonate managers to issue invoices. They persist the domain's closed old-quantity segment; an authorized billing run later claims it once. Batch If-Match plus IMMEDIATE transactions protect competing operations. Residual cost allocation and actual profit reuse unchanged Java domain behavior.

Unresolved policy retained: owner-level handling fees lack batch/release allocation; disclose provisional profit and withhold final realized profit where they apply. No silent zero/allocation. Disposal authorization and billing/cost treatment remain undefined, so observation-only quality is unchanged. No refunds/voids, scheduler, market/AI or Phase09 work.

## Phase09 decisions - implementation unverified, 2026-12-11

Trusted manual market writes/imports/retractions are administrator-only. All active accounts may read shared market history and generate immutable forecasts; private projections still require ownership/assigned manager authority. Source attestation is explicit and does not claim independent verification. No authorized external source is configured, so no scrape/API adapter or real dataset is fabricated. PersistedMarketDataProvider implements the existing provider boundary (default ACTUAL WHOLESALE); alternate adapters can preserve that contract.

New framework-independent analysis/market classes implement the original PriceForecastingStrategy interface without editing protected Phase03 files. Daily complete windows, explicit price type/provenance, elapsed-day regression and user-supplied plausibility ratio make assumptions visible. Missing dates are rejected rather than interpolated. Evaluation is a retrospective walk-forward algorithm capability, not a claim of measured accuracy or forecasts issued historically. No evaluation run occurred.

Projection reuses ProfitAnalysisService, ProfitAnalysis and BillingService. Configured shelf-life and explicit freshness/cost inputs constrain scenarios; missing/adverse quality, simulated/retracted inputs and unallocated owner-level fees leave analysis incomplete. No assumed shrinkage/disposal model, automatic transactions or AI recommendations. Full testing remains Phase12; academic/source-catalog/UML reconciliation remains Phase13 as explicitly requested. Existing234 tests and previous academic verifier requirements are unchanged; no new test evidence is asserted.


### UI/UX V4: shared presentation with Java review calculations — implemented
Reuse the React frontend and the existing REST/native adapters. SaleReviewService and AccountsViewService provide framework-independent Java calculations to both runtimes; existing inventory/release/sale services remain the mutation boundary. Expose narrowly authenticated V4 web read/review endpoints with fresh service-level ownership checks. No database migration or synchronization is introduced. Existing advanced workflows remain available in contextual expandable sections; unsupported Android imports/printing are hidden.

V6 accepted (2026-12-13): a dedicated MarketAdministrator specializes User with market-only capabilities. Shared Java reporting still checks current roles and assignments inside transactions. SeedCleanupPlanner preserves connected seed components whenever modified or referenced by later work. AUTO selects a single price provenance, never a mixed forecast series.

### V7 catalog presentation

The existing catalog repository adds a read-only `catalogKey` from persisted seed membership. The shared client maps this key to bundled images, keeping translated names and presentation separate. No schema change is needed. New catalog products use a fallback icon.

### V8 reporting presentation

The shared Java reporting service runs the existing row validation in preview mode without saving observations, receipts, or audit events. Confirmed submission still uses the existing transaction and idempotency rules. Discarding a draft retains the row and records the action. History presents groups based on recorded market, date, reporter and status, since the existing schema stores individual observations.

### V9 warehouse workspace scope

Reuse the existing intake, quality, release, and billing operations. The workspace endpoint provides the operator's assigned facilities, while ownership remains a separate condition for expense records. Android reports reuse the domain occupancy calculation. Selecting a warehouse in the interface does not grant a permission.

### V10 booking terms and physical inventory

The shared Java booking terms use the existing billing and proportional cost-allocation rules. Accepted quotes are retained separately from the deposit rate snapshot. Booking commitments constrain personal-stock sales and do not increase warehouse occupancy. Web and Android persist booking terms and events separately from legacy requests. Extensions change the collection date without moving stock or creating an invoice.

### V12 conversational context and evidence

Both platforms use the same Java conversation service with platform-specific context, persistence, and provider implementations. The service refreshes authorized stock context before sending a bounded request and retains each answer's evidence. Gemini may explain stock information and select evidence cards whose figures come from Java. Temporary history stays in memory.
