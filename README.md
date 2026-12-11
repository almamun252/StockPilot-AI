# StockPilot AI

**Smart Storage and Market Prediction System** is a university Java OOP project for farmers, traders, and warehouse operators. It will track product storage, inventory movements, charges, market prices, and advisory selling recommendations.

**Phase06 complete and verified (2026-12-11):** customer requests, intake/receiving, atomic deposits, scoped batch inventory and movement history;217 passing tests and Phase04/05/06 packaged smokes PASS. Original174 tests and74 pure core files are preserved. Phase07 is not started and requires approval. Java21 runtime and visual UML remain unverified.

## Proposed stack

Java 21 LTS, Spring Boot, Maven, SQLite, React with TypeScript, Tailwind CSS, shadcn/ui, Lucide, Recharts, REST, JUnit 5, and Gemini through a provider-independent Java interface. Backend versions are pinned in Phase 04; frontend dependency selection remains later work.

## Environment inspected

| Tool | Observed version/status | Implication |
| --- | --- | --- |
| Java runtime | Microsoft OpenJDK 25.0.4.1 LTS | Available; project target remains Java 21 |
| Java compiler | javac 25.0.4.1 | Java 21 JDK not found in inspected standard locations; runtime verification on Java 21 remains pending |
| Maven | Global command absent; Maven 3.9.11 via Wrapper 3.3.4 verified | Project-local wrapper/cache; no global installation required |
| Node.js | v26.13.0 | Available; frontend dependency engine compatibility remains to be verified |
| npm | 11.20.0 | Available and executable in PowerShell |
| Git | Existing main checkpoint a0a0873 | v0.4.0/v0.5.0 preserved; no new commit/tag/push |

`JAVA_HOME` points to `C:\Program Files\Microsoft\jdk-25.0.4.101-hotspot`. See [progress](documentation/DEVELOPMENT_PROGRESS.md) for inspection limits and [architecture decisions](documentation/ARCHITECTURE_DECISIONS.md) for compatibility sources.

## Repository structure

```text
Project/
|-- AGENTS.md
|-- README.md
|-- .gitignore
|-- .env.example
|-- backend/
|   `-- src/
|       |-- main/
|       |   |-- java/
|       |   `-- resources/
|       `-- test/java/
|-- backend-java/
|   |-- pom.xml
|   |-- mvnw / mvnw.cmd
|   |-- .mvn/wrapper/maven-wrapper.properties
|   |-- src/main/java/bd/edu/diu/stockpilot/
|   |-- src/main/resources/demo-market-prices.csv
|   `-- src/test/java/bd/edu/diu/stockpilot/
|-- frontend/
|   `-- src/
|-- database/
|   |-- schema.sql
|   `-- migrations/
|-- datasets/
|   |-- actual/
|   |-- historical/
|   |-- simulated/
|   `-- forecasts/
|-- documentation/
|   |-- PROJECT_OVERVIEW.md
|   |-- REQUIREMENTS.md
|   |-- DEVELOPMENT_ROADMAP.md
|   |-- OOP_CONCEPT_MAPPING.md
|   |-- DEVELOPMENT_PROGRESS.md
|   |-- ARCHITECTURE_DECISIONS.md
|   |-- OFFICIAL_COURSE_SYLLABUS.md
|   |-- SYSTEM_ARCHITECTURE.md
|   |-- DATABASE_DESIGN.md
|   |-- ER_DIAGRAM.md
|   |-- API_DESIGN.md
|   |-- BUSINESS_WORKFLOWS.md
|   |-- SECURITY_DESIGN.md
|   |-- AI_ARCHITECTURE.md
|   |-- PHASE02_VERIFICATION.md
|   `-- academic/
|       |-- OOP_CONCEPT_MAPPING.md
|       |-- JAVA_CLASS_EXPLANATION.md
|       |-- UML_CLASS_DIAGRAM.md
|       |-- BUSINESS_LOGIC_EXPLANATION.md
|       |-- VIVA_QUESTIONS_AND_ANSWERS.md
|       `-- PRESENTATION_GUIDE.md
`-- scripts/
    |-- verify_phase02.py
    |-- Test-JavaCore.ps1
    `-- verify_academic_docs.py
