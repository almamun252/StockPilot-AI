# Security design

**Phase06 complete and verified (2026-12-11):** customer requests, intake/receiving, atomic deposits, scoped batch inventory and movement history;217 passing tests and Phase04/05/06 packaged smokes PASS. Original174 tests and74 pure core files are preserved. Phase07 is not started and requires approval. Java21 runtime and visual UML remain unverified.

Status: **Phase04 account security and Phase05 configuration authorization verified**. Later business-resource rules remain designs. Security rules are backend responsibilities; Java subtype methods express capabilities, never replace resource authorization. No passwords, API keys, tokens, or real personal information are supplied with this design.

## Identity and session decisions

Use Spring Security server-side sessions for the same-origin React/REST deployment. Do not invent custom password cryptography or JWT infrastructure. Encode passwords using a maintained Argon2id password encoder, with a reviewed implementation dependency and work factors before Phase 04. [OWASP password guidance](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html) recommends adaptive hashing rather than plaintext/reversible encryption. Store only the encoded hash, never expose it in DTOs/logs. The schema's minimum hash length is a sanity check, not proof of secure hashing.

Rotate session ID at login; invalidate at logout; require active account and reload sensitive authorization state. Production cookie: Secure, HttpOnly, SameSite=Lax, scoped path; local HTTP development requires an explicitly local cookie policy. Proposed idle timeout30 minutes. Enable CSRF protection on all state-changing browser calls and use the [Spring Security SPA CSRF flow](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html), including token renewal after login/logout. Never globally disable CSRF to simplify React integration. Session signing/storage configuration and distributed deployment are implementation choices; do not put secrets in the domain schema.

Public registration accepts FARMER/TRADER only, with required subtype details at request time. Admin reviews activation. Admin creates staff/managers; initial admin is provisioned by a local one-time, noncommitted setup procedure in Phase 04. One immutable role per account in version1; changes after recorded business activity are unsupported. Basic input limits, password policy, rate-limited login/registration, generic login failures, secure recovery, TLS, and dependency checks are Phase 04 work; account recovery details remain unresolved.

## Authorization matrix

`Owner` = Farmer/Trader whose ID matches request owner through relational links. `Assigned` = active warehouse assignment. All actors must be active. Query scoping applies before pagination; individual-resource checks still apply.

| Operation | Farmer/Trader | Staff | Manager | SystemAdmin |
| --- | --- | --- | --- | --- |
| Own profile, dashboard, notifications | Own only | Own account | Own account | Own account |
| Product/category read | Yes | Yes | Yes | Yes |
| Product/category/facility administration | No | No | No | Yes |
| Account activation and assignments | No | No | No | Yes |
| Submit/cancel storage or withdrawal request | Own, valid state | No | No | No |
| Intake/quality inspections and deposit/release execution | No | Assigned | Assigned | No default access |
| Approve/reject storage or withdrawal requests | No | No | Assigned | No default access |
| Rates, invoice issue/void and receipt recording | Read own bills only | Read assigned operational bills | Assigned | Aggregated reporting only |
| Owner batch/invoice/sale reads | Own | Assigned operational subset | Assigned | Redacted platform statistics |
| Record direct sale or after-withdrawal sale | Own release; direct requires approved withdrawal | Execute physical release only | Approve withdrawal only | No |
| Import market data/run forecasts | Read labeled results | Read results | Yes | Yes |
| Request recommendation | Own batch | No | Assigned batch, minimum data only | No default access |
| Reports | Own costs/sales/profit | Assigned occupancy/operations | Assigned storage revenue/operations | Platform aggregates |

Direct-sale endpoint is called by owner to submit/confirm a sale intent referencing an approved withdrawal. An assigned staff member must confirm physical fulfillment; the transactional execution endpoint uses a staff actor with an owner-submitted sale intent in the request workflow (see API). Staff cannot invent an owner's sale decision. In the initial API, the owner submits intended sale details on an approved withdrawal; staff later executes the immutable stored intent. Database representation uses `sale_intents` defined in the schema, separate from completed sales. Every sensitive transition is audited.

Return401 for no valid session,403 for forbidden capabilities, and 404 for foreign/private resource IDs when revealing existence would leak information. Never accept owner ID, role, totals, computed charges, or remaining stock from an untrusted DTO as authority. Scope batch/release ownership via joins, not a client-provided owner claim.

## Data, API, and provider protections

