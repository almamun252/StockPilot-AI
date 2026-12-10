# Requirements baseline

**Phase06 complete and verified (2026-12-11):** customer requests, intake/receiving, atomic deposits, scoped batch inventory and movement history;217 passing tests and Phase04/05/06 packaged smokes PASS. Original174 tests and74 pure core files are preserved. Phase07 is not started and requires approval. Java21 runtime and visual UML remain unverified.

Status: approved requirements preserved from Phase 01/02. Phase 03 implements and tests the framework-independent inventory/billing/sale core and console demonstrations, not the full production modules below. Official DIU CSE221 Fall2026 topics/CLOs have actual core evidence in the [course record](OFFICIAL_COURSE_SYLLABUS.md) and [academic mapping](academic/OOP_CONCEPT_MAPPING.md). GUI objective/final academic validation remain deferred.

## Functional modules

| ID | Module | Intended behavior |
| --- | --- | --- |
| FR-01 | User and role management | Authenticate users and enforce backend role/resource permissions |
| FR-02 | Farmer and trader management | Maintain product owner profiles independently of warehouse ownership |
| FR-03 | Warehouse management | Maintain facilities, storage allocation, capacity, and operational access |
| FR-04 | Product management | Maintain product definitions, units, and storage/quality characteristics |
| FR-05 | Stock deposit management | Validate intake and create traceable owner-linked batches |
| FR-06 | Batch inventory management | Track batch balances and all quantity movements |
| FR-07 | Quality and risk monitoring | Record condition, shelf life, and storage risks |
| FR-08 | Storage billing | Calculate and track charges and adjustments under agreed policies |
| FR-09 | Market data management | Import/store observations with source, market, date, unit, currency, and provenance |
| FR-10 | Market forecasting | Produce explicitly labeled forecasts with methodology and uncertainty |
| FR-11 | AI recommendations and profit optimization | Explain validated market and financial scenarios through replaceable AI providers |
| FR-12 | Stock withdrawal | Support authorized partial/full withdrawal with atomic balance updates |
| FR-13 | Sales and transactions | Record explicit sales, financial outcomes, and related stock movements |
| FR-14 | Notifications and alerts | Surface inventory, quality, billing, market, and recommendation events |
| FR-15 | Dashboard and reporting | Present authorized summaries, trends, balances, and transaction history |

## Mandatory business and quality constraints

- BR-01: Quantity and warehouse capacity cannot become negative or exceed available allocation. Define units/conversions and concurrent update handling before implementation.
- BR-02: Product ownership remains separate from warehouse ownership. Enforce owner and facility access in Java, including direct resource requests.
- BR-03: Stock, capacity, billing consequences, and movement history must remain consistent in one operation. Define rollback and retry/idempotency behavior.
- BR-04: Java performs deterministic money calculations using `BigDecimal`. Agree currency, rounding, rate basis, charge intervals, partial movement allocation, transport costs, and initial cost attribution.
- BR-05: Withdrawals and sales cannot remove more than available stock. Their lifecycle relationship must prevent double deduction.
- BR-06: Core domain logic is framework-independent and unit-testable; controllers contain no business rules. The frontend does not decide authoritative balances or permissions.
- BR-07: Never expose API keys, credentials, sensitive user information, or internal exception details to clients or logs.
- BR-08: Keep traceable transaction history; define corrections/reversals and retention rather than silently rewriting stock history.
- BR-09: Validate inputs server-side and return consistent safe errors. Use transactions and custom domain exceptions where meaningful.
- BR-10: Keep architecture modular and educationally readable. Use meaningful business-rule tests, and update documentation after every phase.

## Market and AI requirements

Java prepares validated historical/current market prices, seasonal demand, quantity, initial cost, storage expenses, product condition, remaining shelf life, transportation expenses, and market uncertainty. Missing inputs must remain explicitly missing, never invented.

Market observations require provenance and timestamps. Actual/historical/simulated/forecast labels must be visible to analysis and presentation; an old actual observation may also be historical. Storage folders are organizational aids, not a substitute for metadata.

