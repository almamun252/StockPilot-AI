# StockPilot AI development instructions

## Scope and phase control

- Academic project: **Smart Storage and Market Prediction System**; application brand: **StockPilot AI**.
- Work only inside the authorized project directory. Review existing files before modifying or deleting them; preserve user work and Git history.
- Complete one phase at a time. Phases 01-05 are approved. Phase04 acceptance is verified by user-executed results. Phase06 is explicitly authorized; stop after Phase06 and obtain approval before Phase07. A phase with failed required startup or tests remains incomplete.
- Do not generate business features, Java domain classes, a frontend application, or API integrations during Phase 01.
- Obtain approval before major scope or technology changes. Do not install system tools or change global configuration as part of initialization.
- The official Daffodil International University CSE221 Fall 2026 topic list and CLOs have been supplied. Use `documentation/OFFICIAL_COURSE_SYLLABUS.md` and the canonical academic mapping; distinguish official, related, and supplementary topics. Actual Java evidence and final academic validation remain pending.

## Architecture and stack

- Preserve Java 21 LTS, Spring Boot, Maven, SQLite, React, TypeScript, Tailwind CSS, shadcn/ui, Lucide, Recharts, REST, JUnit 5, Git, and Gemini initially behind a provider-independent boundary.
- Inspect compatibility before pinning dependencies. Do not silently change the Java target to match a locally installed newer JDK.
- Keep active Java module `backend-java/`, `frontend/`, `database/`, `datasets/`, `documentation/`, and `scripts/` separate. The earlier empty `backend/` scaffold is historical and retained; do not introduce a competing Java module there.
- Use a readable modular monolith initially. Keep domain models and core business logic framework-independent and separately testable.
- Controllers translate HTTP requests and responses; application services coordinate use cases and transactions; domain code owns business rules; infrastructure implements persistence and external services.
- The frontend handles presentation, interaction, visualization, and Java REST API communication only. Java owns validation, authorization, allocation, inventory, billing, profit calculations, market analysis, AI communication, and transaction management.

## Business integrity and security

- Product owners (farmers and traders) are distinct from warehouse owners/operators. Enforce resource ownership and role permissions on the backend for every relevant operation.
- Prevent negative inventory, unauthorized operations, inconsistent transactions, duplicate mutation effects, and warehouse capacity violations.
- Use `BigDecimal` for money and explicit decimal quantities where needed; define currency, units, rounding, billing periods, and time rules before calculations are implemented.
- Deposit, partial/full withdrawal, and sale operations must preserve batch traceability, billing, and transaction history atomically. Follow the Phase 02 workflow design: all sales reference completed releases, and after-withdrawal sales never deduct inventory again.
- Never hardcode secrets, put provider credentials in frontend configuration, log sensitive information, or return sensitive internal data to clients.
- Keep real `.env` files, databases, backups, private datasets, and generated artifacts out of Git. `.env.example` contains placeholders only.

## Market and AI boundaries

- Separate market collection, statistical forecasting, deterministic financial calculations, and AI explanations/recommendations.
- Label actual observations, historical observations, simulated data, and forecasts explicitly. Preserve provenance, observation time, units, currency, and freshness; these labels may overlap conceptually (e.g. historical actual observations).
- AI must consume validated inputs. Do not assume an LLM has live market data. Treat missing/stale/inadequate data explicitly.
- Keep providers replaceable: Gemini first, OpenAI or Claude later. Provider-specific SDKs and payloads belong in infrastructure adapters.
- Recommendation outcomes: `SELL_NOW`, `HOLD`, `PARTIAL_SELL`, `SELL_URGENTLY`, `WITHDRAW`, `INSUFFICIENT_DATA`.
- Recommendations must never execute sales or withdrawals automatically. Require an explicit authorized operation.

## Educational and delivery standards

- Demonstrate OOP through useful responsibilities, not artificial hierarchies or concept counts. Maintain `documentation/academic/OOP_CONCEPT_MAPPING.md` with actual implementation and test evidence as it becomes available. The original `documentation/OOP_CONCEPT_MAPPING.md` is a navigation entry.
- Use clear names, encapsulation, constructor-injected dependencies, meaningful exceptions, and small cohesive classes. Avoid unnecessary abstraction.
- Add meaningful JUnit 5 tests for business invariants and integration tests for persistence, authorization, and transaction boundaries when those features exist.
- Exercise multithreading only where justified; ensure concurrency preserves inventory/capacity and SQLite transaction constraints.
- Review documentation consistency after each phase and update `documentation/DEVELOPMENT_PROGRESS.md`. Record decisions and their status in `documentation/ARCHITECTURE_DECISIONS.md`.
- Never claim a feature works unless implemented and tested. Distinguish planned, implemented, verified, and blocked work.
- Do not commit, push, publish, or begin a subsequent phase unless authorized by the user.

