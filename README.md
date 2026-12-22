# IPO Manager — Native Android Application

Offline-first Kotlin / Jetpack Compose / Room app that recreates the Excel-based
IPO Manager (IPOs, accounts, applications, friend fund transfers &
allocations, refunds, returns, allotments, share sales, bank credits, fund
reconciliation, P&L, reports, audit, backup/import).

**Current status: Phases 0–6 implemented; debug APK assembles; 73 JVM tests
pass; 11 on-device instrumented tests pass on `emulator-5554` (repository,
backup/restore, import) and manual adb UI smoke passed (sample data, dashboard,
reconciliation, IPO add/edit). Automated Compose UI tests, SAF picker flows,
WorkManager periodic execution and Android lint remain unverified; no release
APK or signing yet.**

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
| [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md) | Phase-by-phase status |
| [TEST_REPORT.md](TEST_REPORT.md) | Executed test results (73 JVM + 11 on-device tests pass; remaining gaps listed) |
| [CHANGELOG.md](CHANGELOG.md) | Phase history |
| [USER_GUIDE.md](USER_GUIDE.md) | End-user guide |

## Build and test

```bash
./gradlew :app:testDebugUnitTest --console=plain --no-daemon --max-workers=1
./gradlew :app:compileDebugAndroidTestKotlin :app:assembleDebug --console=plain --no-daemon --max-workers=1
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

On-device tests (requires adb device/emulator, e.g. `emulator-5554`):

```bash
./gradlew :app:connectedDebugAndroidTest --console=plain --no-daemon --max-workers=1
```

See `IMPLEMENTATION_STATUS.md` and `TEST_REPORT.md` for the executed/unexecuted
checklist.

## Workbook reconciliation

The supplied `IPO_Manager.xlsx` and `IPO_Manager_Macros.bas` were inspected
sheet-by-sheet; all 21 sheets/macros and assumptions A-01…A-27 are reconciled
in `docs/WORKBOOK_RECONCILIATION.md`. The app is fully offline, requests no
INTERNET permission, stores all money as exact decimal text (`BigDecimal`) and
uses `allowBackup="false"` with its own checksummed local `.ipobak` backups.
