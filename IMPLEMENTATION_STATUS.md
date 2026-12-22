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
| 7 | Final QA, release APK | **PARTIAL** — debug APK assembles; 73 JVM tests + 11 on-device instrumented tests pass; manual adb UI smoke pass; lint, SAF picker/WorkManager manual checks, automated Compose UI tests and release APK remain |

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

## Verification status (executed on 2026-12-20)

| Area | Result |
|---|---|
| `./gradlew :app:testDebugUnitTest --console=plain --no-daemon --max-workers=1` | **PASS** — 73 tests, 0 failures, 0 errors, 0 skipped |
| `MoneyTest` (3) | PASS |
| `FinancialEngineTest` (22) | PASS — workbook vectors, statuses, overrides, release rounding, reports, P&L, history |
| `ValidationEngineTest` (13) | PASS |
| `SchemaSqlTest` (3, real SQLite via sqlite-jdbc) | PASS — 13 tables, TEXT money, FK RESTRICT, unique allotment, audit append-only triggers |
| `CsvTest` (5) | PASS |
| `BackupCodecTest` (7) | PASS |
| `ImportRowValidatorTest` (20) | PASS — overselling, batch accumulation, duplicates, warnings/errors, allotment update/move, money/time/date rules |
| `./gradlew :app:compileDebugAndroidTestKotlin :app:assembleDebug` | PASS — debug APK `app/build/outputs/apk/debug/app-debug.apk` (~18.5 MB) |
| `./gradlew :app:connectedDebugAndroidTest` on `emulator-5554` | **PASS** — 11/11 runtime tests (8 `LedgerRepositoryTest`, 1 `BackupRestoreInstrumentedTest`, 2 `ImportServiceInstrumentedTest`) |
| Manual adb UI smoke on `emulator-5554` | **PASS** — install/launch, bottom nav, More, Settings sample data, Dashboard metrics, Reconciliation ₹0.00, IPO add/edit (`IPO0003`) |
| Android lint | NOT COMPLETED — interrupted during `lintAnalyzeDebug` on memory-constrained host |
| Automated Compose UI tests | NOT RUN — manual adb smoke only |
| SAF picker / WorkManager periodic backup UI flows | NOT RUN end-to-end — core backup/restore/import bytes verified instrumented |
| Release APK | Not built — only debug APK; release signing and remaining manual/runtime checks pending |

## Known gaps / open verification items

- Automated Compose UI tests and full UI runtime/accessibility checks have not
  been added; manual adb smoke covered navigation, sample data, dashboard,
  reconciliation and IPO add/edit.
- SAF document picker flows (manual backup/restore file, CSV/PDF export, CSV
  import file, scheduled backup destination) and WorkManager periodic backup
  execution/reboot persistence still need manual/UI on-device verification.
  The underlying backup/restore bytes and real SQLite restore were executed by
  `BackupRestoreInstrumentedTest`; import/update/warning semantics were executed
  by `ImportServiceInstrumentedTest`.
- Android lint has not completed on this memory-constrained host.
- Only schema v1 exists; no migration test applies yet.
- No release signing configured; debug APK only.

## Failed tests

None among executed tests.

## Unverified assumptions

All 27 Phase 0 assumptions A-01…A-27 are resolved against the workbook in
`docs/WORKBOOK_RECONCILIATION.md` §5 (none silently applied).
