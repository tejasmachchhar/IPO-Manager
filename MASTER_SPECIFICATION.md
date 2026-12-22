# Master Specification — IPO Manager (Native Android)

Status: **Phases 0–6 implemented; Phase 7 verification partial (debug APK
assembles, 73 JVM tests pass; on-device tests not yet executed).**
Last updated: 2026-12-20.

## 1. Objective

Convert the Excel-based IPO Manager into an offline-first native Android app
that reproduces all business functionality: multiple IPOs, accounts (self,
family, friend), applications, friend-fund transfers with one-to-many
allocations in both directions, refunds/unblocking, friend returns, allotments,
partial share sales, bank credits, exact fund reconciliation, P/L, reports,
history, audit trail, backup/restore, CSV/PDF export and CSV migration — with
financially correct arithmetic as the top priority.

The repository was empty at the start of Phase 0 (one empty commit). The
workbook was subsequently supplied and reconciled in
`docs/WORKBOOK_RECONCILIATION.md`.

## 2. Deliverable documents

| Document | Purpose |
|---|---|
| `MASTER_SPECIFICATION.md` | This file: scope, architecture, tech stack, screens, phases |
| `DATABASE_SCHEMA.md` | ER diagram, tables, types, constraints, indexes, migrations |
| `FINANCIAL_CALCULATIONS.md` | Every formula, status rule, report definition, test vectors |
| `BUSINESS_RULES.md` | Workflows, form behaviour, hard blocks/overrides, delete, import, backup, security |
| `docs/OPEN_QUESTIONS.md` | Assumptions/interpretations (A-01…A-27) awaiting confirmation |
| `docs/FIELD_MAPPING.md` | 21 Excel sheets → screens → tables → stored/calculated fields |
| `docs/TESTING_STRATEGY.md` | Test layers, tooling, case list, exit criteria |
| `IMPLEMENTATION_STATUS.md` | Phase-by-phase status after every phase |
| `TEST_REPORT.md` | Actually executed tests and results only |
| `CHANGELOG.md` | Changes per phase |
| `USER_GUIDE.md` | End-user help (also mirrored into in-app Guide) |

## 3. Technology stack (pinned; matches verified local toolchain)

| Concern | Choice |
|---|---|
| Language | Kotlin 2.0.21, JVM target 17 |
| Build | Gradle 8.9 (wrapper), AGP 8.7.3, KSP 2.0.21-1.0.28 |
| SDK | compileSdk 35, targetSdk 35, minSdk 26 |
| UI | Jetpack Compose (BOM 2024.12.01), Material 3, material-icons-extended |
| Navigation | Navigation Compose 2.8.5 |
| State | ViewModel + StateFlow, `collectAsStateWithLifecycle`, immutable UiState data classes |
| DB | Room 2.6.1 (runtime/ktx/compiler via KSP), schema export to `app/schemas/` |
| Prefs | DataStore Preferences 1.1.1 |
| Async | Kotlin Coroutines 1.9.0, Flow |
| Background | WorkManager 2.10.0 (optional scheduled local backup only) |
| Charts | Custom Compose `Canvas` (no third-party chart dependency) |
| PDF | `android.graphics.pdf.PdfDocument` |
| Files | Storage Access Framework (`ActivityResultContracts.OpenDocument/CreateDocument`, persisted URI for scheduled backup) |
| DI | Manual `AppContainer` + `ViewModelProvider.Factory` (no Hilt; keeps annotation processing light) |
| Tests | JUnit4, `kotlinx-coroutines-test`; pure-JVM domain tests; instrumented tests where an emulator/device is available |

A sibling project on this device builds with these exact versions and SDK, so
the toolchain is proven. First action of Phase 1 is a minimal build check
before writing domain code.

## 4. Architecture

Single `app` module with strict package boundaries (no cross-layer leaks):

