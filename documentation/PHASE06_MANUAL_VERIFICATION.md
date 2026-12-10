# Phase06 manual verification

Run from a normal Windows PowerShell5.1 or newer terminal. These verification commands use the existing JDK/Maven Wrapper and Python standard library; no new global tool or Windows security setting is required.

~~~powershell
Set-Location -LiteralPath 'D:\Academic curriculum\5th semester\OOP\Project'
.\scripts\Test-JavaCore.ps1 -Clean
python .\scripts\verify_academic_docs.py
.\scripts\Run-CoreDemos.ps1
python .\scripts\verify_phase02.py
python .\scripts\smoke_phase04.py
python .\scripts\smoke_phase05.py
python .\scripts\smoke_phase06.py
~~~

Required full-suite result:217 methods, zero failures/errors/skips. All174 original methods remain unchanged;43 new tests cover APIs, actual SQLite persistence/transactions and competing deposits. Test-JavaCore also packages the executable server and runs the five demos. Run-CoreDemos compiles the original74 pure Java files directly, with no Spring/JDBC classpath.

All three smokes create their own unique ignored databases under backend-java/target, generate synthetic credentials privately, start loopback-only hidden child processes and stop only their own processes. They never print passwords, session IDs or CSRF values. Phase06 results are in target/phase06-smoke/<unique-id>/result.json.

Phase06 smoke sequence: account/catalog/unit/rate configuration; Farmer request; accepted preapproval intake; manager approval; receiving confirmation; eligible allocation; deposit; owned batch/movement/summary reads; updated capacity; duplicate deposit409; unrelated-customer404; logout. Preapproval inspection is required by the approved existing Java model, so it precedes approval; the physical receiving confirmation follows approval.

## Reusable development environment

After the full verification passes:

~~~powershell
.\scripts\Initialize-DevelopmentDatabase.ps1
.\scripts\Run-Backend.ps1 -Port 8080
~~~

The initializer applies V004 only to the explicit ignored database/development/accounts.sqlite3 and retains earlier records. It refuses checksum mismatches/unversioned databases. Do not reset an existing database or apply the full design schema.sql over it.

For first-administrator setup, the existing Bootstrap-DevelopmentAdmin.ps1 helper requires PowerShell7 because it uses ProcessStartInfo.ArgumentList. The verification commands above do not invoke that helper. In a normal PowerShell5.1 console (not ISE or a redirected pipeline), Java's existing hidden-password console bootstrap is an alternative:

~~~powershell
$projectDirectory = (Get-Location).Path
$backendDirectory = Join-Path $projectDirectory 'backend-java'
$developmentFile = Join-Path $projectDirectory 'database/development/accounts.sqlite3'
java "-Dorg.sqlite.tmpdir=$backendDirectory\.maven\tmp" -jar "$backendDirectory\target\stockpilot-core-0.3.0-SNAPSHOT-server.jar" --spring.profiles.active=dev "--stockpilot.database.path=$developmentFile" --stockpilot.command=bootstrap-admin --stockpilot.bootstrap.enabled=true
~~~

Enter the password only at Java's hidden console prompt. If no console is available, bootstrap intentionally refuses; use the PowerShell7 helper in that case. Never put credentials in arguments, history or environment. Skip bootstrap when an administrator already exists; it never resets one. The legacy artifact filename is unchanged and does not identify the current phase/version of the project.

Java21 compilation/API and major65 are verified using installed Java25. Actual Java21 runtime execution and visual UML rendering remain separate pending checks.

If SQLite native loading is blocked again, stop and capture [read-only policy diagnostics](PHASE04_SQLITE_DIAGNOSTICS.md). Keep SQLite and all Windows protections enabled, report actual failures and do not claim completion without successful verification.
