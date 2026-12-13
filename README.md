# StockPilot AI

**Smart Storage and Market Prediction System** is a university Java OOP project for farmers, traders, and warehouse operators. It will track product storage, inventory movements, charges, market prices, and advisory selling recommendations.

**Phase12 partially verified (2026-12-11).** Personal Gemini configuration and encrypted persistence are implemented. All253 Java tests and3 Playwright scenarios pass; startup execution in Codex is blocked by its PowerShell policy. Detailed executed results and remaining limits are recorded in [development progress](documentation/DEVELOPMENT_PROGRESS.md). Phase13 is not started. Java21 remains the compiler/API target; tests execute on installed Microsoft OpenJDK25.

## Start locally

From the project root in PowerShell5.1 or newer:

```powershell
.\scripts\Start-StockPilot.ps1
```

The script checks Java/Node/npm and free ports, builds missing artifacts, migrates the retained development SQLite database, requests secure initial administrator setup only for a new database, and opens the application. No default password or database reset is used. Press Ctrl+C to stop its two owned processes. Use `-NoBrowser`, `-BackendPort` and `-FrontendPort` if needed. An explicit absolute `-DatabasePath` selects another database; `-StopAfterSeconds` supports bounded isolated startup checks.

In **Settings → AI Configuration**, create a key through the linked Google AI Studio page, save it and explicitly test the connection. The backend manages the model; users do not type a model name or server environment variables. Save, replacement and removal take effect without restart. Keys are write-only and encrypted with AES-GCM, bound to their owner. They never enter browser storage. A personal credential takes precedence over an explicitly enabled deployment fallback; otherwise the advisor uses labeled local rules. Recommendations cannot execute sales or withdrawals.

