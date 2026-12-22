# Business Rules (Phase 0)

Operational rules for workflows, forms, validation handling, deletion, import,
backup and security. Calculation formulas live in `FINANCIAL_CALCULATIONS.md`;
entry-level interpretations are in `docs/OPEN_QUESTIONS.md`.

## 1. Global rules

1. All records belong to one local database; no login, no cloud, no network
   dependency for any feature. No INTERNET permission is requested.
2. Every financial figure is derived from stored facts by the calculation
   engine. No editable balance fields exist; no figure is hardcoded.
3. Never store or request bank passwords, UPI PINs, OTPs, card credentials or
   full account numbers. Demat ID is stored only masked as typed (e.g.
   `XXXX1234`). UPI ID is an identifier only.
4. All mutating operations are ACID transactions (record + ID allocation +
   audit log together). A failure rolls back everything.
5. Money is `BigDecimal` scale 2, `HALF_UP` rounding only where division occurs
   (A-22). No Float/Double in domain code.
6. Every save, update, archive/delete, restore, import and backup writes an
   `audit_logs` entry with before/after JSON and optional reason.
7. Archived (soft-deleted) records never contribute to any calculation or
   validation and are shown only when the "Archived" filter is enabled.

## 2. Unique IDs

- Generated inside the insert transaction from `id_sequences`, formatted as
  prefix + zero-padded counter (min 4 digits). Never reused, never edited.
- Imported CSV rows with an existing business code are treated as duplicates and
  must be explicitly skipped or updated (never auto-overwritten). Importing new
  codes advances the sequence beyond the highest numeric suffix.
- On restore, sequences are trusted from the backup but validated to be ≥ the
  maximum code suffix present.

## 3. Workflows

### 3.1 IPO
- Create/Edit: name, type, dates, price band, lot size, remarks, optional
  status override, CMP. Opening ≤ closing; all dates order-checked (warning if
  inconsistent, e.g. closing before opening → Action Required).
- IPO detail shows all calculated fields + tabs of its applications, sales,
  credits and P/L breakdown.
- Archive blocked while active applications reference the IPO.

### 3.2 Account
- Create/Edit fields per schema. Owner type Self/Friend drives fund
  classification. Account used in any active application, transfer, refund,
  return (received-in), or bank credit cannot be archived.
- Account detail shows account-wise report row + transaction lists.

### 3.3 Application
- Create: select IPO (searchable) and Account (searchable). Smart defaults:
  application date = today, method = SELF, lots = 1, stage = DRAFT, mandate =
  PENDING. Live calculated preview: IPO price, shares applied, application
  amount, mandate amount, linked friend funds, outstanding.
- Fields: price override, lots, stage, mandate status (independent fields),
  application number, UPI/payment ref, category, applied through, remarks.
- Validation on save:
  - Hard blocks: lots < 1 for non-draft, missing IPO/account, duplicate
    non-blank application number, application date invalid.
  - Warnings (confirm): application date outside IPO open–close window.
  - Financial consistency flags are shown but do not block saving a factual
    record; inconsistency is surfaced as validation status.
- Stage is manually progressed by the user (Draft → Submitted → Mandate
  Approved → Payment Pending → Allotment Pending / Rejected). Changing stage
  never creates financial records. Rejecting an application makes committed
  money refundable (A-07) and its missing refund shows as Refund Pending.
- Editing a financial field (lots, price override, method, mandate) recomputes
  everything downstream automatically (all derived, no stored balances).

### 3.4 Fund Transfer (money to friend)
- Fields per schema. Required: date, amount > 0, sender account (must exist),
  receiver. Sender account is expected to be SELF; choosing a FRIEND-owned
  account shows a warning confirm (flagged).
- Transfer can be partly or fully allocated across any number of applications;
  unused/overused derived as §4 of calculations. Negative unused = Mismatch.
- Archive: allowed only when no active allocation references it; otherwise list
  the dependent allocations and block.

### 3.5 Fund Allocation (mapping money to an application)
- Enter: application, amount, utilization date, optional source transfer
  (searchable list of transfers with unused amounts shown), remarks.
- Smart display: application amount, already linked, remaining needed, friend
  pool free balance, source transfer unused amount.
