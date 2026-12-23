# Changelog

## [1.0.0] — 2026-12-23 — Production release

### Added
- Release signing config in `app/build.gradle.kts` from optional gitignored
  `keystore.properties`; release build is non-debuggable, minified and
  resource-shunk with R8; `app/proguard-rules.pro` keeps app/Worker entry
  points and enum values.
- GitHub Actions workflow `.github/workflows/android.yml`:
  - `unit-tests`: 73 JVM tests, `lintDebug`, `assembleDebug`, report artifacts;
  - `instrumented-tests`: API 35 Pixel 6 emulator `connectedDebugAndroidTest`;
  - `release`: dry run on `master` and publish on `v*` tags — writes signing
    config from secrets, runs `lintRelease`, builds signed APK, verifies with
    `apksigner`/`zipalign`, generates `SHA256SUMS.txt`, smoke-tests the signed
    APK on an emulator (`scripts/smoke_release_apk.sh`), uploads artifact and
    creates a GitHub Release with APK + checksum.
- Compose UI smoke tests `CoreFlowUiTest` (bottom navigation, IPO form save,
  sample data dashboard/reconciliation/reports) and `nav-<label>` test tags in
  `AppNavHost.kt`; `AppTextField` test tags for form testing.
- `<monochrome>` adaptive launcher icons.
- `docs/RELEASE_CHECKLIST.md` covering signing/keystore, secrets, CI pipeline,
  tag/release procedure, artifact verification, debug→release migration caveat
  and a manual physical-device smoke checklist (SAF/WorkManager/PDF).

### Fixed
- Form-save callbacks (`onSaved`) now navigate via the main looper
  (`popBackOnMain` in `AppNavHost.kt`), fixing possible off-main-thread
  navigation lifecycle updates caught by the Compose UI test.

### Verification (CI run 51257090417 on `master` `7d4dd32`)
- `testDebugUnitTest` — 73/73 PASS.
- `lintDebug` — PASS (0 errors, 19 warnings); `lintRelease` — PASS.
- Emulator API 35 suite — 14/14 PASS (11 runtime + 3 Compose UI).
- Signed release APK built, `apksigner` V2 verified, `zipalign -c 4` passed,
  and the signed APK installed/launched/rendered Home without crashes on the
  emulator.
- Manual SAF/WorkManager/PDF physical-device checks remain NOT RUN (see
  `docs/RELEASE_CHECKLIST.md` §6).

## [Phase 0] — 2026-12-19 — Requirements & architecture (design only)

### Added
- `MASTER_SPECIFICATION.md` — scope, architecture, stack, package layout,
  navigation/screens, phase plan, offline/security rules.
- `DATABASE_SCHEMA.md` — ER diagram, 12-table schema v1, types (BigDecimal as
  canonical decimal text), constraints, indexes, ID sequences, migrations,
  audit immutability.
- `FINANCIAL_CALCULATIONS.md` — every derived field, rounding policy, fund
  release attribution algorithm, friend pool & reconciliation equation,
  allotment/sales/credit formulas, reports, dashboard, validation rules, test
  vectors.
- `BUSINESS_RULES.md` — workflows, form behaviours, hard blocks vs overrides,
  archive rules, CSV import, backup/restore, audit, settings.
- `docs/OPEN_QUESTIONS.md` — 27 working assumptions A-01…A-27 awaiting
  confirmation (includes "no workbook supplied" finding).
- `docs/FIELD_MAPPING.md` — 21 Excel sheets → Android screens → tables/columns;
  stored vs calculated fields; ID prefixes.
- `docs/TESTING_STRATEGY.md` — six test layers, mandatory vectors, phase gates.
- `IMPLEMENTATION_STATUS.md`, `TEST_REPORT.md`, `USER_GUIDE.md`, `README.md`.

### Notes
- No production code, Gradle project or tests exist yet.
- No workbook file was found in the repository/environment (A-01).
- No tests executed.

## [Phase 1] — 2026-12-20 — Scaffold, domain engine, Room schema & repositories

### Added
- Gradle Android project (AGP 8.7.3, Kotlin 2.0.21, KSP 2.0.21-1.0.28,
  Room 2.6.1, SDK 35/min 26).
- `domain/model/Models.kt`: 10 entities, enums (workbook-reconciled),
  `LedgerSnapshot.activeOnly()`.
- `domain/money/Money.kt`: BigDecimal helpers and Indian ₹ formatting.
- `domain/calc/FinancialEngine.kt`: full workbook calculation engine,
  `ReleaseCalculator` (largest-remainder paise release shares),
  `FinancialCalendar`, reports, dashboard, P&L, reconciliation.
- `domain/calc/ValidationEngine.kt`: per-record and pool validation codes.
- Room v1 data layer (`data/local`): 13 entities, 4 DAOs, converters,
  `AppDatabase` with seed callback, append-only audit triggers, exported schema.
- `data/repository/LedgerRepository.kt`: transactional CRUD + archive/restore/
  delete, ID sequence allocation, hard blocks, override reasons, audit JSON,
  active snapshot Flow; lookups/sequence helpers.
