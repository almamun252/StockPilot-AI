# StockPilot AI Android

Standalone Capacitor 9 application, Java 21 native use cases and Android-private SQLite. Import `mobile-android/android` in Android Studio. Requires Android 13 (API 33) or later. Application ID: `com.almamun252.stockpilotai`; version `0.13.2-demo` (versionCode 1302).

From the project root, build with Windows PowerShell 5.1 or later:

```powershell
.\scripts\Build-AndroidAPK.ps1
# Optional focused Android SQLite/JVM checks:
.\scripts\Build-AndroidAPK.ps1 -Verify
```

The script reuses the installed SDK/JDK, builds the shared React assets, syncs Capacitor, invokes the pinned Gradle Wrapper, and copies the debug-signed APK to `mobile-android/artifacts/StockPilot-AI-v0.13.2-demo.apk`. First builds need Internet for dependencies; running the installed app does not need a backend. No execution-policy change is needed. Gradle 9.8.2/AGP 9.4.1 follow the [official Capacitor 9 template](https://capacitorjs.com/docs/updating/9-0).

Transfer the APK to your Android device, open it, and approve installation for the transfer application if prompted. Alternatively, with an already authorized connected device:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r '.\mobile-android\artifacts\StockPilot-AI-v0.13.2-demo.apk'
```

Use **Quick Demo Access** or any of `admin`, `manager`, `staff`, `farmer`, `trader` at `@stockpilot.demo`, password `Demo@123`. These are public synthetic demonstration credentials, not real accounts. The first install initializes 21 fictional users and related stock, invoices, sales and SIMULATED market history. The fixture comes exclusively from a new isolated demo instance. No desktop database, sessions or personal keys are copied. Dates shift once at first initialization; observation dates and SIMULATED provenance remain visible. Restarting does not reseed. Uninstalling clears Android-local data.

Shared React screens use a typed Capacitor Java bridge; no HTTP backend or listening local server runs. Capacitor's virtual `https://localhost` origin resolves bundled assets inside the WebView. Catalogs, account activation, personal locations, owned stock/expenses/partial sales, warehouse requests/inspection/approval/receiving, releases, release-linked sales, billing, payments, comparisons and the three Java forecasting strategies use local persistence. Native classes reuse `StorageUnitFactory`, actual storage subclasses, `OwnedStock`, `ProfitAnalysis`, `BillingService`, `MarketAnalysis`, forecasting strategies and `ProductCareGuide` directly. Original Java source is included from `backend-java`; business calculations stay in Java.

Optional personal Gemini keys are entered in **AI Settings**, encrypted using Android Keystore AES-GCM and kept per local account. Only explicit AI actions contact Google's fixed HTTPS endpoint. Offline/absent-key guidance reports unavailable; saved history and deterministic tools remain available. The configured model follows the existing application (`gemini-4-hydrogen`); provider availability and actual key operations require device verification. No provider call was made during build verification.

Administrator **Reset** in bottom navigation requires typing `RESET`. It resets only this app's private demo data, revokes sessions and removes stored encrypted keys. It does not touch desktop files. General users cannot invoke it.

Limitations: this is a single-device demonstration, with no desktop synchronization, shared multi-device warehouse state, background live-market collection, CSV bulk import, PDF/export/printing integration or public password recovery. Unsupported operations return an explicit error and preserve data. Forecasts use local observations; synthetic data never becomes verified live data. No agricultural safety guarantees. At initial Phase 14 verification no connected device was available. V4 subsequently passed physical-device upgrade and startup checks; detailed keyboard/back/insets, hardware-key operations and live Gemini connectivity still need separate acceptance. JVM SQLite tests do not substitute for device acceptance. Debug signing is intended for demonstration, not Play Store release.

Earlier Phase 14 verification: TypeScript and bundled Vite build passed. Seven focused Robolectric cases passed across targeted runs: five on the initial run; the personal-stock case passed after correcting an Android JSONObject null-reference bug; a separate invoice/payment/direct-sale case passed. Tests use an isolated Android-private test database. No existing backend regression suite was rerun. APK assembly passed; device acceptance remains pending. Android screenshot/recent-app protection is retained.

Build-host note: Windows PowerShell 5.1 on this machine blocks script execution under its existing policy. No policy was changed. The build script uses 5.1-compatible syntax; execution is verified in the already configured PowerShell 7 host (existing RemoteSigned policy). Run it in a host where local scripts are already permitted; policy-restricted hosts require the administrator-approved execution/signing process.

V4: five customer navigation destinations, product cards, explicit Java sale reviews, separate collection/release timelines, current recorded market lists, product-specific quick questions, and owner Accounts tabs. Initial setup shows real SQLite preparation stages. Earlier version 0.13.1 was physically verified by the owner; V4 device verification is separate. No database migration or reseed is required when updating. Install with `adb install -r` or the Android package installer; do not uninstall or clear storage. The previous APK remains in artifacts.

V4 verification completed: 3 focused backend tests, 2 native SQLite tests and 4 browser journeys passed across targeted runs. Web and Android production assets, Java compilation and APK assembly passed. Signature/application ID/versionCode 1302/minSdk 33 were checked. `adb install -r` succeeded on the connected Vivo V2126, followed by cold foreground launch (~1.9 s) and no AndroidRuntime/Capacitor console errors. The private SQLite SHA-256 remained identical before upgrade, after upgrade and after startup. No stock/financial mutations or personal Gemini calls were performed on the owner device. The v0.13.1 APK is retained unchanged.
