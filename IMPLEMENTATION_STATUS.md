# Implementation Status

Updated after every phase. Status vocabulary: `DONE`, `PARTIAL`, `PENDING`,
`NOT VERIFIED` (never claim verified without an executed test).

## Phase summary

| Phase | Content | Status |
|---|---|---|
| 0 | Requirements, architecture, ER diagram, field mapping, calculation spec, business rules, testing strategy, assumption register, workbook reconciliation | **DONE** — all 21 workbook sheets/macros inspected and reconciled (`docs/WORKBOOK_RECONCILIATION.md`) |
| 1 | Project scaffold, DB + repositories, financial & validation engines, financial unit tests | **DONE** — JVM suites + on-device repository runtime tests (8/8) pass |
| 2 | IPO / Account / Application masters & workflows | **DONE (implemented; repository runtime + manual adb UI smoke pass; automated UI tests not run)** |
| 3 | Friend fund accounting (transfers, allocations, refunds, returns, pool, reconciliation) | **DONE (domain formulas + on-device repository runtime tests pass; manual reconciliation UI smoke pass)** |
| 4 | Allotment, share sales, bank credits, P/L | **DONE (domain formulas + on-device repository runtime tests pass)** |
| 5 | Dashboard, reports, P&L, history, filters | **DONE (domain report tests pass; manual dashboard UI smoke pass on device)** |
| 6 | Audit UI, backup/restore, CSV import/export, PDF, migrations | **DONE (codec/validator/SQL + on-device backup/restore and import tests pass; SAF picker/WorkManager UI flows not yet manually verified)** |
| 7 | Final QA, release APK | **DONE** — v1.0.0 release pipeline in place: 73 JVM tests, `lintDebug` (0 errors, 19 warnings), 14 emulator tests (11 runtime + 3 Compose UI), `lintRelease`, signed/minified release APK verified with `apksigner`/`zipalign`, release APK launch smoke test on emulator, GitHub Release workflow (`v*` tags). Manual physical-device SAF/WorkManager/PDF checks documented in `docs/RELEASE_CHECKLIST.md` §6 and **NOT RUN** |

## Implemented work

### Phase 1 — domain, schema, repository
- Android Gradle project pinned to AGP 8.7.3, Kotlin 2.0.21,
  KSP 2.0.21-1.0.28, Gradle 8.9, compile/target SDK 35, minSdk 26, Room 2.6.1,
  Compose BOM 2024.12.01, Navigation Compose 2.8.5, DataStore 1.1.1,
  WorkManager 2.10.0.
- Pure-Kotlin domain (`com.ipomanager.app.domain`) with no Android imports:
  10 entity models + `LedgerSnapshot`, workbook-reconciled enums; `Money`
  (`BigDecimal` scale-2 HALF_UP, Indian grouping); `FinancialEngine`
  (workbook formulas, release largest-remainder allocation, status derivation,
  IPO status, friend pool, reconciliation, dashboard, IPO/account reports,
  monthly/all-time P&L, history); `ValidationEngine`.
- Room schema v1 (`AppDatabase`, 13 entities, 4 DAOs, converters):
  money as canonical decimal TEXT, ISO dates, uppercase enum TEXT; FKs
  `ON DELETE RESTRICT`; unique business codes and unique allotment per
  application; indexes; append-only audit triggers + owner/DAO restrictions;
  seeded ID sequences and lookups; exported schema
  `app/schemas/com.ipomanager.app.data.local.AppDatabase/1.json`.
- `LedgerRepository`: transactional CRUD + archive/restore/delete, ID sequence
  allocation, hard blocks, override-required rules with mandatory reason,
  audit JSON, active snapshot Flow, system audit events, lookups/sequences,
  sample-data and wipe support.

### Phases 2–5 — guides, ledgers, calculations and reports
- Material 3 light/dark theme, bottom navigation **Home · IPOs · Applications
  · Funds · More**, full-screen entity forms with live calculation previews,
  searchable picker dialogs, date/time pickers, override-reason dialogs,
  status pills (`OK`, `Reconciled`, `Pending`, `Action Required`, `Mismatch`)
  and archive/restore with dependency blocks.
- Home dashboard with filters, metrics, friend pool, IPO cards, attention list.
- IPO list/detail/form; Account list/detail/form with owner types and reports;
  Application list/detail/form with stages, mandate status, validation preview.
- Funds hub: Transfer, Allocation, Refund and Return flows with transaction-time
  fields, validation, override handling and proportional release previews.
- Allotment (one per application, hard delete blocked by sales), Sale (partial
  sales, overselling block), Bank Credit flows; P/L recognised on sale date.
- Reconciliation screen (18 integrity checks / friend pool equation),
  Reports screen with Overview, P&L (FY selection), IPO-wise, Account-wise,
  History tabs, custom Canvas bar charts, CSV + `PdfDocument` PDF export via
  SAF, and Activity History/audit UI.

### Phase 6 — audit, backup, CSV, PDF, settings
- Append-only Audit Log UI; audit triggers recreated on database open.
- `BackupManager`: WAL `PRAGMA wal_checkpoint(TRUNCATE)` with complete-checkpoint
  guard, `.ipobak` ZIP codec with manifest row counts (all 13 tables), SHA-256,
  schema validation, SQLite `integrity_check`, `foreign_key_check`, row-count
  metadata matching, required audit-trigger validation. Restore closes the DB
  (checkpointing WAL), copies a safety DB to cache, stages/atomically swaps the
  backup, deletes stale WAL/SHM and reopens; failure restores safety copy.
