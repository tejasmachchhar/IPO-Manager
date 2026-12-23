# IPO Manager — Native Android Application

Offline-first Kotlin / Jetpack Compose / Room app that recreates the Excel-based
IPO Manager (IPOs, accounts, applications, friend fund transfers &
allocations, refunds, returns, allotments, share sales, bank credits, fund
reconciliation, P&L, reports, audit, backup/import).

**Current status: v1.0.0 released.** Signed release APK and SHA-256 checksum
are published on [GitHub Releases](https://github.com/tejasmachchhar/IPO-Manager/releases/latest).
CI on GitHub Actions runs 73 JVM tests, Android lint (`lintDebug` and
`lintRelease`), a 14-test emulator suite (11 Room/backup/import runtime tests +
3 Compose UI smoke tests), builds/signs the release APK with R8, verifies it
with `apksigner`/`zipalign`, and smoke-tests the signed APK launch on an
emulator. Manual physical-device checks for SAF pickers, PDF/CSV export and
WorkManager scheduled backup are scripted in
[docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md) but have **not** been
executed on a physical device yet.

## Download & install

1. Download `IPO-Manager-1.0.0.apk` and `SHA256SUMS.txt` from the
   [latest release](https://github.com/tejasmachchhar/IPO-Manager/releases/latest).
2. Verify the checksum:

   ```bash
   sha256sum -c SHA256SUMS.txt
   ```

3. Install the APK (Android 8.0 / API 26 or newer). Updating from a debug build
   requires uninstalling it first because debug and release use different
   signing keys — export a `.ipobak` backup before uninstalling. See
   [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md) for details.

## Documents

| Document | Content |
|---|---|
| [MASTER_SPECIFICATION.md](MASTER_SPECIFICATION.md) | Scope, architecture, stack, screens, phase plan |
| [DATABASE_SCHEMA.md](DATABASE_SCHEMA.md) | ER diagram, tables, constraints, migrations |
| [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md) | All formulas, rounding, reconciliation, reports, validation, test vectors |
| [BUSINESS_RULES.md](BUSINESS_RULES.md) | Workflows, forms, overrides, archive, import, backup, audit |
| [docs/OPEN_QUESTIONS.md](docs/OPEN_QUESTIONS.md) | Working assumptions needing confirmation (A-01…A-27) |
| [docs/FIELD_MAPPING.md](docs/FIELD_MAPPING.md) | Excel sheets → Android screens → DB fields |
| [docs/TESTING_STRATEGY.md](docs/TESTING_STRATEGY.md) | Test layers and gates |
| [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md) | Signing setup, CI pipeline, release/tag procedure, debug→release caveat, manual device smoke checklist |
| [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md) | Phase-by-phase status |
| [TEST_REPORT.md](TEST_REPORT.md) | Executed test results (73 JVM + 14 emulator tests, lint, signed release smoke; remaining manual gaps listed) |
| [CHANGELOG.md](CHANGELOG.md) | Release and phase history |
| [USER_GUIDE.md](USER_GUIDE.md) | End-user guide |

## Build and test

```bash
./gradlew :app:testDebugUnitTest --console=plain --no-daemon --max-workers=1
./gradlew :app:lintDebug :app:assembleDebug --console=plain --no-daemon --max-workers=1
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

On-device/emulator tests (requires adb device or emulator):

```bash
./gradlew :app:connectedDebugAndroidTest --console=plain --no-daemon --max-workers=1
```

The suite includes `CoreFlowUiTest` (Compose UI smoke: bottom navigation, IPO
form save, sample-data dashboard + reconciliation + reports) in addition to the
repository, backup/restore and CSV import runtime tests.

Signed release build (requires a local `keystore.properties`, never committed;
see [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md) §2):

```bash
./gradlew :app:lintRelease :app:assembleRelease --console=plain --no-daemon
```

Release output: `app/build/outputs/apk/release/app-release.apk`.

CI/CD is defined in `.github/workflows/android.yml`:
- pushes to `master` run all tests, lint, debug build, plus the signed release
  build and release-APK emulator smoke test (no GitHub Release);
- pushing a `v*` tag runs the same checks and publishes the APK and
  `SHA256SUMS.txt` to GitHub Releases.

## Workbook reconciliation

The supplied `IPO_Manager.xlsx` and `IPO_Manager_Macros.bas` were inspected
sheet-by-sheet; all 21 sheets/macros and assumptions A-01…A-27 are reconciled
in `docs/WORKBOOK_RECONCILIATION.md`. The app is fully offline, requests no
INTERNET permission, stores all money as exact decimal text (`BigDecimal`) and
uses `allowBackup="false"` with its own checksummed local `.ipobak` backups.
