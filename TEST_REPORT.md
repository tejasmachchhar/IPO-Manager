# Test Report

Only actually executed tests are recorded as PASS/FAIL. Planned or
compile-verified-only tests are recorded as NOT RUN with the reason.
Full plan: `docs/TESTING_STRATEGY.md`.

## Release 1.0.0 verification — CI, executed 2026-12-23

GitHub Actions run [`51257090417`](https://github.com/tejasmachchhar/IPO-Manager/actions/runs/51257090417)
on `master` commit `7d4dd32` (Ubuntu runner, Temurin JDK 17).

| Job | Result | Duration | Evidence |
|---|---|---|---|
| Unit tests, lint & debug build | **PASS** | 1m21s | 73 JVM tests, 0 failures (`testDebugUnitTest`); `lintDebug` — 0 errors, 19 warnings; `assembleDebug` succeeded |
| Instrumented & Compose UI tests (emulator) | **PASS** | 3m23s | 14 tests, 0 failures, 0 errors, 0 skipped on API 35 `google_apis` x86_64 Pixel 6 emulator |
| Signed release APK, smoke test & GitHub Release | **PASS** | 3m07s | `lintRelease` succeeded; signed minified release APK built; `apksigner verify` succeeded (V2 scheme); `zipalign -c 4` succeeded; release APK smoke test on emulator passed |

### 1. JVM unit/integration tests

Command (CI): `./gradlew :app:testDebugUnitTest --no-daemon --max-workers=2 --console=plain`
Result: **73 tests, 0 failures, 0 ignored** (same suites as the 2026-12-20
table below: `MoneyTest` 3, `FinancialEngineTest` 22, `ValidationEngineTest`
13, `SchemaSqlTest` 3, `CsvTest` 5, `BackupCodecTest` 7,
`ImportRowValidatorTest` 20).

### 2. Emulator instrumented & Compose UI tests

Command (CI): `./gradlew :app:connectedDebugAndroidTest --no-daemon --max-workers=2 --console=plain`
Emulator: API 35, `google_apis`, x86_64, Pixel 6 profile (`emulator-5554`).
Result: **14 tests, 0 failures, 0 errors, 0 skipped**.

| Class / test | Result | Coverage |
|---|---|---|
| `LedgerRepositoryTest` (8) | PASS | Same runtime coverage as 2026-12-20 table |
| `BackupRestoreInstrumentedTest` (1) | PASS | WAL checkpoint/backup, validation, restore with safety copy, reopen |
| `ImportServiceInstrumentedTest` (2) | PASS | Allotment update by code, duplicate allotment error, warning/error import semantics |
| `CoreFlowUiTest.bottomNavigationOpensCoreScreens` | PASS | Home → IPOs → Applications → Funds → More via bottom navigation; expected actions/headers appear on each screen |
| `CoreFlowUiTest.createIpoThroughForm` | PASS | IPOs → Add IPO form, enter name/price/lot, Save; `IPO0001` and saved name appear in list |
| `CoreFlowUiTest.sampleDataDashboardAndReconciliationAreHealthy` | PASS | More → Settings → Load sample data; dashboard shows 52,320.00 / +2,075.00 / 25,000.00; Reconciliation shows Reconciled ₹0.00; Reports opens Overview |

Issues found and fixed while getting the UI suite green:
- Compose test queries updated to inspect the unmerged semantics tree for
  Material 3 `ExtendedFloatingActionButton`/content descriptions; stable
  `nav-<label>` test tags added to `NavigationBarItem`s.
- Real app bug caught by `createIpoThroughForm`: `onSaved` called
  `nav.popBackStack()` after async Room work and could run off the main thread
  ("setCurrentState must be called on the main thread"). `AppNavHost.kt` now
  posts navigation to the main looper (`popBackOnMain`).
- Adaptive launcher icons gained `<monochrome>` entries, removing the two
  `MonochromeLauncherIcon` lint warnings.

### 3. Android lint

| Task | Result |
|---|---|
| `lintDebug` (CI) | **PASS** — 0 errors, 19 warnings (report downloaded from `lint-and-test-reports` artifact) |
| `lintRelease` (CI) | **PASS** — BUILD SUCCESSFUL |

### 4. Signed release APK build & verification (CI)

Steps executed on `master` (dry run; publishes nothing) and wired for `v*` tags:

- `app/proguard-rules.pro` applied with R8 (`isMinifyEnabled = true`,
  `isShrinkResources = true`, `isDebuggable = false`).
- `apksigner verify --verbose --print-certs`: **Verifies**; V2 scheme `true`;
  signer certificate SHA-256 digest
  `a6e528dc459b1d5578046e4e46198d4c7882ce8656269440c4e9709092e8bc28`.
- `zipalign -c 4`: passed.
- Dry-run artifact `IPO-Manager-1.0.0-master.apk` (2,012,030 bytes), SHA-256
  `e936d6b71cc34de9834b8c2d423a192a87b0a39400ed55269ba4d4031f7c8b89`.
  The tag run produces the same APK as `IPO-Manager-1.0.0.apk`; the published
  hash is on the GitHub Release.
- Release APK smoke test (`scripts/smoke_release_apk.sh`) on API 35 Pixel 6
  emulator: `adb install -r` → **Success**; `am start -W` launched
  `com.ipomanager.app/.MainActivity`; UI hierarchy contained "IPO Manager";
  process alive (pid 2075); no `FATAL EXCEPTION` / crash in logcat.

### 5. Not run / remaining verification limits (release 1.0.0)

| Area | Status | Reason |
|---|---|---|
| SAF document picker flows (manual backup/restore file, CSV export/import, PDF export, scheduled backup destination) | **NOT RUN** on device | System picker/UI flow needs a physical device; core backup/restore/import bytes are covered by instrumented tests. Checklist: `docs/RELEASE_CHECKLIST.md` §6 |
| WorkManager scheduled backup execution / reboot persistence | **NOT RUN** on device | Needs a device with persisted SAF URI permission. Checklist: `docs/RELEASE_CHECKLIST.md` §6 |
| Physical-device smoke of the release APK | **NOT RUN** | Emulator launch smoke passed in CI; manual checklist awaits a physical device |
| Room migration tests | **NOT RUN** | Only schema v1 exists; no migration applies yet |
| Play Store delivery | **NOT PLANNED** | Distribution is GitHub Releases APK |

## On-device verification — executed 2026-12-20

> Historical snapshot from the local `emulator-5554` session (debug APK).
> Items marked NOT COMPLETED / NOT RUN there were later addressed by the CI
> run above (lint, automated Compose UI tests, release APK). SAF/WorkManager
> manual checks remain not run.

### 1. JVM unit/integration tests

Command:
`./gradlew :app:testDebugUnitTest --console=plain --no-daemon --max-workers=1`
Result: **BUILD SUCCESSFUL — 73 tests, 0 failures, 0 errors, 0 skipped**
(log `/tmp/opencode/ipo-test7.log`; final build rerun
`/tmp/opencode/ipo-final-build.log` also succeeded with all tests up to date).

| Suite | Tests | Result | Notes |
|---|---|---|---|
| `MoneyTest` | 3 | PASS | HALF_UP rounding, Indian grouping, percentage/parse |
| `FinancialEngineTest` | 22 | PASS | Vectors A–K, status priority/IPO status, overrides, release rounding, free balance dates, FY boundaries, dashboard/reports, P&L, history |
| `ValidationEngineTest` | 13 | PASS | Rule codes/severities, clean ledger, duplicate app no., self allocation, friend funding action, negatives, allots, sales/credits, returns, refunds, unknown refs |
| `SchemaSqlTest` | 3 | PASS | Exported Room schema JSON + triggers executed on real SQLite via sqlite-jdbc: 13 tables, TEXT money columns, FK RESTRICT, unique allotment, append-only audit triggers |
| `CsvTest` | 5 | PASS | CSV parse/serialize/quoting/header handling |
| `BackupCodecTest` | 7 | PASS | `.ipobak` zip/manifest/checksum encode/decode, tamper/wrong-schema/row metadata failures |
| `ImportRowValidatorTest` | 20 | PASS | Overselling, update self-exclusion, cumulative sales/credits, warning/error classification, Self-app allocation, over-allocation/refund/credit, duplicate app numbers, lots/price rules, allotment overshares/Not-Allotted-after-sale, duplicate/update/move allotment checks, transfer time/sender, IPO date/price, code lookup |

### 2. On-device Android runtime tests

Command:
`./gradlew :app:connectedDebugAndroidTest --console=plain --no-daemon --max-workers=1`
Device: `emulator-5554` (Android SDK 37, 1080×2400).
Result: **BUILD SUCCESSFUL — 11 tests, 0 failures, 0 errors, 0 skipped**
(log `/tmp/opencode/ipo-connected5.log`; XML
`app/build/outputs/androidTest-results/connected/debug/TEST-emulator-5554 - 17-_app-.xml`).

| Class / test | Result | Coverage |
|---|---|---|
| `LedgerRepositoryTest` (8 tests) | PASS | Sequential business codes and audit trail; application validation and archive dependency blocking; allocation/refund overrides require reason and audit; unreferenced allocation allowed/audited; seeded lookups extend without duplicates; append-only audit (SQLite trigger); return validation/archive blockers; allotment/sale/credit hard blocks and dependency order |
| `BackupRestoreInstrumentedTest` (1 test) | PASS | Real on-device Room DB: WAL checkpoint + `.ipobak` creation, manifest row counts for all 13 tables, real SQLite validation, data mutation after backup, restore with safety copy replacing live DB, DB reopen/writability and sequence continuation after restore |
| `ImportServiceInstrumentedTest` (2 tests) | PASS | Allotment update by code works while duplicate allotment is an ERROR and skipped; WARNING allocation imports after Apply while ERROR zero-amount allocation is never imported |

Test-code corrections found during first on-device runs:
- The archive dependency test attempted to archive an application that still
  had its own allotment (expected block); corrected to assert the block, delete
  that allotment, then archive.
- The archived-sale snapshot assertion expected 1 active sale after archiving
  the only sale; corrected to expect 0.
- `BackupRestoreInstrumentedTest` method was changed to return `Unit` explicitly
  so JUnit4 could instantiate it on device.

### 3. On-device manual smoke via adb

Commands used included `adb install -r app-debug.apk`,
`am start -W com.ipomanager.app/.MainActivity`, `uiautomator dump`, and
`adb shell input` taps/text.

Verified:
- App installs, cold-launches (~2.2 s first launch), and renders Dashboard.
- Bottom navigation **Home / IPOs / Applications / Funds / More** works; More
  screen opens.
- Settings opens, **Load sample data** confirmation works, sample ledger loads.
- Dashboard reflects sample data: 2 IPOs, 2 non-draft applications (3 rows incl.
  draft), Total IPO investment ₹52,320.00, Refund pending ₹10,080.00,
  Shares allotted 40/40 sold, Net sale proceeds ₹12,155.00, Net realised P/L
  +₹2,075.00, Available with friend ₹25,000.00, 2 accounts.
- Applications list shows sample apps, status pills and refund pending.
- Reconciliation screen shows **Reconciled**, unexplained difference ₹0.00.
- IPO form: saved a new IPO (name, price max 150, lot size 10, blank dates)
  → IPO0003 created; opened detail and edit form, changed name to
  "UI Smoke IPO", saved and verified updated detail/list. No crash/logcat
  FATAL EXCEPTION observed during navigation.

Not covered by this manual smoke: SAF file picker create/open for backup and
batch import, persisted URI permission across reboot, WorkManager periodic
execution, all form input validation branches, PDF/CSV export file picker.

### 4. Build checks

| Command | Result |
|---|---|
| `./gradlew :app:testDebugUnitTest` | PASS — 73/73 tests |
| `./gradlew :app:compileDebugAndroidTestKotlin :app:assembleDebug` | PASS — debug APK assembled at `app/build/outputs/apk/debug/app-debug.apk` (~18.5 MB) |
| `./gradlew :app:connectedDebugAndroidTest` | PASS — 11/11 on-device tests |
| `:app:lintDebug` | NOT COMPLETED — two attempts were interrupted during `lintAnalyzeDebug` on this memory-constrained host; rerun on a host with sufficient memory |

### Notes on vectors

- Vector F assertion: workbook rule requires all allotted shares sold before
  status becomes Completed; with 68 shares held the app remains Allotted.
- Vector K (scenario K) asserts reconciliation difference ₹0.00 and statuses
  using the workbook partial-refund Refund Pending rule.
- Dashboard `Total IPO Investment` includes Draft applications unless the
  Dashboard Status filter excludes them (workbook `SUMIFS` on filter flag only).

### Hardening verified by JVM tests

- Import preview rejects overselling, duplicate application numbers within/
  across rows, shares allotted above applied, invalid/negative money/time,
  duplicate allotment for an application, and Not Allotted after sales.
- Warnings (over-allocation, over-credit, over-refund, Self-app allocation,
  unattributed allocation, non-Self sender, rejected app with allotment) are
  classified separately and cannot be imported as errors.
- Batch state accumulates same-file deltas for sales, credits, allocations,
  refunds, application numbers and allotment ownership/moves.
- Backup codec rejects tampered checksum, unsupported schema and row-count
  metadata mismatch; SQLite schema/trigger checks execute real SQLite SQL.

### Not run / remaining verification limits

| Area | Status | Reason |
|---|---|---|
| Automated Compose UI tests | NOT RUN (manual adb smoke only) | No Compose UI test suite added yet; core screens were manually exercised via adb/uiautomator above. |
| SAF document picker flows (backup/restore file, CSV export/import, PDF export, scheduled backup destination) | NOT RUN end-to-end via UI | Core backup/restore bytes + real DB were executed instrumented; provider picker and persisted URI permissions still need manual/UI verification. |
| WorkManager scheduled backup execution | NOT RUN on device | Worker compiles and scheduling UI exists; periodic run/reboot persistence not yet verified. |
| Room migration tests | NOT RUN | Only schema v1 exists; no migration yet. |
| Android lint | NOT COMPLETED | Interrupted during `lintAnalyzeDebug` on memory-constrained host. |
| Release APK | NOT BUILT | No release signing configured; debug APK only. |

## Phase 1 initial run — executed 2026-12-20

Command: `./gradlew :app:testDebugUnitTest --console=plain --no-daemon`
Result: **BUILD SUCCESSFUL — 41 tests, 0 failures, 0 errors, 0 skipped**
(Money 3, FinancialEngine 22, ValidationEngine 13, SchemaSql 3).
`compileDebugAndroidTestKotlin` passed, compiling 8 repository runtime tests
that could not run on this host/device.

## Phase 0 — design only

No production code existed; 0 tests executed.

## History

- 2026-12-19 — Phase 0: report initialized. 0 tests executed.
- 2026-12-20 — Phase 1: 41 JVM tests executed, all PASS; androidTest compiled,
  not executed on device (documented above).
- 2026-12-20 — Phases 2–7 hardening: CSV/backup/validator tests added; final
  run 73 JVM tests PASS; debug APK assembled.
- 2026-12-20 — On-device runtime verification with adb (`emulator-5554`):
  8 repository + 1 backup/restore + 2 import tests = 11/11 PASS; manual adb UI
  smoke (sample data, dashboard, reconciliation, IPO add/edit) PASS.
- 2026-12-23 — Release 1.0.0 CI verification (`51257090417`, commit `7d4dd32`):
  73 JVM tests PASS; `lintDebug` 0 errors/19 warnings; 14 emulator tests
  (11 runtime + 3 Compose UI) PASS; `lintRelease` PASS; signed release APK
  verified with `apksigner`/`zipalign` and smoke-tested on API 35 emulator.
  Manual SAF/WorkManager/PDF physical-device checks remain NOT RUN.