## Mandatory academic Java rules (every subsequent phase)

1. Write clean, readable, beginner-to-intermediate-friendly Java without sacrificing correctness or security.
2. Use descriptive, intuitive class, method, and variable names.
3. Make every required OOP concept explicitly visible and easy to identify in Java source code.
4. Add short, meaningful English comments near important OOP implementations explaining the concept and its purpose. Avoid excessive or redundant comments.
5. Prefer explicit Java constructors, getters, setters where necessary, abstract classes, interfaces, overridden methods, and exception handling instead of hiding academic concepts behind code generation. Accessors must preserve encapsulation and invariants.
6. Avoid Lombok, unnecessary reflection, excessive annotations, and overly complicated design patterns in the core domain layer.
7. Keep core Java domain models and business logic independent of Spring Boot wherever reasonably possible and independently testable.
8. Implement actual business behavior through OOP concepts. Do not introduce artificial classes or methods solely to demonstrate concepts.
9. Separate Java business logic, persistence, REST controllers, external API integration, and frontend presentation.
10. Plan a framework-independent Java demonstration package using actual domain classes through runnable console examples. Implement it only in an approved Java phase; reuse business rules without requiring Spring Boot, a database, or provider credentials.
11. Maintain `documentation/academic/` with `OOP_CONCEPT_MAPPING.md`, `JAVA_CLASS_EXPLANATION.md`, `UML_CLASS_DIAGRAM.md`, `BUSINESS_LOGIC_EXPLANATION.md`, `VIVA_QUESTIONS_AND_ANSWERS.md`, and `PRESENTATION_GUIDE.md`.
12. For every implemented OOP concept document: concept name; Java source file path; class and method names; how implemented; why used; real-world business purpose; simple viva explanation; possible viva questions and answers. Include actual demonstration/test evidence and honest status labels.
13. Update academic documentation alongside Java implementation in every development phase. Review accuracy at every phase gate, including phases with no Java changes.
14. The frontend may use modern libraries, advanced components, charts, animations, and professional UI techniques. It must never replace or duplicate authoritative Java business logic.
15. The final project must allow students to explain the complete core Java implementation confidently during their university presentation and viva. Validate source traceability, explanations, and runnable examples before academic sign-off.
16. The official university OOP syllabus topics and CLOs have been supplied. Keep official topics distinct from related and supplementary concepts, and map them to actual Java implementations before final academic validation; do not claim implemented compliance from plans alone. Confirm optional Java Swing necessity before implementing it; React remains the primary frontend.

## Phase 02 design baseline for later implementation

- Initial context: Bangladesh, BDT, Asia/Dhaka. Domain calculations use BigDecimal; persistence uses INTEGER paisa (scale2), rate micro-BDT (scale6), and grams (kg scale3). Use exact checked conversions; never SQLite REAL for money.
- Use the documented single-role user hierarchy and behaviorally distinct storage subclasses. Role capability methods do not replace owner/facility authorization. One request/deposit/batch has one owner/product/unit and an immutable lifetime rate snapshot.
- Follow `documentation/BUSINESS_WORKFLOWS.md` for elapsed-time DAILY/MONTHLY_30_DAY billing, partial withdrawals, cost attribution, direct-sale intents and release-linked sales. New rate rows affect new deposits only.
- Use parameterized JDBC adapters, connection-level foreign keys, transactional cross-row checks and idempotency; local DDL checks alone do not enforce all business invariants. Treat `database/schema.sql` as a design draft, not a deployed migration.
- Plan Maven Wrapper with a pinned distribution/checksum and compiler release21; globally installed Maven is not required. Keep Java 25 installed/global settings unchanged, and verify runtime compatibility on Java 21 later.
- Framework-independent demos must cover official Java topics using actual domain classes. No Java, frontend, external AI call, or production record is authorized during Phase 02. Academic readability/security requirements remain mandatory in every later phase.

## Phase 03 implementation baseline