```

Empty directories have `.gitkeep` placeholders. `database/` will hold persistence assets and migrations; local database files will be ignored. `datasets/` separates market data provenance and purpose; no datasets are supplied. `scripts/` is reserved for development utilities.

`backend-java/` is the active module explicitly requested for Phase 03. The empty `backend/` scaffold is retained as historical structure. The module's resource CSV is a small, clearly labeled synthetic classroom fixture, not a licensed actual market dataset.

Phase 02 design entry points: [system architecture](documentation/SYSTEM_ARCHITECTURE.md), [database dictionary](documentation/DATABASE_DESIGN.md), [ER diagrams](documentation/ER_DIAGRAM.md), [REST contracts](documentation/API_DESIGN.md), [business workflows and billing](documentation/BUSINESS_WORKFLOWS.md), [security](documentation/SECURITY_DESIGN.md), [AI/forecasting](documentation/AI_ARCHITECTURE.md), and [supplied official course syllabus/CLOs](documentation/OFFICIAL_COURSE_SYLLABUS.md).

Initial context is Bangladesh, BDT and Asia/Dhaka. The design separates product and warehouse ownership, stores exact money/quantities, retains rate snapshots, and links every sale to a physical release so withdrawn stock is not deducted twice. See [SQL verification](documentation/PHASE02_VERIFICATION.md) for actual checks and their limits.

## Documentation

- [Project overview](documentation/PROJECT_OVERVIEW.md): users, ownership boundaries, workflows, and goals.
- [Requirements](documentation/REQUIREMENTS.md): functional modules, integrity constraints, AI boundaries, and pending requirements.
- [Development roadmap](documentation/DEVELOPMENT_ROADMAP.md): all thirteen phases and approval gates.
- [OOP concept mapping](documentation/academic/OOP_CONCEPT_MAPPING.md): actual source excerpts, methods, tests, rationale and viva answers for38 concepts; the original path remains a navigation entry.
- [Development progress](documentation/DEVELOPMENT_PROGRESS.md): environment evidence, Phase 01 checklist, verification, and blockers for later phases.
- [Architecture decisions](documentation/ARCHITECTURE_DECISIONS.md): proposed boundaries, compatibility findings, risks, and unresolved decisions.

## Permanent academic Java standards

Every subsequent phase follows the mandatory academic rules in [AGENTS.md](AGENTS.md): readable beginner-to-intermediate Java, descriptive names, explicit meaningful OOP, short English concept-purpose comments, and framework-independent core logic. Avoid Lombok, unnecessary reflection, excessive core annotations, and complicated patterns that hide the implementation. Professional frontend techniques remain allowed; authoritative business logic remains in Java.

Maintain [class explanations](documentation/academic/JAVA_CLASS_EXPLANATION.md), [actual UML](documentation/academic/UML_CLASS_DIAGRAM.md), [business explanations](documentation/academic/BUSINESS_LOGIC_EXPLANATION.md), [viva preparation](documentation/academic/VIVA_QUESTIONS_AND_ANSWERS.md), and the [presentation guide](documentation/academic/PRESENTATION_GUIDE.md) alongside source in every phase. They now describe tested Phase 03 code. Start with the short [Java walkthrough](documentation/academic/JAVA_WALKTHROUGH.md).

Framework-independent console examples now use actual domain classes without Spring, a database or credentials. All 25 explicit DIU CSE221 Fall2026 lecture topics have source/test evidence; complete course-objective/final academic validation is not claimed because Java GUI necessity/rubric sign-off remains outstanding. Swing is deferred; React stays primary.

## Setup status and next steps

From the project root in Windows PowerShell:

```powershell
.\scripts\Test-JavaCore.ps1 -Clean
python scripts/verify_academic_docs.py
```

The first command runs the pinned Maven Wrapper build/tests and every console scenario. The second checks links, real excerpts, passed-test references, UML members/relationships and release21 bytecode. See [Java module commands](backend-java/README.md) for individual/interactive examples. Tests/demos run on Java 25; Java 21 runtime execution remains unverified. The separately compiled pure core depends only on `java.base`; the full module also includes Spring/JDBC integration.

`.env.example` documents the Phase04 backend environment names and future provider placeholders. The pure core consumes no secrets. Spring Boot does not automatically load a root `.env` file.

Design verification command: `python scripts/verify_phase02.py` (Python stdlib only). It validates the SQL draft using automatically removed synthetic temporary data; `--write-docs` regenerates the database dictionary and SQL verification report. It does not run application tests or initialize a production database.

Phase 04 was explicitly authorized. Phase04 user verification is accepted and Phase05 now verified; Phase06 is explicitly authorized and verified; request approval before Phase07. Preserve Java25/global settings; Java21 execution and GUI/rubric confirmation remain pending.

## Phase05 management

[Completion report and exact changed files](documentation/PHASE05_COMPLETION_REPORT.md), [normal PowerShell commands](documentation/PHASE05_MANUAL_VERIFICATION.md), and [actual OOP evidence](documentation/academic/CATALOG_AND_FACILITY_OOP.md). Keep the official-topic/GUI distinction in academic documents; all25 explicit lecture mappings remain intact. The catalog creates no inventory. Administrator manages definitions/infrastructure; assigned managers create immutable effective-dated rates.

Run the full suite with scripts/Test-JavaCore.ps1 -Clean, academic verification with python scripts/verify_academic_docs.py, and controlled management smoke with python scripts/smoke_phase05.py. Startup scripts continue using only ignored development/test databases.

## Phase06 inventory

[Completion report and changed files](documentation/PHASE06_COMPLETION_REPORT.md), [PowerShell5.1 verification guide](documentation/PHASE06_MANUAL_VERIFICATION.md), and [actual Java OOP evidence](documentation/academic/INVENTORY_OOP_EVIDENCE.md). Run scripts/Test-JavaCore.ps1 -Clean, python scripts/verify_academic_docs.py and python scripts/smoke_phase06.py. Request/approval reserves no capacity; the physical transaction checks latest accepted measurement, active scope, compatibility, rate and occupancy. Stock ownership stays with the customer. Billing/withdrawals/quality monitoring remain later phases.

## Phase11 frontend - implemented, full verification deferred to Phase12

The React/TypeScript application lives entirely in `frontend/`. It includes customer, warehouse operations and administration workspaces, session authentication, configuration/catalogue management, storage requests/receiving/deposits, inventory and quality, billing/printable invoices/manual receipts, withdrawals/releases/sales, market imports/history, Java forecasting/projections, advisor history/context and notifications. Deep emerald branding, responsive navigation, persistent light/dark preference and English/Bangla primary navigation/workflow labels are included. Longer explanatory copy remains primarily English.

Prerequisite: Node22.12+ from the22.x line, or Node24+; build performed with installed Node26.13.0/npm11.20.0. Dependencies are pinned in package-lock.json. Java/SQLite remain authoritative and must already be initialized with the current V008 schema and accounts. If initialization or an upgrade is needed, follow the existing backend development-database procedure; never reset an existing database. No backend, database, browser or Gemini verification was run in this phase.

Start the existing backend from the project root (normal PowerShell, process-local origin configuration):

```powershell
Set-Location -LiteralPath 'D:\Academic curriculum\5th semester\OOP\Project'
$env:STOCKPILOT_ALLOWED_ORIGINS = 'http://127.0.0.1:5173'
.\scripts\Run-Backend.ps1
```

In a second terminal:

```powershell
Set-Location -LiteralPath 'D:\Academic curriculum\5th semester\OOP\Project\frontend'
npm ci --cache .npm-cache
npm run dev
```

Open `http://127.0.0.1:5173`. The exact allowed origin matters; `localhost` is a different origin. Backend startup uses the existing loopback dev profile and secure-session development rules; no global security setting is changed. The Vite proxy forwards `/api` to `http://127.0.0.1:8080`. For a different development backend, set `STOCKPILOT_DEV_PROXY_TARGET`. Public browser configuration `VITE_API_BASE_URL` defaults to `/api/v1`; the optional [frontend example](frontend/.env.example) documents these two values. Root `.env` is not automatically loaded. Never put provider keys or secrets in Vite-prefixed variables or frontend files.