- If the selected application has `method = SELF`: **override required** with
  reason (recorded, flagged Mismatch). If running total linked exceeds the
  application amount: **override required** with reason. If source transfer's
  linked total would exceed the transfer amount: **override required** with
  reason. (A-24)
- Several allocations may map one transfer to many applications and many
  transfers to one application. Blank source transfer is allowed and shown as
  "Unattributed (pool)" with a PENDING info note.

### 3.6 Refund / Unblocking
- Enter: application, date, amount released, released-to account, reference,
  remarks.
- Smart display: application committed, actual debit, already released,
  eligible remaining, resulting refund pending and friend-pool/free-balance
  effect. Default released-to = application's account.
- Amount > currently eligible requires **explicit override with reason** (the
  reason is stored in audit; the record is flagged Mismatch) — spec 18.10.
- Never creates a transfer. For friend-funded apps the release increases friend
  pool availability via allocation release shares. For self apps it only
  reduces the application's outstanding/refund pending.
- Prevents nothing else; pending-result releases are allowed (reduce still
  blocked via outstanding).

### 3.7 Return (friend → me)
- Enter: request date, amount, status (Requested/Received), received date,
  optional source transfer (original), received-in account, UTR, remarks.
- Status REQUESTED: received date optional (hidden/disabled), no effect on any
  balance; shown as "Requested, not received".
- Status RECEIVED: received date required (hard block); received-in account
  optional per workbook (recommended; validated if present). Reduces friend pool
  free balance. If it makes the pool negative, the factual record is still
  saved (never blocks recording money actually received): pool shows negative
  and validation Mismatch.
- Updating Requested → Received requires date; audit records the change.

### 3.8 Allotment
- One per application (hard block on duplicate; unique index). Select
  application (searchable, showing shares applied, debit, committed).
- Fields: allotment date, result, shares allotted, price override, debit
  override, remarks. Live preview: allotment price, allotment amount, amount
  debited, should be unblocked, unblocked so far, refund still pending.
- Hard blocks: ALLOTTED with shares ≤ 0 or shares > shares applied; NOT_ALLOTTED
  with shares ≠ 0 (normalise to 0 in form); missing allotment date.
- Editing an existing allotment whose application already has sales: may not
  reduce allotted shares below total sold; may not switch to NOT_ALLOTTED while
  sales exist. Otherwise allowed (recomputes P/L and costs, audit recorded).
- Delete: only when no active sale exists for the application (hard delete,
  full previous values in audit). With sales → block and list them.

### 3.9 Share Sale
- Select application (searchable, only apps with an ALLOTTED allotment are
  offered for new sales; imported/legacy exceptions shown flagged).
- Live panel: IPO name, shares allotted, already sold, shares held, allotment
  cost (actual debit), CMP (if any), current cost per share.
- Fields: sale date, shares sold, selling price, brokerage/charges, remarks.
- Hard block: shares sold > shares held (A-15 / Test J). Charges ≥ 0, price > 0,
  shares > 0.
- Preview: gross sale, net sale, cost sold, gross P/L, net realised P/L,
  remaining shares, cost held, unrealised P/L if CMP.
- Archive: allowed only when no active bank credit references the sale.

### 3.10 Bank Credit
- Select sale (searchable, showing net sale, credited so far, pending), date,
  amount, credited account (searchable), UTR, remarks.
- Multiple credits per sale allowed (partial/full). Hard block: total credits
  for a sale would exceed net sale amount (MISMATCH prevented at entry; import
  allows flagged data). Amount > 0.
- A credit to a FRIEND-owned account immediately increases the friend pool;
  credits to SELF accounts do not. Credits never change P/L.

## 4. Forms — general UX rules

- One form per entity (no giant universal form). All forms implemented as
  full-screen destinations with a top app bar (Save, Clear/Reset, Cancel).
- Input fields: outlined Material 3 with labels; calculated fields shown in a
  visually distinct read-only summary section ("Calculated — not editable") and
  update live while typing.
- Searchable dropdowns for IPO, account, application, transfer, sale with
  type-ahead filtering on code/name/holder.
- Date fields use a date picker dialog; display `dd MMM yyyy`. Money fields use
  a decimal numeric keyboard and `₹` prefix; `en-IN` formatting on blur.