- Unit tests: `MoneyTest` (3), `FinancialEngineTest` (22),
  `ValidationEngineTest` (13), `SchemaSqlTest` (3, SQLite schema/trigger check).
- Instrumented tests written: `androidTest/.../LedgerRepositoryTest.kt` (8);
  compile-verified only (no device/emulator available; Robolectric cannot run
  on this aarch64 host).

### Changed
- `IMPLEMENTATION_STATUS.md`, `TEST_REPORT.md` updated with executed results
  and unexecuted L3 limitation.
- Workbook reconciliation decisions applied to calculation/schema/spec docs.

### Verification
- `./gradlew :app:testDebugUnitTest` — 41/41 PASS.
- `./gradlew :app:compileDebugAndroidTestKotlin` — PASS.

## [Phases 2–6] — 2026-12-20 — Full app implementation

### Added
- Material 3 theme, bottom navigation, app scaffold, navigation graph and
  ViewModel/AppContainer wiring.
- Home dashboard with filters, metrics, friend pool, IPO cards, attention list.
- IPO, Account and Application list/detail/form screens with live calculation
  previews, searchable pickers, date pickers and validation/override flows.
- Friend fund screens: Fund Transfer, Fund Allocation, Refund and Return.
- Allotment, Sale and Bank Credit screens, including hard-delete of allotment
  blocked by active sales, overselling blocks and sale-date P/L.
- Reconciliation screen, Reports screen (Overview, P&L with FY selector,
  IPO-wise, Account-wise, History), custom Canvas bar charts, CSV and
  `PdfDocument` PDF export through SAF.
- Audit Log screen; Help screen with User Guide and Data Dictionary.
- Backup & Import screen: `.ipobak` manual backup, validated restore with
  safety copy, CSV export and two-step import preview/apply.
- Settings screen: theme, optional scheduled local backup (WorkManager to
  persisted SAF URI), last backup status, data summary, sample data, lookup
  management and danger-zone wipe.
- Pure-Kotlin `ImportRowValidator` + `ImportBatchState` with warning/error
  separation and cross-row accumulation; `ImportRowStatus.WARNING` UI.
- `BackupWorker` scheduled backup with last-result status and retry.

### Changed / hardened
- Backup snapshot uses WAL `PRAGMA wal_checkpoint(TRUNCATE)` and refuses an
  incomplete/busy checkpoint; backup validation checks all 13 table counts,
  metadata completeness and required append-only audit triggers.
- Restore closes DB (checkpointing WAL), saves a safety copy, stages/atomically
  swaps database and reopens; failures restore the safety copy. Activity
  recreates and Flows rebind after restore. `onOpen` ensures audit triggers.
- CSV import now excludes ERROR rows from import, allows WARNING rows only on
  explicit Apply, accumulates cross-row sales/credits/allocations/refunds and
  supports updating Allotment rows by code while enforcing one allotment per
  application. Toggling "Update matching codes" clears preview.
- MainViewModel `today` flow refreshes on Activity resume.
- Return received-in account made optional/recommended (Received date still
  required) and docs aligned.
- Help/User Guide updated for warning-row semantics, backup checkpoint/status
  and all feature workflows.

### Verification
- `./gradlew :app:testDebugUnitTest` — 73/73 PASS (added Csv/BackupCodec/
  ImportRowValidator suites; 0 failures).
- `./gradlew :app:compileDebugAndroidTestKotlin :app:assembleDebug` — PASS;
  debug APK ~18 MB.
- Debug only, no release APK at that stage.


## [Phase 7 on-device verification] — 2026-12-20

### Added
- `BackupRestoreInstrumentedTest`: real Room database on device — WAL
  checkpoint backup, manifest row counts for all 13 tables, `.ipobak` validation,
  post-backup mutation, restore with safety copy, database reopen and sequence
  continuation.
- `ImportServiceInstrumentedTest`: on-device allotment update by code vs
  duplicate-allotment ERROR; WARNING allocation imported only after Apply;
  ERROR zero-amount allocation never imported.

### Fixed
- `LedgerRepositoryTest` archive-dependency assertion now checks the blocked
  application's own allotment before deleting it and archiving.
- `LedgerRepositoryTest` archived-sale snapshot expects 0 active sales after
  archiving the only sale.
- `BackupRestoreInstrumentedTest` test method returns `Unit` for JUnit4 runner
  compatibility.

### Verification
- `./gradlew :app:connectedDebugAndroidTest` on `emulator-5554`: **11/11 PASS**
  (8 repository + 1 backup/restore + 2 import runtime tests), log
  `/tmp/opencode/ipo-connected5.log`.
- Manual adb UI smoke: install/launch, bottom navigation, More, Settings,
  sample data load, Dashboard sample metrics, Applications list, Reconciliation
  balanced ₹0.00, IPO add (`IPO0003`) and edit. No crash during smoke.
- 73 JVM tests still PASS; debug APK still assembles (~18.5 MB).
- Android lint attempted twice but interrupted during `lintAnalyzeDebug` on the
  memory-constrained host; automated Compose UI tests, SAF picker UI flows and
  WorkManager periodic execution remain unverified. Debug APK only; no release
  APK or signing yet.