- The user explicitly chose `backend-java/`. Use its Maven Wrapper 3.3.4/Maven 3.9.11, release21 compilation, UTF-8 and JUnit 5.12.2. Run `scripts/Test-JavaCore.ps1`; caches/temp files stay in the project and process environment changes are restored. No global Maven or Java setting change is authorized.
- Required source is traditional explicit Java: private important fields, validated constructors, necessary getters/controlled setters, simple loops, extends/implements/@Override, meaningful this/super, specific exceptions and short English concept-purpose comments. No Lombok/reflection/stream-heavy or framework-heavy core.
- Storage conditions/shelf life are configurable; crop-specific safety defaults are unverified. Synthetic demo fixtures must remain clearly labeled. Frozen/chilled mode sign checks classify equipment only; they are not agricultural safety guidance.
- Preserve canonical local InventoryService operations, owner associations, lifetime rates, old-quantity billing before release, exclusive invoice items and release-bounded sales. Stage validation/calculation before mutation. Local object registries are not durable idempotency, authentication or cross-process database transactions.
- No production REST/auth/JWT/sessions/JDBC/SQLite persistence, React, live market collection, production forecasting, external provider adapter, Swing or deployment is authorized in Phase 03. Local CSV/synthetic-scenario/unavailable-AI implementations must never impersonate real predictions or AI advice.
- Keep actual academic source paths/excerpts/tests and UML current. All 25 explicit lecture topics require real evidence; final course validation remains incomplete while the separate Java GUI objective/rubric decision is outstanding. Distinguish Java 21 bytecode/API targeting from actual Java 21 runtime execution.

## Phase04 implementation and acceptance baseline

- Phase04 is approved and verified by user-executed results; Phases05/06 are authorized; Phase07 is not. Preserve original80 source/test files in scripts/phase03-source-sha256.json and all38 academic evidence records. All16 academic rules apply permanently.
- Account integration stays in application/account, repository, infrastructure/persistence, security, api and config. Domain/service/local/util/demo remain independent of Spring/JDBC.
- Preserve pinned Boot4.1.3, SQLite JDBC3.55.0.0, Bouncy Castle1.87, release21 and JUnit5.12.2. No global tooling/security changes.
- Sessions, Argon2id, CSRF, exact CORS, DTO allowlists, fresh active/revision checks, safe errors, immutable transactional audits and nonsecret receipts are mandatory. Password/status updates revoke old sessions via authentication_version.
- Migrations initialize only Phase04 tables; never adopt/overwrite an unversioned DB or run the full design schema on startup. Development scripts use ignored local data exclusively.
- The earlier SQLite native blocker was resolved in the normal user environment: user-executed121 tests and startup/auth smoke passed on2026-12-10. Preserve diagnostics as history and never change Windows security policies. Phase05 still requires its own full regression, migration and API verification before completion.

## Phase05 verified baseline and next gate

- Phase05 is implemented and verified; the subsequent Phase06 request supplied approval. Stop after Phase06 and obtain approval before Phase07. Preserve all121 existing tests/helper sources, original80 hashes,38 numbered evidence records and25 official topic mappings.
- Use CatalogService/CatalogRepository/JdbcCatalogRepository and constructor-based StorageUnitFactory. Keep original domain/service/local/util/demo packages unchanged and framework-independent.
- Administrator owns catalog/facility/unit/assignment management; active assigned warehouse managers own rate creation. Enforce current role/assignment inside transactions; no automatic admin billing authority. Preserve Phase04 security.
- Applied V001/V002 are immutable; V003 initializes only Phase05 subset. Server selects CURRENT_VERSION3; legacy two-argument runner intentionally targets2. Never apply the entire design draft over an application DB.
- Configuration creates no inventory. Compatibility/capacity/operational state are distinct; immutable rates are append-only, no backdating. Freeze referenced product/environmental definitions and reject stock-history unit moves.
- Run the full174-test clean build, core-only demos, academic verifier and isolated Phase04/05 smokes. Keep runtime data/secrets/cache/logs ignored; no global security changes or automatic Git checkpoint.

## Phase06 verified baseline and next gate

- Phase06 is implemented and verified. Phase07 is not authorized. Preserve original174 test/helper source files, original80 hashes,38 evidence records and25 lecture-topic mappings.
- Use IntakeService/InventoryRepository/JdbcInventoryRepository; reuse actual StorageRequest, StockDeposit, InventoryService.deposit and StorageBatch. Keep original domain/service/local/util/demo source unchanged and framework-independent.
- Requests/approvals reserve no capacity. Inspect before approval; receiving confirmation may follow approval. Keep original requested quantity separate from latest accepted physical quantity and explicit accepted-lot cost.
- Current actor/status/warehouse assignment and customer state must be rechecked inside IMMEDIATE transactions. Historical evidence snapshots never grant current permissions. Admin has no default private-stock privilege.
- Occupancy sums persisted remaining grams. Atomic deposit writes batch/deposit/movement/transition/audit/idempotency; duplicate requests cannot create extra stock. Immutable rates/billing activation remain pinned; no invoice/withdrawal/quality workflow in this phase.
- V001-V003 are immutable. V004 deploys17 business tables plus metadata; production/dev always targets4, with legacy target3 confined to test fixtures. Full design schema remains a reference, not a reset/init script.
- Require the217-test clean build, five pure demos, academic verifier and Phase04/05/06 packaged smokes. Verification commands support PowerShell5.1; existing optional secure bootstrap helper requires7 or Java console. No security-policy changes or automatic Git checkpoint.
