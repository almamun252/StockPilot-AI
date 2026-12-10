# Phase 04 completion report

## Final Phase 04 acceptance - user-executed verification

**COMPLETE AND VERIFIED.** The user reports execution in their normal Windows environment on **2026-12-10**: clean Maven build and all121 tests passed, zero failures/errors/skips; all five console demonstrations passed. The local Surefire files also contain121 passing results. These are user-executed results, not an earlier Codex runtime claim.

Verified snapshot:109 production/demo Java files,74 pure core files,80 original source/test files unchanged,38 academic evidence records,25 lecture topics,57 checked UML classes and591 local documentation links. Java21 compilation/class-file major65 verified on Java25; actual Java21 runtime and visual UML rendering remain unverified.

User-executed smoke: startup/health200; Farmer registration201/PENDING; administrator login/activation200; customer login/profile200; unauthorized admin403; logout204; subsequent protected profile401; overall PASS. The previous native-loader blocker is resolved in that environment. Codex did not modify Windows security policy. The [SQLite investigation](PHASE04_SQLITE_DIAGNOSTICS.md) remains historical evidence. Phase05 is explicitly authorized by the subsequent user request; Phase06 is not.


**COMPLETE AND VERIFIED — final acceptance supplied by the user.** Prepared 2026-12-10 (Asia/Dhaka). Phases 01-03 remain approved. Phase 04 source, scripts and documentation are preserved; Phase05 was separately authorized on2026-12-11. No production database, global installation, security-policy change, commit or remote was created.

## 1. Implementation summary

Added Spring Boot foundation, account-only SQLite migrations/JDBC, REST DTO/controllers, session authentication, role/status/own-profile rules, password changes, safe errors, audit/receipts and local scripts. The existing User/Customer/Farmer/Trader/WarehouseStaff/WarehouseManager/SystemAdmin hierarchy is reused.

The 74 original Java sources and six original test files are byte-for-byte unchanged, verified against [SHA-256 baseline](../scripts/phase03-source-sha256.json). Original core behavior remains independently runnable; framework-aware account coordination is outside the pure core packages. Database-backed behavior was verified by the user; see the final acceptance record below.

## 2. Technology and dependency versions

| Component | Version / evidence |
| --- | --- |
| Java compilation/API target | 21, class-file major65 |
| Actual runtime/compiler | Microsoft JDK25.0.4.1; Java21 execution pending |
| Maven Wrapper / Maven | 3.3.4 / 3.9.11, original checksum-pinned distribution |
| Compiler / Surefire | 3.14.1 / 3.5.4 |
| Spring Boot/plugin | 4.1.3 |
| Spring Framework / Security | 7.0.11 / 7.1.3, inspected packaged libraries |
| SQLite JDBC | 3.55.0.0, official Maven artifact SHA256 matches |
| Bouncy Castle | bcprov-jdk18on1.87, Argon2 support |
| Jackson / Tomcat / Hibernate Validator | 3.1.8 / 11.0.27 / 9.1.6.Final |
| JUnit Jupiter | 5.12.2, original BOM takes precedence |
| Spring Boot testing tools | 4.1.3, TestPropertyValues, programmatic real-server startup |