Market collection, statistical forecasting, deterministic profit calculations, and LLM explanations are distinct stages. Java calculates financial scenarios and constraints; AI interprets them. Gemini is the initial proposed provider behind an interface supporting future OpenAI or Claude adapters.

Allowed recommendation outcomes: `SELL_NOW`, `HOLD`, `PARTIAL_SELL`, `SELL_URGENTLY`, `WITHDRAW`, `INSUFFICIENT_DATA`. Validate structured provider output, freshness, applicability, and any proposed quantity in Java. Plan explicit timeout, failure, and insufficient-data handling; do not fabricate a successful recommendation on provider failure.

AI has no assumed access to live prices and must never execute a sale or withdrawal. Execution always requires an explicit authorized backend operation.

## Planned verification scenarios

- Reject invalid/negative amounts, excessive withdrawals, over-capacity deposits, and cross-owner access.
- Preserve remaining quantity, costs, capacity, and history through partial and full movements.
- Reject or safely serialize competing mutations; roll back all effects on failure; handle retry duplicates.
- Verify `BigDecimal` rounding and billing boundaries against agreed examples.
- Validate data provenance/freshness, distinguish forecast from observation, and handle missing data and provider failures.
- Verify recommendations cannot cause inventory mutations.

These are future acceptance scenarios, not executed tests.

Phase 03 refinement: core versions of quantity/capacity, owner/facility guards, partial/full release, rate snapshots, billing rounding, invoice ownership, release-linked sale allocation, local I/O and explicit unavailable AI have executed JUnit evidence. Production security, SQLite transaction/concurrency, durable retry, forecasting evaluation and provider integration acceptance tests remain future work. [Current report](PHASE03_COMPLETION_REPORT.md).

## Mandatory academic Java requirements

These permanent requirements apply to every subsequent phase, alongside all business/security constraints.

- AC-01: Use beginner-to-intermediate-friendly Java and descriptive class, method, and variable names without weakening correctness or security.
- AC-02: Make required OOP concepts visible in real Java source. Add short, meaningful English comments near important implementations explaining concept and purpose; avoid redundant comments.
- AC-03: Prefer explicit constructors, necessary getters/setters, abstract classes, interfaces, overridden methods, and exception handling over code generation. Preserve encapsulation and invariants.
- AC-04: Avoid Lombok, unnecessary reflection, excessive annotations, and overly complicated core patterns. Keep core models and business rules independent of Spring Boot wherever reasonably possible.
- AC-05: Use OOP for actual business behavior, with separate business, persistence, REST, external API, and frontend responsibilities. Do not invent artificial demonstration-only domain classes or methods.
- AC-06: Plan runnable console examples in a framework-independent demonstration package using actual domain classes and existing rules. They must not require Spring Boot, a database, or provider credentials. No Java code is authorized by this documentation update.
- AC-07: Maintain all six documents in `documentation/academic/`: `OOP_CONCEPT_MAPPING.md`, `JAVA_CLASS_EXPLANATION.md`, `UML_CLASS_DIAGRAM.md`, `BUSINESS_LOGIC_EXPLANATION.md`, `VIVA_QUESTIONS_AND_ANSWERS.md`, and `PRESENTATION_GUIDE.md`.
- AC-08: For every implemented concept record its name, Java source path, class/method names, implementation explanation, rationale, real-world business purpose, simple viva explanation, and possible viva questions with answers. Add demonstration/test evidence and honest status.
- AC-09: Update academic documentation alongside Java implementation in every phase; review accuracy at each phase gate.
- AC-10: Permit modern frontend libraries, advanced components, charts, animations, and professional UI techniques while keeping authoritative business logic exclusively in Java.
- AC-11: Final academic review must establish that students can confidently explain the complete core Java implementation in their presentation and viva.
- AC-12: The official university OOP syllabus topics/CLOs are received. Keep official, related, and supplementary topics distinct; map them to actual Java implementations and resolve gaps before final academic validation. Optional Java Swing billing demonstration requires confirmation of academic necessity; React stays primary.

