# StockPilot AI Android

Standalone Capacitor 9 application, Java 21 native use cases and Android-private SQLite. Import `mobile-android/android` in Android Studio. Requires Android 13 (API 33) or later. Application ID: `com.almamun252.stockpilotai`; version `0.13.4-demo` (versionCode 1304).

From the project root, build with Windows PowerShell 5.1 or later:

```powershell
.\scripts\Build-AndroidAPK.ps1
# Optional focused Android SQLite/JVM checks:
.\scripts\Build-AndroidAPK.ps1 -Verify
```

The script reuses the installed SDK/JDK, builds the shared React assets, syncs Capacitor, invokes the pinned Gradle Wrapper, and copies the debug-signed APK to `mobile-android/artifacts/StockPilot-AI-v0.13.4-demo.apk`. First builds need Internet for dependencies; running the installed app does not need a backend. No execution-policy change is needed. Gradle 9.8.2/AGP 9.4.1 follow the [official Capacitor 9 template](https://capacitorjs.com/docs/updating/9-0).

Transfer the APK to your Android device, open it, and approve installation for the transfer application if prompted. Alternatively, with an already authorized connected device:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r '.\mobile-android\artifacts\StockPilot-AI-v0.13.4-demo.apk'
```

Use **Quick Demo Access** or any of `admin`, `manager`, `staff`, `farmer`, `trader`, `market` at `@stockpilot.demo`, password `Demo@123`. These are public synthetic demonstration credentials, not real accounts. The first install initializes 22 fictional users and related stock, invoices, sales and SIMULATED market history. The fixture comes exclusively from a new isolated demo instance. No desktop database, sessions or personal keys are copied. Dates shift once at first initialization; observation dates and SIMULATED provenance remain visible. Restarting does not reseed. Uninstalling clears Android-local data.

Shared React screens use a typed Capacitor Java bridge; no HTTP backend or listening local server runs. Capacitor's virtual `https://localhost` origin resolves bundled assets inside the WebView. Catalogs, account activation, personal locations, owned stock/expenses/partial sales, warehouse requests/inspection/approval/receiving, releases, release-linked sales, billing, payments, comparisons and the three Java forecasting strategies use local persistence. Native classes reuse `StorageUnitFactory`, actual storage subclasses, `OwnedStock`, `ProfitAnalysis`, `BillingService`, `MarketAnalysis`, forecasting strategies and `ProductCareGuide` directly. Original Java source is included from `backend-java`; business calculations stay in Java.

Optional personal Gemini keys are entered in **AI Settings**, encrypted using Android Keystore AES-GCM and kept per local account. Only explicit AI actions contact Google's fixed HTTPS endpoint. Offline/absent-key guidance reports unavailable; saved history and deterministic tools remain available. The configured model follows the existing application (`gemini-4-hydrogen`); provider availability and actual key operations require device verification. No provider call was made during build verification.

Administrator **Reset** in bottom navigation requires typing `RESET`. It resets only this app's private demo data, revokes sessions and removes stored encrypted keys. It does not touch desktop files. General users cannot invoke it.

Limitations: this is a single-device demonstration, with no desktop synchronization, shared multi-device warehouse state, background live-market collection, CSV bulk import, PDF/export/printing integration or public password recovery. Unsupported operations return an explicit error and preserve data. Forecasts use local observations; synthetic data never becomes verified live data. No agricultural safety guarantees. At initial Phase 14 verification no connected device was available. V4 subsequently passed physical-device upgrade and startup checks; detailed keyboard/back/insets, hardware-key operations and live Gemini connectivity still need separate acceptance. JVM SQLite tests do not substitute for device acceptance. Debug signing is intended for demonstration, not Play Store release.

Earlier Phase 14 verification: TypeScript and bundled Vite build passed. Seven focused Robolectric cases passed across targeted runs: five on the initial run; the personal-stock case passed after correcting an Android JSONObject null-reference bug; a separate invoice/payment/direct-sale case passed. Tests use an isolated Android-private test database. No existing backend regression suite was rerun. APK assembly passed; device acceptance remains pending. Android screenshot/recent-app protection is retained.

Build-host note: Windows PowerShell 5.1 on this machine blocks script execution under its existing policy. No policy was changed. The build script uses 5.1-compatible syntax; execution is verified in the already configured PowerShell 7 host (existing RemoteSigned policy). Run it in a host where local scripts are already permitted; policy-restricted hosts require the administrator-approved execution/signing process.

V4: five customer navigation destinations, product cards, explicit Java sale reviews, separate collection/release timelines, current recorded market lists, product-specific quick questions, and owner Accounts tabs. Initial setup shows real SQLite preparation stages. Earlier version 0.13.1 was physically verified by the owner; V4 device verification is separate. No database migration or reseed is required when updating. Install with `adb install -r` or the Android package installer; do not uninstall or clear storage. The previous APK remains in artifacts.

V4 verification completed: 3 focused backend tests, 2 native SQLite tests and 4 browser journeys passed across targeted runs. Web and Android production assets, Java compilation and APK assembly passed. Signature/application ID/versionCode 1302/minSdk 33 were checked. `adb install -r` succeeded on the connected Vivo V2126, followed by cold foreground launch (~1.9 s) and no AndroidRuntime/Capacitor console errors. The private SQLite SHA-256 remained identical before upgrade, after upgrade and after startup. No stock/financial mutations or personal Gemini calls were performed on the owner device. The v0.13.1 APK is retained unchanged.


V5 upgrades Android schema 1 → 2 transactionally and generates indexed history on the bridge worker, retaining existing entity JSON, passwords and personal settings. It adds the sixth authenticated role, bilingual catalog, assigned-market draft/bulk reporting, reviews and correction history. The protected reset remains available only after explicit administrator confirmation. No reset was performed on an owner database.

The 0.13.3 APK uses the existing application ID and debug certificate; install with `adb install -r` as above. The 0.13.2 APK is retained unchanged. No connected device was available during V5 verification, so actual device installation/startup is unverified. Android changes stay on that phone; no web synchronization or laptop server is required.

V5 focused checks passed across targeted runs: 5 backend methods, 2 native SQLite methods and 3 browser journeys, including preserved upgrade data, all three Java algorithms, assignment revocation and protected reset in an isolated test database. Fixture matrix: 259,200 SIMULATED observations, 2026-06-17–2026-12-13. Final APK: 11,842,456 bytes; SHA-256 `3a281991cccff6dea0071f58bf29b6919e483a8c1dc606f49068172b26927315`. Signature/package/version/minSdk and absence of bundled private data were verified. Physical-device startup remains unverified because no device was connected.


0.13.4 capture policy: the explicit Gradle `demo` build opts into screenshots/recording (`DEMO_SCREEN_CAPTURE_ENABLED=true`). Default debug and production release builds keep protection enabled. Credential-entry routes and password/API-key inputs, including revealed secrets, stay protected in the demo; startup, untrusted pages and background/recents fail closed. Only presence booleans cross the native guard; masking/encryption/authentication are unchanged. The build script now assembles `assembleDemo` with the existing debug certificate.

Focused verification: four native window-policy tests, isolated credential/navigation guard checks, demo/release Java compilation, APK assembly/signature checks, and an in-place 1303→1304 Vivo V2126 update/startup passed. A normal demo screenshot was captured successfully. Database SHA-256 was identical before update, after install and after launch. All prior APKs and bundled web/UI/dataset assets are unchanged. Full regression and separate live screen-recording were not run.

V6: 0.13.5-demo (1305), schema 2→3. Install the matching signed APK in place; do not uninstall. The app backs up SQLite before removing unchanged fixture activity. Modified/user-linked seed components remain. Original observations, credentials, encrypted settings and all prior APKs are retained. Fresh databases contain catalogs/accounts/history without automatic business transactions.

Final V6 artifact: `artifacts/StockPilot-AI-v0.13.5-demo.apk`, 11,668,031 bytes; SHA-256 `f65130e405c05207e53372b1c79dccc4970d775e359d383748295718bece7b75`. Signature retains certificate SHA-256 `0326a08976577dc1051ff1224e6609c90a094dc4a347329f30be01cca819d298`. Vivo V2126 in-place update/startup passed; final UI-only installation left the post-cleanup SQLite fingerprint unchanged. Previous four APK fingerprints remain unchanged.

V7 releases `artifacts/StockPilot-AI-v0.13.6-demo.apk` (1306) with the same application ID and signing certificate. The APK contains all 30 optimized crop images. An in-place Vivo V2126 update preserved the SQLite fingerprint and prior APKs.

V8 builds `artifacts/StockPilot-AI-v0.13.7-demo.apk` (1307) with the existing package ID, certificate and Android API 33 minimum. All 30 crop images are bundled. The Vivo V2126 update preserved the app-private SQLite fingerprint and previous APKs.