Essential production bundle command (already passed during implementation):

```powershell
npm run build
```

The result is `frontend/dist/` (ignored). It is not automatically embedded in Spring Boot. A future host must serve SPA history fallback and route `/api` appropriately; deployment is outside Phase11. Cross-origin setups need an exact backend CORS allowlist and compatible cookie origin/site/HTTPS configuration. CSRF tokens stay in memory; authentication uses backend cookies, not localStorage or a frontend JWT authority. Only theme/language preferences are persisted in browser storage.

Lists preserve server pagination; column sorting affects the displayed page. Monetary/quantity mutations use decimal strings. Recharts converts values only for plotting; no forecast, authorization, billing, inventory or profit rule is reimplemented in JavaScript. Missing values remain unavailable, and quality charts explicitly identify their sampled scope. Confirmed mutations invalidate queries; unknown submission outcomes preserve the same in-memory idempotency key for retry while that form remains mounted. After navigation/reload, inspect the record before resubmitting an unknown outcome.

Backend limits remain visible: no existing-role reassignment, mark-unread notification mutation, disposal/refunds/voids, or live market feed. Warehouse catalogue visibility is not assignment membership; operational requests/inventory and actual mutations retain server scope checks. The backend has no assignment-membership listing endpoint, so catalogue counts are labeled visible facilities and are not advertised as assigned totals. Manual UUID entry remains available for references that the role cannot enumerate (for example invoice owner IDs). No unsupported actions or artificial production notifications/statistics are introduced. Forecast/AI functionality remains unverified from Phases09/10; advice generation is explicit and never triggered by opening a page.
