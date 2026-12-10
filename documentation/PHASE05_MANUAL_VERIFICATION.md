# Phase 05 manual verification

Use normal PowerShell7 with the installed JDK; no Windows policy or global setting changes. Tests/smokes use only ignored unique temporary databases. Existing production databases are never reset.

From the project root:

~~~powershell
Set-Location -LiteralPath 'D:\Academic curriculum\5th semester\OOP\Project'
.\scripts\Test-JavaCore.ps1 -Clean
python .\scripts\verify_academic_docs.py
.\scripts\Run-CoreDemos.ps1
python .\scripts\smoke_phase04.py
python .\scripts\smoke_phase05.py
~~~

The full build must pass all174 methods (121 unchanged regressions plus53 Phase05). The final smoke starts its own packaged server, privately generates synthetic credentials, creates a manager/category/product/warehouse/unit, verifies capacity/compatibility, creates an assigned-manager rate, checks manager infrastructure denial and logs out. It stops only its own child process. Result JSON and local logs are in target/phase05-smoke/<unique-id>; no passwords, cookies or CSRF values are printed.

For a reusable development server after successful verification:

~~~powershell
.\scripts\Initialize-DevelopmentDatabase.ps1
.\scripts\Bootstrap-DevelopmentAdmin.ps1
.\scripts\Run-Backend.ps1 -Port 8080
~~~

Initialization applies V003 to the explicit ignored database/development/accounts.sqlite3 while retaining account/audit records. Bootstrap refuses an existing administrator; skip that command when one already exists. Never run the development initializer against a production DB. Applied V001/V002 remain unchanged; unversioned databases and checksum mismatches are refused.

The full31-table database/schema.sql remains a design/reference draft. Do not apply it to an existing application DB. Actual migrations initialize only Phase04/05 tables plus schema_migrations.

If native SQLite blocking recurs, stop and use [read-only diagnostics](PHASE04_SQLITE_DIAGNOSTICS.md); report the policy event and test failure. Preserve SQLite and security settings. Missing runtime verification makes the current phase incomplete. Java21 runtime and visual UML rendering are separate outstanding checks.