If PowerShell reports that scripts are disabled, preserve the policy. The Codex Windows PowerShell5.1 environment reports effective `Restricted`, so execution of the startup script there is blocked. Use an administrator-approved environment that already permits project scripts; do not use policy overrides or unblock commands. `Get-ExecutionPolicy` and `Get-ExecutionPolicy -List` are read-only diagnostics. Normal desktop policy has not been established by this sandbox result. See [Microsoft execution-policy documentation](https://learn.microsoft.com/en-us/powershell/module/microsoft.powershell.core/about/about_execution_policies?view=powershell-5.1).

The encryption master key is separate from SQLite. By default Windows stores it with owner-only permissions at `%LOCALAPPDATA%\StockPilotAI\secrets\master.key`, outside the repository. Preserve it securely with database backups. Alternatively supply a base64-encoded32-byte `STOCKPILOT_CREDENTIAL_MASTER_KEY` externally. Missing, invalid or changed keys fail closed; never delete a key to resolve an error. `.env.example` documents optional process configuration and is not auto-loaded.

## Automated system checks

```powershell
.\scripts\Test-JavaCore.ps1
cd frontend
npm ci --cache .npm-cache
$env:PLAYWRIGHT_BROWSERS_PATH = Join-Path (Get-Location) '.playwright'
npx playwright install chromium
npm run build
npm run test:e2e
```

The first command builds the packaged backend before browser tests. PowerShell scripts require an environment that already permits their execution. Browser setup creates a temporary SQLite database and synthetic accounts/market data, starts a loopback mock Gemini server plus real Java/Vite processes, and tears them down afterward. No real provider credential or market collection is used. Screenshots and logs stay in ignored `frontend/.e2e/`; credential tracing/video are disabled.


## Proposed stack

Java 21 LTS, Spring Boot, Maven, SQLite, React with TypeScript, Tailwind CSS, shadcn/ui, Lucide, Recharts, REST, JUnit 5, and Gemini through a provider-independent Java interface. Backend versions are pinned in Phase 04; frontend dependencies are pinned in the lockfile.

## Environment inspected

| Tool | Observed version/status | Implication |
| --- | --- | --- |
| Java runtime | Microsoft OpenJDK 25.0.4.1 LTS | Available; project target remains Java 21 |
| Java compiler | javac 25.0.4.1 | Java 21 JDK not found in inspected standard locations; runtime verification on Java 21 remains pending |
| Maven | Global command absent; Maven 3.9.11 via Wrapper 3.3.4 verified | Project-local wrapper/cache; no global installation required |
| Node.js | v26.13.0 | Build and browser verification use this runtime |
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

[Completion report and changed files](documentation/PHASE06_COMPLETION_REPORT.md), [PowerShell5.1 verification guide](documentation/PHASE06_MANUAL_VERIFICATION.md), and [actual Java OOP evidence](documentation/academic/INVENTORY_OOP_EVIDENCE.md). Run scripts/Test-JavaCore.ps1 -Clean, python scripts/verify_academic_docs.py and python scripts/smoke_phase06.py. Request/approval reserves no capacity; the physical transaction checks latest accepted measurement, active scope, compatibility, rate and occupancy. Stock ownership stays with the customer. This historical Phase06 report predates the implemented billing, withdrawal and quality workflows.

## Frontend and existing workflows

The React/TypeScript application lives entirely in `frontend/`. It includes customer, warehouse operations and administration workspaces, session authentication, configuration/catalogue management, storage requests/receiving/deposits, inventory and quality, billing/printable invoices/manual receipts, withdrawals/releases/sales, market imports/history, Java forecasting/projections, advisor history/context and notifications. Deep emerald branding, responsive navigation, persistent light/dark preference and English/Bangla primary navigation/workflow labels are included. Longer explanatory copy remains primarily English.

Prerequisite: Node22.12+ from the22.x line, or Node24+; build performed with installed Node26.13.0/npm11.20.0. Dependencies are pinned in package-lock.json. Java/SQLite remain authoritative and must already be initialized with the current V009 schema and accounts. If initialization or an upgrade is needed, follow the existing backend development-database procedure; never reset an existing database. The original Phase11 implementation record remains historical; Phase12 results are in development progress.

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

Backend limits remain visible: no existing-role reassignment, mark-unread notification mutation, disposal/refunds/voids, or live market feed. Warehouse catalogue visibility is not assignment membership; operational requests/inventory and actual mutations retain server scope checks. The backend has no assignment-membership listing endpoint, so catalogue counts are labeled visible facilities and are not advertised as assigned totals. Manual UUID entry remains available for references that the role cannot enumerate (for example invoice owner IDs). No unsupported actions or artificial production notifications/statistics are introduced. Phase12 checks forecasts and the mock-provider advisor; live Gemini and actual market accuracy remain unverified. Advice generation is explicit and never triggered by opening a page.


## Local administrator setup and password recovery

Local loopback `dev`/`demo` profiles accept new passwords of6–128 characters; production/default profiles require12–128. Production takes precedence if profiles are mixed. Login checks existing password hashes without enforcing the new-password minimum. React obtains the current policy from Java for registration, user creation and password changes.

Startup now checks for an administrator even when the SQLite file already exists. If initial bootstrap failed, run `scripts/Start-StockPilot.ps1` again and complete setup with your chosen email (for this project, `admin@stockpilot.demo`). Invalid input can be corrected in the same setup process. No default password is supplied.

To reset an **existing** administrator, stop StockPilot AI with Ctrl+C, then run from the project root in an already approved PowerShell5.1+ environment:

```powershell
.\scripts\Reset-AdminPassword.ps1
.\scripts\Start-StockPilot.ps1
```

The recovery script asks for the email and a hidden, confirmed new password. It uses the existing Argon2id encoder, updates only that administrator's password/session revision and appends an audit event. Old sessions are revoked; status and other records stay unchanged. Missing or non-administrator accounts are refused. Authorized local access to the computer and development database is required; there is no public recovery endpoint. An explicit absolute `-DatabasePath` can select an existing local database. Passwords travel only through stdin, never arguments, environment variables or logs. Recovery does not create, reset or migrate the database and never changes Windows policies.


## Quick Start — University Demo

```powershell
.\scripts\Start-StockPilotDemo.ps1
```

Use Quick Demo Access on the login page, or sign in normally. Demo-only password: **`Demo@123`**.

| Account | Email |
| --- | --- |
| Administrator | `admin@stockpilot.demo` |
| Warehouse Manager | `manager@stockpilot.demo` |
| Warehouse Staff | `staff@stockpilot.demo` |
| Farmer | `farmer@stockpilot.demo` |
| Trader | `trader@stockpilot.demo` |

The explicitly enabled loopback demo uses `database/demo/stockpilot-demo.sqlite3`; normal development data stays separate. First launch initializes synthetic Bangladesh-oriented accounts, inventory, transactions and180 days of simulated prices. Later launches preserve edits. The Demo Mode banner identifies invented data; no prices are verified real-world observations. Only this guarded environment allows simulated inventory profit/advisor scenarios. Normal environments retain actual-data requirements and reject databases carrying the demo marker, including renamed copies.

Demonstrate Farmer/Trader inventory and sales dashboards → market history/Java forecasts → AI Advisor (demo context is preselected) → Staff receiving/deposits/quality → Manager approvals/billing/payments → Administrator catalog/accounts. Operations persist through the actual Java REST API. Choose explicit costs, including zero, when generating advice. Local rules work offline. For Gemini, save and explicitly test your personal key under Settings → AI Configuration; initialization makes no provider calls and seeds no real keys.

For a fresh date-relative dataset, stop the demo app with Ctrl+C and run:

```powershell
.\scripts\Reset-DemoData.ps1
.\scripts\Start-StockPilotDemo.ps1
```

Reset requires typing `RESET`, refuses active-backend/unsafe-path targets, builds a replacement first, and retains the previous demo SQLite file as an ignored recovery copy (including its encrypted personal settings). Active demo edits and personal AI settings are removed; external encryption keys and other databases remain untouched. A stale-date banner recommends explicit reset; startup never silently refreshes or resets data. Ports and `-NoBrowser` are optional startup parameters. No global Maven or security-policy change is required; scripts need an already approved PowerShell5.1+ environment. Codex script execution was blocked by its existing policy; Java/HTTP/browser checks ran successfully without changing it.

Focused checks: `frontend` → `npm run test:demo`; Java tests `DemoEnvironmentTest`, `MarketAlgorithmsTest`, `MarketAdvisorSystemTest`. These use isolated test databases.


## V3 — owned storage, care and business results

Start the retained development database with `.\scripts\Start-StockPilot.ps1`, or the isolated university demo with `.\scripts\Start-StockPilotDemo.ps1` from the project directory. Both apply incremental migrations through V011; neither recreates existing data.

- **Farmer/trader:** Add Products → choose personal storage, an authorized own commercial unit, or a registered third-party warehouse. Personal registration is immediate. Third-party requests retain inspection, approval, receiving, billing and release-linked sales. My Products includes directly managed stock and registered warehouse stock.
- **Owned product:** open Care, markets & selling for condition history, optional care refresh, Java price/profit comparisons, market comparison, expenses and partial/full direct sales. Unknown costs remain unknown. New product expenses apply to remaining stock; earlier sale results are retained. Cost completeness requires explicit confirmation.
- **Warehouse owner:** an administrator explicitly assigns ownership to an active, already assigned warehouse manager under More & Settings → Warehouse Business. This capability uses the existing manager account; managers/staff do not automatically become owners. My Product Business and Warehouse Business separate trading results from storage receipts and paid operating expenses. Owners manage active units; administrators retain deactivation. Referenced environment definitions stay immutable.
- **Care:** save a personal key in AI Settings, then explicitly request guidance or opt in during registration. Registration succeeds independently of provider availability. Previous guides remain accessible. Suggestions are conditional, unverified and never a food-safety certificate. No validated local agricultural rule set is configured. AI does not change inventory or financial records.
- **Money:** BDT/paisa and kg/grams remain authoritative in Java. Product profit uses recorded attributable costs. Warehouse cash result is received storage payments minus recorded paid operating expenses; it is not certified complete business profit. Customer sales never become warehouse revenue.
- **Alerts:** Check for updates performs a bounded on-demand evaluation (up to 100 owned batches and 100 markets). No monitoring runs while the local application is stopped.

Fresh demo initialization/protected reset adds farmer home storage, trader storage, manager-owned commercial stock, sales, condition history, a paid warehouse expense and a second simulated rice market. The five existing demo accounts/password convention are unchanged; `manager@stockpilot.demo` also has explicit ownership in a fresh V3 fixture. No real API credentials are seeded. Existing populated demo records are preserved; use the existing protected reset only if you deliberately want new synthetic fixtures. Alternatively, assign ownership explicitly and add records normally.

Focused checks: `frontend` → `npm run test:v3` (isolated fixture and clearly labeled loopback provider stub); backend → `OwnedStorageV3Test`. No live Gemini call is needed for automated verification. Agricultural accuracy, real market freshness and complete expense capture are not guaranteed by software tests.


### Standalone Android demonstration

Android project: [`mobile-android/`](mobile-android/README.md). Build with `.\scripts\Build-AndroidAPK.ps1` (PowerShell 5.1+); APK: `mobile-android/artifacts/StockPilot-AI-v0.13.4-demo.apk`. Android 13+; native Java/SQLite workflows run without the desktop backend. Use Quick Demo Access; personal Gemini is optional. See the mobile README for installation, local reset and device acceptance limitations.

UI/UX V4 shares product cards, guided sale review, market price lists, product-specific advice and My Accounts between web and Android. Java calculates financial previews; existing transaction services remain authoritative. Android version code 1302 retains the application ID, signing key and database schema; the earlier APK is retained.


### V5 market intelligence

Quick Demo Access now includes **Market Representative** (`market@stockpilot.demo`, existing demo-only password `Demo@123`), initially assigned to Kawran Bazar and Shyambazar. Administrators manage accounts, assignments and reported-price reviews through Market Management. Representatives can save drafts, publish partial bulk entries and request reviewed corrections. Bilingual Catalog maintains persisted English/Bangla names without replacing IDs.

Explicit demo startup adds missing data safely: 24 markets (16 public market names plus 8 retained generic demo markets), 30 products and 180 daily wholesale/retail windows. Generated prices remain SIMULATED; reports entered in a demo remain demo samples even after review. Source selection never silently combines generated and reported histories. Web and Android databases remain independent; there is no synchronization. Start with the existing scripts; **no reset is required**. See [API policy](documentation/API_DESIGN.md) and [schema/name references](documentation/DATABASE_DESIGN.md).

V6 market management: `market@stockpilot.demo` is the Market Administrator (credentials retained). Manage representatives and market assignments from that workspace. Existing demo databases receive a one-time, backed-up cleanup of identifiable seed activity; ambiguous, modified or user-linked activity is retained. New demo databases create accounts/catalogs/history only. Recovery copies are in `database/demo/recovery/` (web) and the Android app-private `files/recovery/` directory. Never reset a database to apply this upgrade.