[Boot requirements](https://docs.spring.io/spring-boot/4.1/system-requirements.html) support Java21 and installed25; [supported versions](https://github.com/spring-projects/spring-boot/wiki/Supported-Versions) were checked before selection. Tests intentionally use JUnit5 lifecycle rather than the Spring7 JUnit6 extension; no original test was upgraded/removed/weakened. Frontend dependencies are not installed. The dependency-free core is a subset of the module; the full regular/server JAR contains framework-dependent account classes.

## 3. Created and updated files

Exact source/test inventory is below. Updated existing files: AGENTS.md, README.md, .env.example, backend-java/pom.xml, backend-java/README.md, database/schema.sql, scripts/verify_academic_docs.py, scripts/verify_phase02.py; documentation/API_DESIGN.md, SECURITY_DESIGN.md, SYSTEM_ARCHITECTURE.md, DATABASE_DESIGN.md, REQUIREMENTS.md, ARCHITECTURE_DECISIONS.md, DEVELOPMENT_PROGRESS.md, DEVELOPMENT_ROADMAP.md and regenerated PHASE02_VERIFICATION.md; all six canonical academic documents plus JAVA_WALKTHROUGH.md.

Created account migration/config resources, 35 Java source files, five test/helper files, seven operational/diagnostic scripts, original-file hash manifest, this report, manual verification, SQLite diagnostics and academic integration supplement. No original core/test source changed. Generated JARs, Maven/native cache, ignored logs and test DBs are local artifacts, not deliverable source.

## 4. Authentication architecture

Retained approved server-side sessions. Spring DaoAuthenticationProvider checks Argon2id via a repository-backed UserDetailsService. SessionAuthenticationService records login, rotates the session ID, clears old CSRF state and explicitly saves SecurityContext. The client fetches a fresh CSRF token after login. Credentials are erased from the principal.

HttpOnly/Secure/SameSite=Lax cookies and HTTPS for account requests are defaults. Explicit dev/test HTTP is loopback-only. Default inactivity is30m. ActiveAccountFilter reloads current account state/role/revision per request; password/status changes advance authentication_version. Old sessions remain invalid even after reactivation. Failed account lookup fails closed; database unavailability returns a safe503. Sessions are process-local and lost on restart.

## 5. Implemented API endpoints

Base: /api/v1. All unsafe methods require CSRF. Endpoint behavior is implemented and covered by compiled tests; runtime acceptance passed in the user-executed Phase04 verification.

| Method/path | Access | Result |
| --- | --- | --- |
| GET /health | Public | 200 safe DB health |
| GET /auth/csrf | Public/session | 200 token/headerName |
| POST /auth/register | Public; FARMER/TRADER only | 201 safe PENDING account |
| POST /auth/login | Public | 200 safe user + rotated session |
| POST /auth/logout | CSRF | 204 session invalidated |
| GET /auth/me, /me | Active authenticated self | 200 own profile |
| POST /auth/password | Active self + current password | 204, prior sessions revoked |
| PATCH /me | Active self | 200 allowed profile fields |
| GET /users | SYSTEM_ADMIN | 200 filtered/searchable paginated list |
| GET /users/{id} | SYSTEM_ADMIN | 200 safe user |
| POST /users | SYSTEM_ADMIN | 201 ACTIVE staff/manager |
| PATCH /users/{id} | SYSTEM_ADMIN | 200 allowed profile fields |
| POST /users/{id}/status | SYSTEM_ADMIN; not self | 200 ACTIVE/SUSPENDED |

UserResponse allowlist: id,email,displayName,role,status,phone,address. Profile updates accept optional displayName/phone/address; staff contacts are unsupported. Roles, IDs, emails and protected status cannot be assigned through profile payloads. Unknown JSON fields and trailing tokens are rejected.

Lists: page0 default, size20/max100, allowlisted email or createdAt sort, optional role/status/q, private routes admin-only. Errors share code/message/fieldErrors/correlationId; safe400/401/403/404/409/413/415/428/429/503 and generic500 are implemented.

Nonsecret profile/status mutations require a bounded Idempotency-Key; same input/key avoids repeated effects and returns the current safe resource. Conflicting input returns409. Password-bearing commands are exempt to avoid storing password-derived fingerprints. Duplicate email is protected by a unique index.

## 6. User role and permission matrix

| Role/state | Own allowed profile | Admin list/get/create/status | Public role assignment |
| --- | --- | --- | --- |
| FARMER ACTIVE | Yes | No | Allowed, starts PENDING |
| TRADER ACTIVE | Yes | No | Allowed, starts PENDING |
| WAREHOUSE_STAFF ACTIVE | Name only | No | Rejected |
| WAREHOUSE_MANAGER ACTIVE | Name only | No | Rejected |
| SYSTEM_ADMIN ACTIVE | Name only | Yes; creates staff/manager only | Rejected |
| PENDING/SUSPENDED | Cannot authenticate/use protected routes | No | Admin activation required |
| Unauthenticated | No | No | Only public Farmer/Trader registration |

Own identity is taken from the principal, never request IDs. Foreign user routes require admin regardless of whether the target exists. Domain capability checks are reused inside AccountService as well as route authorization. No facility/stock management permission is implemented in this phase.

## 7. Database migrations and persistence

V001 installs only users, customer_profiles, idempotency_requests and audit_events, their relevant indexes and immutable audit triggers. V002 adds authentication_version INTEGER NOT NULL DEFAULT0 with nonnegative check. This minimal security metadata refinement is reflected in canonical schema.sql; the full31-table draft is not run at startup. schema_migrations is infrastructure metadata, not an extra business table.

The explicit runner checks ordered version/checksum metadata, refuses unknown/tampered/unversioned databases, uses a single IMMEDIATE transaction and validates foreign keys. Future changes add migrations; applied SQL is immutable. Automatic creation/migration are disabled by default; an explicit absolute path is required. Development/test enable creation only in their scoped locations. There are no seed/default users.

Every SQLite connection enables foreign keys, busy timeout5000ms, WAL and IMMEDIATE transactions. Parameterized JDBC isolates SQL. The allowlisted ORDER BY is selected by server constants; user search text remains a parameter. User/profile/audit/receipt writes share TransactionTemplate boundaries. Password updates use an expected revision check.

Python SQLite3.49.1 independently executed both SQL migration resources and confirmed all four table column definitions match the canonical schema. Existing full-draft verification passes39 checks/31 tables. These checks do not establish Java native loading, JDBC transactions or successful Java migrations; those remain acceptance requirements.

## 8. Security measures

Argon2id: random16-byte salt,32-byte output,19MiB,two iterations,one lane. Seven passing account unit tests verify hashing, real subtype restoration, protected identity, staff-profile rejection, password lengths and bounded/time-based throttling.

Default limits: login20/IP/minute; registration5/IP/hour; CSRF120/IP/minute; password changes10/account/minute. Process-local limiter caps10000 keys. Successful attempts count. JSON POST/PATCH bodies cap16KiB. Exact CORS origins only; development allows localhost/127.0.0.1 port5173, credentials with no wildcard.

No real credentials/default admin/provider secrets are included. Synthetic test passwords are explicitly test fixtures. Production bootstrap is disabled; local helper prompts securely and sends the password through stdin, never command arguments/history/environment. Second bootstrap never resets an administrator. Temporary native password buffers are cleared; Java/.NET immutable String zeroization is not claimed.

DTOs never expose hashes or principals. Unexpected API logs include type/correlation only; payload logging is disabled. Local structured startup traces are diagnostic, never API responses. Audit summaries contain fixed safe text; free-text status reasons are validated but not retained. Email duplicate409 reveals account existence; generic login errors reduce credential enumeration without claiming complete prevention.

Host Windows Code Integrity blocks the official unsigned DLL. No policy change, exclusion, relocation, alternate loader or database replacement was attempted. [Exact integrity/policy report](PHASE04_SQLITE_DIAGNOSTICS.md).

## 9. Academic OOP evidence

Original38 evidence records and all25 official topic mappings remain intact. [Integration supplement](academic/SPRING_SECURITY_INTEGRATION.md) adds exact classes/methods/source paths, purpose, test references and viva Q&A for constructor/super reuse, encapsulation, overridden capabilities, repository interface realization, dependencies and exception handling. [Class catalog](academic/JAVA_CLASS_EXPLANATION.md) inventories all109 production/demo files; [UML](academic/UML_CLASS_DIAGRAM.md) keeps domain and integration views separate.

Original74 sources compile with javac --release21 and no Spring/JDBC classpath; all five console scenarios execute. Java21 bytecode is verified; installed Java25 supplied the actual runtime. GUI objective/rubric/instructor validation remains outstanding.

## 10. Existing Phase 03 regression results

All78 original JUnit5 tests passed again after framework integration: BillingAndInvoiceTest15, DemoExecutionTest5, PortsAndFileTest11, SalesAndProfitTest12, StorageAndInventoryTest23, UserAndProductTest12. Zero failures/errors/skips. The six test files and74 production/demo source files are unchanged byte-for-byte.

StorageConsoleDemo, StoragePolymorphismDemo, BillingConsoleDemo, ForecastConsoleDemo and ExceptionAndFileDemo all ran from a separately compiled core-only classpath. Synthetic calculations/labels remain unchanged.

## 11. New unit and integration results

| Test class | Methods | Status |
| --- | --- | --- |
| AccountInfrastructureTest | 7 | Passed; no SQLite dependency |
| AccountHttpIntegrationTest | 29 | Passed, user-executed final verification |
| DatabaseInfrastructureTest | 6 | Passed, user-executed final verification |
| SessionExpiryAndAbuseTest | 1 | Passed, user-executed final verification |

The accepted Phase04 snapshot contains121 test methods:78 original plus43 new. The final user-executed clean Maven build passed all121, zero failures/errors/skips. Earlier scoped85-test runs and the original native-loader failure are historical diagnostics, superseded by the final user verification.

Database tests cover repeatability, checksums/unknown versions, preservation of unversioned user data, connection FKs, atomic user/profile/audit rollback and isolation. HTTP tests cover role/object access, pending/deactivated rejection, password/session invalidation, DTO allowlists, errors, CSRF/CORS, cookies/rotation, receipts and audits. The expiry/abuse test starts a real one-second-idle server. All passed in the final user-executed verification.

## 12. Application startup verification

**PASS, user-executed on2026-12-10.** Startup/health200, registration201/PENDING, administrator login and activation200, customer login/profile200, administrative denial403, logout204 and subsequent protected profile401. Overall smoke PASS. Original loading diagnostics remain [historical evidence](PHASE04_SQLITE_DIAGNOSTICS.md). No Windows policy change was performed by Codex.

## 13. Representative request and response examples

The following are **expected contract examples, not captured successful HTTP evidence**. Passwords/tokens are deliberately omitted. Synthetic example email: student-fixture@example.invalid.

| Step | Request summary | Expected safe result |
| --- | --- | --- |
| CSRF | GET /auth/csrf with cookie jar | 200; keep token privately |
| Register | POST /auth/register with FARMER, contact data, a privately supplied password and CSRF | 201, role FARMER/status PENDING, opaque ID |
| Admin login | POST /auth/login using bootstrapped credentials and CSRF | 200, safe SYSTEM_ADMIN user; fresh CSRF required |
| Activate | POST /users/{id}/status with ACTIVE/reason, CSRF and Idempotency-Key | 200 ACTIVE |
| Customer login/profile | POST /auth/login then GET /me | 200, same ID, no password/hash |
| Admin denial | Customer GET /users/{id} | 403 safe error |
| Logout | POST /auth/logout with CSRF, then GET /me | 204, then401 |

The isolated smoke script generates secrets in memory and reports only status assertions; use it to supply real evidence without copying sensitive headers.

## 14. Commands to run

Follow [exact normal PowerShell7 sequencing](PHASE04_MANUAL_VERIFICATION.md). From the project root:

~~~powershell
.\scripts\Inspect-SQLitePolicy.ps1
.\scripts\Test-JavaCore.ps1 -Clean
python .\scripts\verify_academic_docs.py
.\scripts\Run-CoreDemos.ps1
python .\scripts\smoke_phase04.py
.\scripts\Initialize-DevelopmentDatabase.ps1
.\scripts\Bootstrap-DevelopmentAdmin.ps1
.\scripts\Run-Backend.ps1 -Port 8080
~~~

Run initialization/bootstrap/server only after successful verification. Complete suite uses project-local Maven/temp, then demos. Development scripts build current server with -DskipTests because the separate full-suite step owns acceptance. Local DB is database/development/accounts.sqlite3; smoke/tests use unique ignored target directories. Bootstrap is interactive, no production credentials in commands.

The static-only verifier is a diagnostic option; accepted Phase04 evidence used the full verifier. The default verifier still rejects missing/failing required tests.

## 15. Known limitations and deferred features

- Historical native-loader failure is resolved in the user-tested environment. Preserve Windows policies; investigate any future recurrence without bypassing them.
- Java21 runtime execution is not verified; compilation/API/major65 targeting is verified using Java25.
- Single-instance memory sessions and process-local abuse limits; no persistent/distributed limiting, MFA, email verification, password recovery or production deployment/TLS configuration.
- SQLite encrypted-at-rest setup, backups/restores and retention operations need production design later; no production database was created.
- Generic audits omit user-entered status reason. Login logs/audits record successes, not a complete security monitoring system.
- Additional administrator creation/role changes are intentionally unsupported. Domain core status capabilities do not substitute for future warehouse assignment/owner authorization.
- No product/warehouse, deposit/inventory, billing/withdrawal/sales, market/forecast/AI APIs, React, Swing or deployment work was started. Original local business demos remain available.
- Mermaid source and source relationships are checked; visual rendering/instructor sign-off is not claimed.

## 16. Recommended Phase 05 plan (not started)

First obtain approved-runtime results, resolve actual test/startup failures and complete Phase04 acceptance. Then request explicit Phase05 approval. Recommended scope: product/category and warehouse/storage-unit definitions, operational assignments, immutable rate configuration, capacity/ownership authorization, migrations and transaction/permission tests. Reuse existing domain rules; update academic evidence concurrently. Do not start deposits, billing, sales or forecasting as part of that recommendation.

## Exact Phase 04 source and file inventory

- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/ApiExceptionHandler.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/ApiExceptionHandler.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/AuthController.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/AuthController.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/HealthController.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/HealthController.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/UserController.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/UserController.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/ApiError.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/ApiError.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/CreateUserRequest.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/CreateUserRequest.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/LoginRequest.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/LoginRequest.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/PasswordChangeRequest.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/PasswordChangeRequest.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/ProfileUpdateRequest.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/ProfileUpdateRequest.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/RegistrationRequest.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/RegistrationRequest.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/StatusChangeRequest.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/StatusChangeRequest.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/UserResponse.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/UserResponse.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/UsersPageResponse.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/UsersPageResponse.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/AccountException.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/AccountException.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/AccountService.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/AccountService.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/MutationReceipt.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/MutationReceipt.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/StoredAccount.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/StoredAccount.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/UserFactory.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/UserFactory.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/UserPage.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/UserPage.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/bootstrap/AdministratorBootstrap.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/bootstrap/AdministratorBootstrap.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/config/AccountConfiguration.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/config/AccountConfiguration.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/config/DatabaseConfiguration.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/config/DatabaseConfiguration.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/config/WebSecurityConfiguration.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/config/WebSecurityConfiguration.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/JdbcUserRepository.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/JdbcUserRepository.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/SchemaMigrationRunner.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/SchemaMigrationRunner.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/repository/UserRepository.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/repository/UserRepository.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/security/AccountPrincipal.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/security/AccountPrincipal.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/security/ActiveAccountFilter.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/security/ActiveAccountFilter.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/security/AuthThrottle.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/security/AuthThrottle.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/security/ErrorResponder.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/security/ErrorResponder.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/security/JdbcAccountDetailsService.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/security/JdbcAccountDetailsService.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/security/RequestBoundaryFilter.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/security/RequestBoundaryFilter.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/security/SessionAuthenticationService.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/security/SessionAuthenticationService.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/security/SessionEnder.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/security/SessionEnder.java)
- [backend-java/src/main/java/bd/edu/diu/stockpilot/StockPilotApplication.java](../backend-java/src/main/java/bd/edu/diu/stockpilot/StockPilotApplication.java)
- [backend-java/src/main/resources/application-dev.properties](../backend-java/src/main/resources/application-dev.properties)
- [backend-java/src/main/resources/application.properties](../backend-java/src/main/resources/application.properties)
- [backend-java/src/main/resources/db/migration/V001__accounts.sql](../backend-java/src/main/resources/db/migration/V001__accounts.sql)
- [backend-java/src/main/resources/db/migration/V002__session_revision.sql](../backend-java/src/main/resources/db/migration/V002__session_revision.sql)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/integration/AccountHttpIntegrationTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/integration/AccountHttpIntegrationTest.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/integration/AccountInfrastructureTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/integration/AccountInfrastructureTest.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/integration/DatabaseInfrastructureTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/integration/DatabaseInfrastructureTest.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/integration/HttpTestServer.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/integration/HttpTestServer.java)
- [backend-java/src/test/java/bd/edu/diu/stockpilot/integration/SessionExpiryAndAbuseTest.java](../backend-java/src/test/java/bd/edu/diu/stockpilot/integration/SessionExpiryAndAbuseTest.java)
- [backend-java/src/test/resources/application-test.properties](../backend-java/src/test/resources/application-test.properties)
- [scripts/Backend-Common.ps1](../scripts/Backend-Common.ps1)
- [scripts/Run-Backend.ps1](../scripts/Run-Backend.ps1)
- [scripts/Initialize-DevelopmentDatabase.ps1](../scripts/Initialize-DevelopmentDatabase.ps1)
- [scripts/Bootstrap-DevelopmentAdmin.ps1](../scripts/Bootstrap-DevelopmentAdmin.ps1)
- [scripts/Run-CoreDemos.ps1](../scripts/Run-CoreDemos.ps1)
- [scripts/smoke_phase04.py](../scripts/smoke_phase04.py)
- [scripts/Inspect-SQLitePolicy.ps1](../scripts/Inspect-SQLitePolicy.ps1)
- [scripts/phase03-source-sha256.json](../scripts/phase03-source-sha256.json)
- [documentation/PHASE04_COMPLETION_REPORT.md](PHASE04_COMPLETION_REPORT.md)
- [documentation/PHASE04_MANUAL_VERIFICATION.md](PHASE04_MANUAL_VERIFICATION.md)
- [documentation/PHASE04_SQLITE_DIAGNOSTICS.md](PHASE04_SQLITE_DIAGNOSTICS.md)
- [documentation/academic/SPRING_SECURITY_INTEGRATION.md](academic/SPRING_SECURITY_INTEGRATION.md)