- **Clear** resets all inputs to defaults without deleting saved data.
- **Save** validates, runs transaction, shows snackbar with new business code,
  and navigates to the created record's detail (or stays if "Save & add
  another" is chosen for ledgers).
- Unsaved-changes back press asks for confirmation.
- Loading, empty, error and success states everywhere. Accessibility labels on
  icon buttons, minimum 48 dp touch targets, dynamic color optional, dark/light
  themes.

## 5. Validation handling & overrides

- Every list/detail shows a status pill: `OK`, `Reconciled`, `Pending`,
  `Action Required`, `Mismatch`, with the reason text (never only an icon).
- Hard blocks (form cannot save): per §3 plus positive-amount rules, invalid
  enums, duplicate allotment, duplicate application number, overselling,
  over-credit, Received return without date, missing required references,
  shares allotted > applied.
- Override-required (confirm dialog with mandatory reason, stored in audit and
  new_values; record remains flagged Mismatch): refund above eligible amount,
  allocation total above application amount, allocation on a Self application,
  transfer allocations above the transfer amount.
- Everything else that is inconsistent is recorded as-is from import and
  flagged. Nothing is auto-corrected, auto-deleted or hidden.
- Validation engine collapses per-record results to a single worst severity for
  the `Check`/Row Check columns.

## 6. Delete / archive rules

| Record | Action | Blocked when |
|---|---|---|
| IPO | Archive / Restore | any active application references it |
| Account | Archive / Restore | any active application, transfer (sender), refund (released-to), return (received-in), bank credit (credited-to) references it |
| Application | Archive / Restore | any active allocation, refund, allotment, or sale belongs to it |
| Transfer | Archive / Restore | any active allocation or received return references it |
| Allocation | Archive / Restore | — (no dependants) |
| Refund | Archive / Restore | — |
| Return | Archive / Restore | — |
| Allotment | Hard delete (audit keeps values) | any active sale exists for the application |
| Sale | Archive / Restore | any active bank credit references it |
| Bank credit | Archive / Restore | — |