- `AppContainer.restoreDatabase` rebinds DB/repository/importService/backup
  manager; Activity recreates to rebind Flows.
- CSV export/import for all 10 datasets with stable headers and business-code
  references; preview with `New`, `Update`, `Warning`, `Duplicate skip`,
  `Error`; pure-Kotlin `ImportRowValidator` + `ImportBatchState` for cross-row
  accumulation (sales, credits, allocations, refunds, application numbers,
  allotment ownership); warning rows import only after explicit Apply; error
  rows never import; updates by code (including Allotment) only when enabled.
- Settings: theme, scheduled local WorkManager backup to persisted SAF URI,
  last backup time/result, data summary, sample data, lookup management,
  danger-zone wipe with audit retention.
- `BackupWorker`: scheduled backup writes to persisted destination, logs
  `BACKUP`, records last result; failure records failure status and retries;
  missing destination fails. No INTERNET permission and no notification
  permission requested.
- In-app Help & Data Dictionary; USER_GUIDE and docs aligned with implementation.

## Release 1.0.0 components

- **Signing**: `app/build.gradle.kts` reads optional gitignored
  `keystore.properties`; release build is minified/shunk with R8 and
  `isDebuggable = false`; `app/proguard-rules.pro` keeps app/Worker entry points
  and enum values. Keystore and secrets live outside the repo; procedure in
  `docs/RELEASE_CHECKLIST.md`.
- **CI/CD**: `.github/workflows/android.yml` with jobs `unit-tests`
  (`testDebugUnitTest`, `lintDebug`, `assembleDebug`), `instrumented-tests`
  (API 35 emulator `connectedDebugAndroidTest`, now including `CoreFlowUiTest`)
  and `release` (runs on `master` as dry run and on `v*` tags to publish):
  signing config from secrets, `lintRelease`, `assembleRelease`,
  `apksigner`/`zipalign` verification, SHA-256, signed-APK emulator smoke test
  (`scripts/smoke_release_apk.sh`), GitHub Release assets
  `IPO-Manager-X.Y.Z.apk` + `SHA256SUMS.txt`.
- **Compose UI tests**: `CoreFlowUiTest` covers bottom navigation, IPO form
  save flow, sample data load, dashboard metrics, reconciliation and reports.
  Nav items have `nav-<label>` test tags. The suite caught and led to a fix
  in `AppNavHost.kt` (form-save navigation now runs on the main looper).
- **Release v1.0.0**: tag push builds and publishes the signed APK via GitHub
  Releases (no Play Store distribution).

## Verification status — CI, executed 2026-12-23 (run 51257090417, `7d4dd32`)

| Area | Result |
|---|---|
| `testDebugUnitTest` (CI) | **PASS** — 73 tests, 0 failures, 0 errors, 0 skipped |
| `lintDebug` (CI) | **PASS** — 0 errors, 19 warnings |
| `assembleDebug` (CI) | **PASS** |
| `connectedDebugAndroidTest` on API 35 Pixel 6 emulator (CI) | **PASS** — 14/14 tests: 8 `LedgerRepositoryTest`, 1 `BackupRestoreInstrumentedTest`, 2 `ImportServiceInstrumentedTest`, 3 `CoreFlowUiTest` |
| `lintRelease` (CI) | **PASS** |
| `assembleRelease` + `apksigner verify` + `zipalign -c 4` (CI) | **PASS** — signed V2 APK, certificate SHA-256 `a6e528dc…e8bc28` |
| Signed release APK emulator smoke test (CI) | **PASS** — installed, launched, Home rendered, no crash in logcat |
| Manual adb UI smoke on `emulator-5554` (2026-12-20, debug APK) | **PASS** — install/launch, bottom nav, More, Settings sample data, Dashboard metrics, Reconciliation ₹0.00, IPO add/edit (`IPO0003`) |
| SAF picker flows (backup/restore, CSV/PDF export, CSV import) | **NOT RUN** on device — checklist in `docs/RELEASE_CHECKLIST.md` §6 |
| WorkManager periodic scheduled backup | **NOT RUN** on device — worker compiles; needs device with persisted SAF URI, see checklist |

## Known gaps / open verification items

- Manual physical-device checks for SAF pickers (`.ipobak` backup/restore, CSV
  export/import, PDF export) and WorkManager scheduled backup execution/reboot
  persistence have not been executed; a step-by-step checklist is provided in
  `docs/RELEASE_CHECKLIST.md` §6. Core backup/restore bytes and real SQLite
  restore are verified by `BackupRestoreInstrumentedTest`; import/update/warning
  semantics by `ImportServiceInstrumentedTest`.
- Only schema v1 exists; no migration test applies yet.
- `lintDebug` reports 19 warnings (0 errors); `lintRelease` passes.

## Failed tests

None among executed tests.

## Unverified assumptions

All 27 Phase 0 assumptions A-01…A-27 are resolved against the workbook in
`docs/WORKBOOK_RECONCILIATION.md` §5 (none silently applied).