## Historical independent verification before user acceptance

Final scoped Maven verify on 2026-12-10 at21:53 Asia/Dhaka:85 passed, zero failures/errors/skips; current server artifact rebuilt. This command intentionally selected the original six test classes plus AccountInfrastructureTest; it does not replace the pending full clean suite. PowerShell parser checked every project script; Python smoke syntax passed. Static academic checks passed31 Markdown files/591 local links,38 records,25 lecture topics,57 UML definitions,109 source files and all80 original hashes. Default full acceptance remains false and requires all121 methods. Git-visible inventory excludes local databases, binaries, native/Maven caches, logs and private .env; provider placeholders are empty. Synthetic credentials appear only in tests/smoke fixtures, not production seed/configuration. No secrets or runtime artifacts were added to Git.

## Exact updated existing file inventory

- [AGENTS.md](../AGENTS.md)
- [README.md](../README.md)
- [.env.example](../.env.example)
- [backend-java/pom.xml](../backend-java/pom.xml)
- [backend-java/README.md](../backend-java/README.md)
- [database/schema.sql](../database/schema.sql)
- [scripts/verify_academic_docs.py](../scripts/verify_academic_docs.py)
- [scripts/verify_phase02.py](../scripts/verify_phase02.py)
- [documentation/API_DESIGN.md](API_DESIGN.md)
- [documentation/SECURITY_DESIGN.md](SECURITY_DESIGN.md)
- [documentation/SYSTEM_ARCHITECTURE.md](SYSTEM_ARCHITECTURE.md)
- [documentation/DATABASE_DESIGN.md](DATABASE_DESIGN.md)
- [documentation/REQUIREMENTS.md](REQUIREMENTS.md)
- [documentation/ARCHITECTURE_DECISIONS.md](ARCHITECTURE_DECISIONS.md)
- [documentation/DEVELOPMENT_PROGRESS.md](DEVELOPMENT_PROGRESS.md)
- [documentation/DEVELOPMENT_ROADMAP.md](DEVELOPMENT_ROADMAP.md)
- [documentation/PHASE02_VERIFICATION.md](PHASE02_VERIFICATION.md)
- [documentation/academic/OOP_CONCEPT_MAPPING.md](academic/OOP_CONCEPT_MAPPING.md)
- [documentation/academic/JAVA_CLASS_EXPLANATION.md](academic/JAVA_CLASS_EXPLANATION.md)
- [documentation/academic/UML_CLASS_DIAGRAM.md](academic/UML_CLASS_DIAGRAM.md)
- [documentation/academic/BUSINESS_LOGIC_EXPLANATION.md](academic/BUSINESS_LOGIC_EXPLANATION.md)
- [documentation/academic/VIVA_QUESTIONS_AND_ANSWERS.md](academic/VIVA_QUESTIONS_AND_ANSWERS.md)
- [documentation/academic/PRESENTATION_GUIDE.md](academic/PRESENTATION_GUIDE.md)
- [documentation/academic/JAVA_WALKTHROUGH.md](academic/JAVA_WALKTHROUGH.md)