- Use parameterized SQL and allowlisted sort fields. Validate quantities, scales, upper bounds, dates, statuses, and referenced identities before domain operations.
- Require idempotency keys on mutations and If-Match batch version for inventory changes. Store request hash with actor+operation+key; replay identical committed operation and reject altered payload with 409.
- Transactional checks prevent time-of-check/time-of-use errors; client validation is only usability assistance.
- Keep provider keys exclusively in backend environment/secret storage, never database rows, Git, `VITE_*`, or logs. Redact password hashes, session IDs, and provider headers. Restrict filesystem permissions on SQLite files/backups.
- Minimize personal/owner information sent to AI; use product/quantity/quality/cost/forecast facts, opaque IDs only if necessary. Structured provider output is untrusted; length limits, action allowlist, quantity checks, snapshot version checks, and UI text escaping apply.
- Market CSV input has file/row/field limits and source/provenance validation. Never evaluate CSV content or provider instructions. Avoid spreadsheet formula injection in later exports.
- Same-origin deployment preferred. During local development allow only configured React origin and credentialed CSRF-aware requests; never wildcard credentialed CORS. Public system health reveals no secrets.
- Record safe audit summaries with actor, operation, target, time, correlation ID; no credentials or raw prompts containing unnecessary personal data. Audit rows and stock movements are append-only in the draft.
- In-app notifications only initially; external messages, payment collection, retention periods, restore procedures, and deployment hardening need later explicit decisions.

## Required future security tests

Cross-owner batch/release/invoice access; staff in another warehouse; suspended-account session; privilege self-registration; role capability versus resource scope; CSRF/login/logout token refresh; invalid enum/decimal/overflow input; SQL injection attempts; concurrent double release; duplicate idempotency payload conflict; provider schema rejection and secret redaction. Account/session/CSRF/CORS and catalog/facility scope tests now pass. Stock cross-owner/concurrent-release and provider tests remain future work.

## Phase04 implemented security boundary

Session architecture is retained; Argon2id uses16-byte salts,32-byte hashes,19MiB,two iterations,one lane. Passwords require12-128 characters. No default administrator/password exists. Explicit CLI bootstrap refuses any existing admin and never resets accounts.

All unsafe requests use CSRF, including login/register/logout. Login rotates session ID and CSRF state; clients fetch a fresh token afterward. Session idle default30m. Default cookies are HttpOnly/Secure/SameSite=Lax; non-dev/test account traffic requires HTTPS. Explicit dev/test HTTP requires loopback binding. No forwarded-header trust or deployment/TLS infrastructure was added.

Each authenticated request reloads role/status/authentication_version. Password/status changes advance the revision; stale sessions stay invalid after reactivation. Only admin manages accounts; public Farmer/Trader start PENDING. DTO allowlists reject protected-field assignment. Account/profile/audit/nonsecret receipts share transactions.

Limits: login20/IP/minute, registration5/IP/hour, CSRF120/IP/minute, password10/account/minute; bounded10000-key process-local map. Attempts count successes too. JSON mutation bodies cap16KiB. Errors contain safe messages/correlation IDs; unexpected API logs contain only type/correlation. Structured local startup diagnostics may include internal startup traces, never returned by APIs.

Email duplicate409 can reveal registration existence; generic login errors do not eliminate all enumeration. Distributed limiting, persistent sessions, email verification, reset/recovery and MFA remain deferred. All Phase04 tests passed in user-executed acceptance and the Phase05 regression rerun. [Manual verification](PHASE04_MANUAL_VERIFICATION.md).

## Phase05 verified permissions

The approved matrix is retained: SYSTEM_ADMIN manages product/category/facility/unit definitions and assignments; only active assigned WAREHOUSE_MANAGER users write rates. No automatic admin billing privilege. Staff/Farmer/Trader cannot modify configuration; active readers receive permitted active resources. Non-admin inactive resources are hidden in both paginated queries and direct reads.

CatalogService rechecks role/assignment inside each IMMEDIATE mutation transaction before receipt replay. Revocation immediately removes rate access. Every write has CSRF and a bounded Idempotency-Key; receipts use CATALOG result type and audit rows contain safe summaries. Session/password/status/CSRF/CORS protection remains active. Added PUT/DELETE are exact allowed methods, not wildcard origins. JSON PUT shares the16KiB limit. Tested cross-warehouse rate denial, deactivated session denial, staff/customer write denial, rollback and duplicate/replay behavior. [Tests/evidence](PHASE05_COMPLETION_REPORT.md).

## Phase06 verified private-stock security

Customer IDs are derived from the principal. Farmer/Trader reads and cancellations are own-only; staff/manager private queries and receipts are assignment-scoped. Only assigned managers approve/reject; assigned staff/managers inspect/deposit. SystemAdmin receives no default private-stock authority under the approved matrix. Existing catalog/capacity administration is unchanged.

Fresh actor/status/assignment checks run inside write transactions before idempotency replay. Customer state must be active at approval/deposit. Historical ACTIVE-at-the-time validation snapshots are isolated from current authorization; inspector revocation does not invalidate immutable past evidence. Private row/filter/count/summary/movement queries cannot broaden scope with a supplied owner ID.

CSRF/session/CORS/password and16KiB request boundaries remain intact. Intake DTOs expose no writable identities/status/balances/timestamps. Audits store fixed safe summaries, never notes/passwords. Inspection and transition notes remain private to authorized parties. Immutable receipt/ledger/event triggers, unique sources, capacity/link guards and exact integer conversions supplement Java validation. Tested cross-owner/cross-warehouse/admin/staff/customer restrictions, deactivated accounts, duplicate races and transactional rollback.