## Pending requirements

Original syllabus document/page references and grading rubric; optional Swing necessity; real equipment/product safety thresholds; licensing and availability of Bangladesh market sources; actual forecast evaluation; AI consent/privacy/cost/model; refunds/reversals and disposal/transfer extensions; exports; deployment, performance, backups/restores and retention. These are distinct from syllabus topic receipt, which is complete.

## Phase 02 design requirements and chosen defaults

- DR-01: Initial context Bangladesh, currency BDT, business timezone Asia/Dhaka; kg quantities to 3 decimals, INTEGER grams in SQLite, INTEGER paisa money and micro-BDT rates. Java uses BigDecimal with exact checked persistence conversions.
- DR-02: One role per account; users subclass User/Customer as documented. Assigned facility authorization and customer ownership are enforced separately from subtype capabilities. Each storage subtype has meaningful compatibility and charge-component behavior.
- DR-03: A request/deposit/batch has one owner, product, unit and immutable lifetime rate snapshot. Approval does not reserve capacity; Java checks capacity and unit compatibility under a write transaction at receipt.
- DR-04: Daily or fixed 30-day monthly billing uses elapsed seconds, contiguous half-open quantity segments and HALF_UP paisa rounding per closed segment. Partial withdrawal bills old quantity to release time; full withdrawal stops further storage charges. Later rates affect new deposits only.
- DR-05: Direct sale requires owner-confirmed terms and assigned staff fulfillment; post-withdrawal sale consumes only an existing release's unsold quantity. All sale records reference releases; inventory decrements once.
- DR-06: Separate warehouse issued storage revenue, cash receipts, customer sales revenue and customer profit. Derive paid/outstanding states without double-counting payments as costs.
- DR-07: Normalize SQLite references with explicit PK/FK/UNIQUE/CHECK/indexes; distinguish DDL local guarantees from Java cross-row and authorization checks. Parameterized JDBC, foreign keys per connection, short serialized writer transactions, optimistic batch versions and durable idempotency are required by design.
- DR-08: Market collection, series validation, Java baseline forecasting, deterministic finances, provider advice and authorized execution remain separate. Label observed/simulated/historical/predicted inputs; return explicit insufficient-data/provider-unavailable fallback without invented prices.
- DR-09: Use Maven Wrapper and Java 21 compilation compatibility, without uninstalling Java 25 or changing global settings. Verify Java 21 runtime behavior later; exact package versions/checksums are pinned during approved build setup.

Canonical detailed behavior is in [workflows](BUSINESS_WORKFLOWS.md), [architecture](SYSTEM_ARCHITECTURE.md), [database](DATABASE_DESIGN.md), [API](API_DESIGN.md), [security](SECURITY_DESIGN.md) and [AI design](AI_ARCHITECTURE.md). These are planned implementation constraints, not working feature claims.

## Phase05 accepted implementation

FR03/04 catalog/facility configuration is implemented and tested: flat categories/products, KG measurement/configurable requirements, warehouses/assignments, storage subtype reconstruction, capacities/status, immutable effective rates and compatibility without allocation. Admin owns definitions/infrastructure; assigned managers own rates under the approved matrix. No stock creation or Phase06 workflow. [Actual report](PHASE05_COMPLETION_REPORT.md).

## Phase06 implemented acceptance

FR05/06 receiving/deposit/inventory is verified with217 tests and three smokes. Customer request origin/ownership is validated by real subtypes; preapproval intake, manager decisions, receiving confirmation, no-reservation suggestions and atomic deposits preserve original versus measured quantities. Distinct owner batches retain explicit accepted-lot cost, immutable rate and initial billing cursor. Operator/private reads are scoped before filters, counts, pagination and totals. No direct balance update or stock-decrement workflow is exposed. See [report](PHASE06_COMPLETION_REPORT.md).