- Confirmation dialog always states consequences (e.g. "Archiving this refund
  restores ₹X to the application's outstanding and friend pool").
- Blocked deletion lists the dependants with navigation links so the user can
  resolve them in dependency order.
- Audit actions: `CREATED`, `UPDATED`, `ARCHIVED`, `RESTORED`, `DELETED`
  (allotment), `BACKUP`, `RESTORE`, `IMPORT`, `OVERRIDE`.

## 7. Search & filters

- Global search (Home top bar / list screens): business IDs, IPO name/company,
  account holder/nickname, application number, UTR/reference, UPI reference.
- Application list filters: financial year, month, IPO, IPO type, account
  holder, method, stage, derived status, allotment result, pending flags
  (refund pending, credit pending, validation issue), archived.
- Dashboard filters: FY, month, IPO, IPO type, account holder, method,
  application status; friend balances stay all-time (A-19).
- All lists are lazy Compose lists backed by Flow-driven ViewModels.

## 8. CSV import

- Entry: More → Backup & Import → Import CSV. Supported datasets exactly in
  dependency order: IPO, Account, Application, Fund Transfer, Fund Allocation,
  Refund, Return, Allotment, Sale, Bank Credit. Headers documented per dataset
  (business-code references; money plain decimal; dates `YYYY-MM-DD`; time
  `HH:mm`).
- Two-step workflow per file: (1) parse into staging preview with per-row
  status: `New`, `Update` (only when "Update matching codes" is enabled),
  `Duplicate skip`, `Warning`, `Error` (reason); (2) user confirms with **Apply
  import**; New/Update/Warning rows are inserted/updated in a single transaction;
  results report counts (imported, skipped, failed) and audit entry `IMPORT`
  with batch summary including `warning_rows`.
- Error rows are shown with reasons and are **never imported**: missing/unknown
  references, invalid dates/numbers/enums, non-positive money/lots, duplicate
  code within file, duplicate application number, duplicate allotment for an
  application, overselling, shares allotted > applied, Not Allotted with
  existing sales, invalid time format, invalid dates/price ranges.
- Inconsistent-but-parseable rows are **Warnings** (over-allocation,
  over-credit, over-refund, allocation on Self application, unattributed
  allocation, non-Self transfer sender, rejected application with allotment,
  sale without Allotted allotment). They are imported only after explicit
  confirmation via Apply import and remain flagged by validation.
- Cross-row preview checks accumulate sales, credits, allocations, refunds,
  application numbers and allotment ownership within the same file, so splitting
  an excess across rows cannot bypass validation.
- Updating matching codes is keyed by business code and supports every dataset,
  including Allotment updates (same application allowed by code; moving/creating
  an allotment on an application that already has one remains an error). Toggling
  the update option or changing dataset clears the preview.
- Relationships resolve by business code (e.g. `IPO0001`, `ACC0001`), never by
  row order.
- Sample data option is separate and explicit (A-26).

## 9. Backup & Restore

- Manual **Backup**: checkpoints the SQLite WAL completely with
  `PRAGMA wal_checkpoint(TRUNCATE)` and refuses to package a partial snapshot
  (busy/incomplete checkpoint or remaining WAL frames), then packages the main
  database with metadata (`schemaVersion`, app version, createdAt, row counts
  for all 13 tables including `id_sequences`/`lookup_values`, SHA-256 checksum)
  through SAF `CreateDocument` (`.ipobak` zip). Success/failure reported in a
  dialog and persisted as last-backup result; audit action `BACKUP` with target
  display name.
- Manual **Restore**: pick file → validation runs **before** touching live data:
  archive readable, checksum matches, SQLite `integrity_check = ok`, expected
  tables present, `user_version` supported, `foreign_key_check` empty, row
  counts metadata present and matching, required append-only audit triggers
  present. On success show summary and explicit destructive confirmation; close
  DB (checkpointing WAL) and save a safety copy of the current main DB to app
  cache first; stage and atomically swap in the backup, delete stale WAL/SHM,
  reopen, audit `RESTORE`. On any failure, live DB is unchanged or restored from
  the safety copy and reopened, and specific reasons are shown. Seed callback
  ensures audit triggers exist on open.
- **CSV Export**: any report/list exports current rows via SAF
  `CreateDocument` (UTF-8 with header).
- **PDF Export**: IPO-wise, Account-wise, P&L, History and Dashboard reports
  rendered with `android.graphics.pdf.PdfDocument` (A4 portrait, title, period,
  generated timestamp, tables with Indian money formatting, page numbers),
  saved via SAF.
- **WorkManager**: optional periodic local backup (off by default, user picks
  frequency and a persisted SAF destination URI with persisted read/write
  permission; each run replaces that file with a validated backup and logs
  `BACKUP`; failures record a last-backup failure status shown in Settings and
  Backup and retry). No notification permission is requested and no cloud
  upload occurs.
- CSV/PDF/backup files contain sensitive financial data; no automatic sharing.

## 10. Audit log

- Append-only (DAO insert/read only + SQLite triggers). Entries: timestamp,
  action, entity type, record code, previous values JSON, new values JSON,
  reason.
- Logged: every create, update (with changed fields old→new), archive, restore,
  hard delete, override (with reason), CSV import (batch), backup, restore.
- Audit screen: newest first, filter by entity type, action, date range, text
  search on record code/reason; detail dialog shows formatted JSON diff.
  No edit/delete controls anywhere.

## 11. Settings

- Theme: system/light/dark (DataStore).
- Lookup lists (categories, platforms, transfer modes, banks) editable with
  add/deactivate/reorder; deactivating keeps existing record values valid.
- App info: schema version, record counts, last backup time, backup schedule.
- Load sample data (explicit confirmation; inserts a small clearly-labelled
  sample set only when confirmed).
- Danger zone: wipe all data (double confirmation + automatic backup prompt;
  audit recorded before clearing? — the wipe action is recorded in the new DB as
  `DATABASE_CLEARED` with row counts).

## 12. Reports & exports

- Reports hub: IPO-wise, Account-wise, P&L (monthly/FY/all-time), History.
  Every report shows its filter bar and totals row; tapping a row opens the
  underlying records (drill-down).
- Exports use the currently filtered rows and reflect the same engine values
  shown on screen.

## 13. Guide & Data Dictionary

- Help screens contain concise workflow instructions for a non-accountant
  (what each record means, in what order to enter things, how refunds differ
  from returns, how friend balance is derived) and a searchable field/formula
  glossary generated from the same definitions as `FINANCIAL_CALCULATIONS.md`.