```
com.ipomanager
├── domain/                      # pure Kotlin, NO Android imports (JVM-testable)
│   ├── model/                   # entities as domain models, enums, LedgerSnapshot
│   ├── calc/                    # FinancialEngine: IpoCalc, ApplicationCalc,
│   │                            #   SaleCalc, FriendPoolCalc, ReconciliationCalc,
│   │                            #   ReleaseAllocator, ReportCalc, DashboardCalc
│   ├── validation/              # ValidationEngine + rule definitions/severities
│   ├── money/                   # Money/MoneyMath (BigDecimal), rounding, IndianFormat, FyCalendar
│   └── rules/                   # hard-block/override rule metadata shared by forms & tests
├── data/
│   ├── local/                   # Room @Entity, @Dao, @Database, converters, migrations
│   ├── repository/              # repositories: Flow queries, transaction mutations, ID+audit
│   ├── csv/                     # CSV parse/serialize + ImportValidator/Importer
│   ├── backup/                  # BackupManager (snapshot, package, validate, restore)
│   ├── report/                  # PDF renderer, CSV report exporter
│   └── prefs/                   # DataStore settings
├── ui/
│   ├── theme/                   # Material 3 light/dark palettes, typography
│   ├── components/              # MoneyField, DateField, SearchableDropdown, StatusPill,
│   │                            #   SectionCard, EmptyState, MoneyText, DrillDownRow...
│   ├── navigation/              # Routes, bottom nav (Home, IPOs, Applications, Funds, More)
│   ├── home/                    # dashboard + pending actions
│   ├── ipo/  account/  app/     # masters + application list/detail/history
│   ├── funds/                   # transfers, allocations, refunds, returns, friend balance
│   ├── allotment/  sale/  credit/
│   ├── reports/                 # IPO/Account/P&L/History + export actions
│   ├── reconciliation/          # reconciliation statement + drill-downs
│   ├── audit/  settings/  help/  backup/
│   └── AppViewModelFactory.kt
├── platform/                    # AppContainer, IPOApplication, WorkManager worker, SAF helpers
└── MainActivity.kt
```

### Data flow
`Room DAO Flow` → `Repository` (raw active rows as Flow) → `UseCase/engine`
(pure combine: `LedgerSnapshot` → `CalculatedPortfolio` / `ValidationReport`) →
`ViewModel` (immutable `UiState` via `stateIn`) → Compose. Every financial
number on screen comes from the engine. Composables never compute money.

### Mutations
Repository methods run `db.withTransaction { allocate ID; validate hard rules
(and override flag/reason); insert/update/archive; write audit log }`.
All screens refresh automatically because they observe DAO Flows.

### Calculation scope
- Whole-ledger snapshot for dashboard, reports, reconciliation, validations.
- For a single application detail, the engine computes from that app's related
  rows plus its IPO/account; the same pure functions are used everywhere.

## 5. Navigation & screens

Bottom navigation: **Home · IPOs · Applications · Funds · More**

- **Home**: filters bar (collapsible chips/sheets), portfolio card grid
  (application metrics filter-sensitive; friend balances all-time, clearly
  labelled), "Current IPO activity" card, "Pending actions" list with counts
  that navigate to filtered record lists. Friend reconciliation warning card if
  difference ≠ 0.
- **IPOs**: searchable/filterable IPO list with status pills, P/L snapshot;
  IPO detail (header metrics, tabs: Overview/Applications/Sales/P&L) + Add/Edit
  form.
- **Applications**: list with filter sheet & search, status pills, pending
  badges; application detail (funding summary, allocations, refunds, allotment,
  sales, credits, validation list, active drill-downs) + Add/Edit form.
- **Funds**: tabs — Transfers · Allocations · Refunds · Returns. Header card:
  friend pool (received, returned, invested, blocked, refund pending, free
  balance, difference). FAB opens the form for the active tab.
- **More**: Accounts, Allotments, Share Sales, Bank Credits, Reports,
  Reconciliation, History, Settings, Help/Guide, Backup & Import, Audit Log.
- **Forms** (10 separate guided forms + masters), all full-screen routes with
  save/clear/cancel and live calculated preview: Add/Edit IPO, Account,
  Application, Record Transfer, Allocate Friend Funds, Record Refund, Record
  Return, Update Allotment, Record Share Sale, Record Bank Credit.
- **Reports**: IPO-wise, Account-wise, Monthly/FY P&L, History — filters,
  totals, row tap drill-down, CSV + PDF export.
- **Reconciliation**: friend fund statement (A…H buckets, difference), transfer
  reconciliation list (unused/pending/mismatch), negative balance warnings,
  drill-downs to underlying records.
- **Settings**: theme, lookups, data summary, sample data, backup schedule,
  danger zone; sub-pages Audit Log, Backup & Import.

