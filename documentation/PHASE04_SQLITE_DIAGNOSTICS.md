# SQLite loading and Windows policy investigation

**Historical Phase04 diagnostic/runbook.** The user subsequently verified all121 tests and startup/authentication smoke on2026-12-10; Phase04 is complete. Prior failure descriptions below are retained as history. Java21 runtime and UML rendering remain unverified. No Windows policy change was made by Codex.

Status: **Phase 04 incomplete**. Investigation date: 2026-12-10, Asia/Dhaka. No Windows policy, global setting, database choice or existing feature was changed.

## Dependency and integrity

Pinned artifact: `org.xerial:sqlite-jdbc:3.55.0.0`, from the [official Xerial project](https://github.com/xerial/sqlite-jdbc) via [Maven Central artifact](https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.55.0.0/sqlite-jdbc-3.55.0.0.jar).
The local Maven repository metadata identifies repository `central`. The JAR's SHA-1 matches the downloaded Maven checksum. Its SHA-256 independently recomputed from the local bytes matches the value fetched over HTTPS from the [official checksum URL](https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.55.0.0/sqlite-jdbc-3.55.0.0.jar.sha256).

| Item | SHA-256 |
| --- | --- |
| Official and local JAR | `e3c658125a6faf6399baa84bb4418c739f4eab8266be9648c0c1a0df97ec2c0f` |
| Embedded Windows x86_64 DLL | `1ece1828fa9b69bd70507dd120db525bc257b21d4fa40c629e6ce184d27f6151` |

JAR entry: `org/sqlite/native/Windows/x86_64/sqlitejdbc.dll`.
An inspection-only copy at `backend-java/.maven/tmp/sqlite-integrity-inspection/sqlitejdbc.dll` returned Authenticode status `NotSigned`. That copy was never loaded or executed. Matching repository hashes establishes downloaded-byte integrity; no independent PGP publisher-signature verification is claimed.

## Exact failure

The attempted runtime DLL path was:

```text
D:\Academic curriculum\5th semester\OOP\Project\backend-java\.maven\tmp\sqlite-3.55.0.0-45e47513-ecfb-43f7-8d7d-f2fb23f5ef98-sqlitejdbc.dll
```

The complete primary native loading error was:

```text
java.lang.UnsatisfiedLinkError:
D:\Academic curriculum\5th semester\OOP\Project\backend-java\.maven\tmp\sqlite-3.55.0.0-45e47513-ecfb-43f7-8d7d-f2fb23f5ef98-sqlitejdbc.dll: An Application Control policy has blocked this file
```

Xerial subsequently reports `NativeLibraryNotFoundException: No native library found for os.name=Windows, os.arch=x86_64`, including its complete resource/search-path list, followed by `java.sql.SQLException: Error opening connection` and `IllegalStateException: Cannot access configured database`. This wrapper message does not mean the JAR lacks the DLL. Its Windows x86_64 DLL is present and was extracted.

The complete original stack trace and fallback search paths remain in the ignored local files:

- `backend-java/target/surefire-reports/bd.edu.diu.stockpilot.integration.AccountHttpIntegrationTest.txt`
- `backend-java/target/surefire-reports/TEST-bd.edu.diu.stockpilot.integration.AccountHttpIntegrationTest.xml`

A clean build replaces these reports. New extraction filenames have a random UUID; the original path is historical evidence, not a path to configure or copy into a privileged directory.

## Sandbox versus Windows user environment

The failing Maven/Java invocation used the tool's unsandboxed execution mode, and `whoami` identified the normal user's SID ending in `1001`. The Java executable was `C:\Program Files\Microsoft\jdk-25.0.4.101-hotspot\bin\java.exe`.

The host Windows CodeIntegrity Operational log contains events **3077 and 3033**, 2026-12-10 **21:32:46 Asia/Dhaka**, for that executable and exact extracted DLL. Event 3077 identifies policy:

```text
Policy GUID: {0283ac0f-fff1-49ae-ada1-8a933130cad6}
Policy name: VerifiedAndReputableDesktop
Policy ID buffer: 27555.1000.240208
Policy hash: 2668895A5B233A80432D00D67251D7B7F52686A3FB13780F4B242C5A1F937A01
```

The name/GUID/hash were read from policy activation event 3099. The read-only `CiTool.exe -lp -json` query returned `OperationResult: -2147024891` (access denied); no policy modification was attempted.

This is a Windows Code Integrity enforcement decision outside the Codex filesystem sandbox, not a missing-file permission error. **A normal interactive user process has not yet been tested.** A different process trust context can affect policy evaluation, so normal-session equivalence must be established by the user's manual run, rather than inferred from the account name alone. [Microsoft's event reference](https://learn.microsoft.com/en-us/windows/security/application-security/application-control/windows-defender-application-control/operations/event-id-explanations) documents these events.

## Supported resolution if the manual run also fails

Keep App Control and Smart App Control enabled. Give the administrator the dependency coordinates, Maven URLs, both SHA-256 values, exact event 3077 and policy GUID. Ask them to assess a trusted, signed distribution of the same SQLite JDBC functionality or use an approved development VM/machine that supports this dependency. Where organizational App Control policy supports it, the policy owner may review and deploy a narrowly scoped approved file-hash or signing rule through their normal policy process. Smart App Control may not offer an individual local allow-list; do not assume that adding an exception is supported. [Microsoft policy rule documentation](https://learn.microsoft.com/en-us/windows/security/threat-protection/windows-defender-application-control/select-types-of-rules-to-create) explains rule types and supplemental-policy constraints.

No disabling, audit-mode switch, renaming, DLL relocation, alternate loader, security exclusion or database replacement is recommended. Do not run as administrator merely to try to escape the block. An administrator-approved environment is the fallback when policy cannot permit the official library.

Run [Inspect-SQLitePolicy.ps1](../scripts/Inspect-SQLitePolicy.ps1) for read-only integrity/events and follow [manual verification](PHASE04_MANUAL_VERIFICATION.md). Phase 04 remains incomplete until a full suite and controlled startup/authentication smoke pass.
