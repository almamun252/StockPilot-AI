# Phase 04 manual verification from normal Windows PowerShell

**Historical Phase04 diagnostic/runbook.** The user subsequently verified all121 tests and startup/authentication smoke on2026-12-10; Phase04 is complete. Prior failure descriptions below are retained as history. Java21 runtime and UML rendering remain unverified. No Windows policy change was made by Codex.

Status: **required; not yet executed successfully**. Open a normal, non-elevated **PowerShell 7** terminal outside Codex. Do not change execution policy or Windows security policy. These commands use the installed Java and project-local Maven/cache; they never create a production database or change global Java/Maven settings. The bootstrap helper uses PowerShell 7's safe argument-list API.

## 1. Check the environment and dependency

```powershell
Set-Location -LiteralPath 'D:\Academic curriculum\5th semester\OOP\Project'
$PSVersionTable.PSVersion
java -version
javac -version
& .\scripts\Inspect-SQLitePolicy.ps1
```

Java target remains 21. Current successful compilation/core tests used installed Java 25; actual Java 21 runtime verification is separate and outstanding. The diagnostic script reads hashes/events only. If it reports a checksum mismatch, stop and report it. Missing event-log permissions can be reported without elevating or changing anything.

## 2. Run the complete test suite

```powershell
& .\scripts\Test-JavaCore.ps1 -Clean
```

This runs Maven `clean verify`, all original and new JUnit 5 tests, packages the executable server if tests pass, then runs the five existing console scenarios. Database tests use unique temporary directories under `backend-java/target/test-databases`. A blocked DLL is a failed verification, not a skipped or passing test. Current source contains 121 test methods: 78 original plus 43 Phase 04 methods. A class-level startup failure can make Surefire's executed-test count smaller.

After a successful suite:

```powershell
python .\scripts\verify_academic_docs.py
& .\scripts\Run-CoreDemos.ps1
python .\scripts\smoke_phase04.py
```

The smoke script starts its own loopback Java process, creates an isolated ignored development database, generates synthetic credentials in memory, bootstraps an administrator through stdin, registers/activates a synthetic Farmer, checks login/profile/admin denial/logout, and stops only its own Java process in a finally block. It prints statuses, never passwords, cookies or CSRF values. Results/logs remain under `backend-java/target/manual-smoke/<unique-id>/`. It does not touch the reusable local development database.

## 3. Initialize and start the reusable local development server

Run this only after the suite succeeds:

```powershell
& .\scripts\Initialize-DevelopmentDatabase.ps1
& .\scripts\Bootstrap-DevelopmentAdmin.ps1
& .\scripts\Run-Backend.ps1 -Port 8080
```

The scripts package current source with `-DskipTests` because the explicit complete-suite command above owns verification. Packaging success alone does not validate functionality. The database is exclusively `database/development/accounts.sqlite3`; existing unversioned databases are refused and existing administrators are never overwritten. The initializer creates no accounts. The bootstrap prompts for a password using `Read-Host -AsSecureString`, passes it through child stdin, never arguments/environment/history, and clears temporary native memory. Java password APIs temporarily require immutable String values; perfect managed-memory zeroization is not claimed.

The development server stays attached to the terminal on `127.0.0.1`; stop with Ctrl+C. In a second normal terminal:

```powershell
Invoke-RestMethod -Uri 'http://127.0.0.1:8080/api/v1/health'
```

Expected result is `status: UP`. No database path, credentials or schema is returned. Local HTTP is enabled only by explicit loopback `dev` settings. Production defaults require HTTPS for account requests, Secure/HttpOnly/SameSite=Lax cookies, explicit database path, and no automatic database creation/migration.

## 4. If the DLL remains blocked

Stop runtime attempts, retain SQLite and all implementation, and run:

```powershell
& .\scripts\Inspect-SQLitePolicy.ps1
Get-Content -LiteralPath '.\backend-java\target\surefire-reports\bd.edu.diu.stockpilot.integration.AccountHttpIntegrationTest.txt' -Tail 35
```

Report the final Maven test counts/build result, Java version, relevant SQLite event IDs/policy GUID and whether the normal terminal also failed. For successful verification, provide the smoke script's status lines and result.json status. Do not share passwords, cookie headers, CSRF tokens, private database files or unrelated event records.

See [exact diagnostics and supported administrator options](PHASE04_SQLITE_DIAGNOSTICS.md). Keep Phase 04 incomplete; do not begin Phase 05. Once results arrive, review any actual application failures and rerun affected checks before accepting the phase.