## 6. UI/UX standards

Material 3, financial-app aesthetic (calm surfaces, clear hierarchy, numeric
emphasis, gain/loss colors used with text/sign as well as colour). Mobile-first;
responsive for small screens (vertical scroll, expandable cards, single column).
Money display: `₹14,986.00` in tables/details, compact `₹14,986` or Indian
grouped values in summary chips. Light and dark themes. Accessibility labels on
icon buttons, 48 dp touch targets, content descriptions on charts/badges.
Confirmation dialogs for destructive/override actions. Empty/loading/error
states with actionable text. Input vs calculated fields visually distinct
("Calculated" section, tonal container, no editable styling).

## 7. Excel sheet → Android mapping (summary)

See `docs/FIELD_MAPPING.md` for the full table. 21 sheets map onto: Dashboard
(Home), Entry Form (10 guided forms), 10 master/ledger screens, Reconciliation,
4 report screens, History, Settings, Audit Log, Guide, Data Dictionary.
No 21-screen mirror is built.

## 8. Phase plan, gates and dependencies

| Phase | Content | Exit gate |
|---|---|---|
| **0** | Architecture, ER diagram, field mapping, calculation spec, rules, assumptions, testing strategy, doc skeleton | **Done** (docs written). Await user review of A-items |
| **1** | Gradle project scaffold + minimal build check; domain models/enums/money utils; Room schema v1 + DAOs + converters + ID sequences; repositories with transactions + audit; FinancialEngine + ValidationEngine; **all JVM unit tests from §14 (A–K + extras)** | Core unit tests pass; schema exports; debug build compiles |
| **2** | IPO Master, Account Master, Application Master: list/detail/forms (Add/Edit/Archive/Restore/Search), live application calculation preview | Feature tests/instrumented check if device available; manual QA checklist |
| **3** | Fund transfers, allocations, refunds (pro-rata release), returns, friend pool + reconciliation screen, dedicated validation tests incl. E, H, I, K | Phase 3 domain tests pass; reconciliation = 0 on valid sets |
| **4** | Allotment, Share Sale, Bank Credit forms/screens, realised/unrealised P/L, credit status; tests F, G, J | Tests F/G/J pass |
| **5** | Dashboard, Pending actions, IPO/Account Reports, Monthly/FY P&L, History, filters, drill-downs, custom charts; tests A–K integration via engine snapshot | Report totals reconcile with engine tests |
| **6** | Audit Log UI, Backup/Restore + validation, CSV import (staged preview) + CSV export, PDF export, WorkManager optional backup, DB migration test harness | Backup/restore & import validation tests pass |
| **7** | Full QA: unit/integration/UI/performance/reconciliation; docs; release APK generation and install/launch check if device/emulator available | Release APK built; TEST_REPORT reflects executed tests only |

Dependency order for build work: money/utils → models → calc → validation →
schema/DAO → repositories → UI forms/lists → reports/dashboard → backup/import →
QA. Each phase updates `IMPLEMENTATION_STATUS.md`, `TEST_REPORT.md`,
`CHANGELOG.md`, `USER_GUIDE.md`.

**Release policy:** no release APK is generated until the financial engine
tests pass (Phase 1 gate) and the end-to-end reconciliation suite passes
(Phase 7).

## 9. Offline, privacy and security

- 100% offline operation; no INTERNET permission; no accounts, telemetry, ads or
  cloud services. Future sync would be an optional add-on.
- Local SQLite database in app-private storage. Android cloud auto-backup of the
  app database disabled at the manifest level to avoid unintended off-device
  copies of financial data (manual backup stays user-controlled).
- No secrets collected (no passwords, PINs, OTPs, full card/account numbers).
  Demat stored masked only.
- Backup/export files are created only at user-chosen SAF locations; import and
  restore always preview/validate before commit with a safety backup first.

## 10. Explicit non-goals for v1

- Cloud sync / multi-device / login.
- Live IPO feeds or market prices (CMP entered manually).
- Actual bank statement scraping/import (credits are recorded in the Bank Credit
  Ledger; CSV import of the 10 entities only).
- Multi-friend separate pools (single pooled friend balance per spec — A-02).
- Automatic deletion, auto-balancing, or auto-correction of inconsistent data.
