# IPO Manager — User Guide

This guide matches the offline Android app and the in-app **More → Help → Guide**
tab. IPO Manager stores all data in a local SQLite database on your phone and
requires no login, internet connection, cloud service or analytics. The app
requests **no INTERNET permission**. Never store bank passwords, UPI PINs, OTPs,
card numbers or full account numbers; only a masked Demat ID is supported.

## 1. Quick start

1. Open **More → Accounts** and add an account for yourself (**Owner type
   Self**). If a friend funds IPO applications, add an account for the friend
   (**Owner type Friend**) as well.
2. Open **IPOs** and add the IPO with its price band, lot size, dates and
   optional final issue price / maximum investment.
3. Add an **Application** choosing the IPO, account, funding method (**Self
   funded** or **Friend funded**), number of lots and application stage.
4. For friend-funded applications, record a **Fund Transfer** from your Self
   account to the friend, then allocate that transfer's money to the
   application in **Funds → Allocations**.
5. After the allotment date, record the **Allotment** result: Allotted with
   shares allotted (and optional actual-debit override) or Not Allotted.
6. Record **Refunds** actually released back from an application in **Funds →
   Refunds**.
7. For shares that are sold, record a **Sale** and then the **Bank Credit**
   actually received against that sale.

The bottom navigation is **Home · IPOs · Applications · Funds · More**. All
forms open full-screen with live calculated previews, searchable dropdowns,
date pickers and inline validation.

## 2. Home dashboard

The Home screen shows active-record counts, financial highlights, friend pool
status, upcoming/allotted IPO cards and applications needing attention. Tapping
a card or row opens the related detail screen. Use the filter sheet to filter
by financial year, month, IPO, IPO type, account holder, funding method,
application status and IPO mainboard/SME. Friend pool balances are always
all-time and are not changed by the dashboard period filter.

Key dashboard definitions:

- **Total IPO Investment** sums application amounts of the filtered
  applications, including Draft applications unless the selected status filter
  excludes Drafts.
- **Total Applications** excludes Draft applications.
- **Active Applications** are applications with quantity/applied flag set,
  no allotment result yet, and stage not Draft or Rejected.
- **IPOs Allotted** counts distinct IPOs having at least one filtered
  application whose allotment result is Allotted.
- **IPO status** is derived from dates, results and overrides: Upcoming, Open,
  Closed, Allotment Pending, Allotted, Not Allotted, Listed, Completed.

## 3. Accounts

**Accounts** stores your Self accounts, family accounts and friend accounts.
Fields include holder name, nickname, owner type, bank name, masked Demat ID,
UPI ID, application platform, status (Active / Inactive / Closed) and remarks.
Owner type drives friend-pool accounting: only **Self** accounts are expected
as transfer senders, and only **Friend** accounts feed friend-owned sale
credits.

An account can be archived/restored, but archiving is blocked while active
applications, transfers (as sender), refunds (released-to), returns
(received-in) or bank credits (credited-to) reference it. Archived records keep
their codes and links but are excluded from calculations and new links.

## 4. IPOs

Add an IPO with name, company name, IPO type (Mainboard or SME), open/close/
allotment/listing dates, price minimum/maximum, final issue price, lot size,
maximum investment, listing price, current market price (CMP), optional status
override and remarks.

- Price used for an application is the application price override, otherwise
  the IPO final issue price, otherwise IPO price maximum.
- Application shares = lots × IPO lot size.
- Application amount = shares applied × price used, rounded to two decimals.
- Current market price is used for unrealised profit/loss.
- Archive is blocked while any active application references the IPO.

The IPO detail screen shows applications, allotment/sale totals, investment,
net sale value, bank credits, realised and unrealised P/L, and issue timeline.

## 5. Applications

An application links one IPO and one account. Fields include application date,
application number, UPI/payment reference, category, applied-through source,
funding method (**Self** or **Friend**), price override, lots, application stage,
mandate status and remarks.

Stages: `Draft`, `Submitted`, `Payment Pending`, `Mandate Approved`,
`Application Confirmed`, `Rejected`. Mandate status: `Pending`, `Approved`,
`Rejected`, `Not Required`.

Rules and calculations:

- Application amount = lots × lot size × price used.
- For a **Friend** application, committed money is the total linked friend-fund
  allocations.
- For a **Self** application, committed money is the application amount when
  mandate status is `Approved`, otherwise zero.
- Mandate amount = application amount when mandate is Approved, otherwise zero.
- Non-draft applications require at least one lot; duplicate application numbers
  are rejected/flagged as specified by validation.
- Application date outside the IPO bidding window is warned, not silently
  blocked.

Derived application status:

- Stage `Rejected` with refund pending > 0 → `Refund Pending`; otherwise
  `Rejected`.
- With no allotment result: `Draft` if stage is Draft; `Allotment Pending` if
  today is on/after the IPO allotment date; otherwise the stage-mapped status.
- Refund pending > 0 → `Refund Pending`.
- Result `Not Allotted` → `Refund Received` if any refund was released, else
  `Not Allotted`.
- Result `Allotted` → `Completed` only when shares are allotted, shares held are
  zero (all allotted shares sold) and sale credit pending is zero; otherwise
  `Allotted`.

Archiving an application is blocked while active allocations, refunds, an
allotment or active sales belong to it.

## 6. Friend funds: transfers, allocations and the pool

### Fund Transfers

Record money sent to a friend: transaction date and time, amount, sender
account, receiver, transfer mode, UTR/reference, purpose and remarks. The sender
is normally a Self account; a non-Self sender is allowed only with a written
override reason and remains flagged.

A transfer can be allocated across several applications. Allocating more than
the transfer amount requires an explicit override reason. Amounts already
allocated reduce the transfer's unallocated balance; they are not double-counted
as spending.

### Fund Allocations

An allocation links an allocation amount to an application and, optionally, to
a source transfer. Both directions are supported:

- one transfer → many applications;
- one application → contributions from many transfers;
- an allocation without a source transfer represents an unattributed pool
  allocation and is flagged.

Allocating to a **Self** application or allocating above the application amount
requires an explicit override reason. Overrides are stored in the audit log and
the entry stays flagged as a mismatch until corrected.

### Free balance and refunds

**Friend free balance** is:

> Transfers sent by you + Sale proceeds credited into friend-owned accounts
> − (invested in allotted shares + blocked in active applications
> + refunds pending release + returns actually received)

A transfer increases money sent to the friend; it is not an expense by itself.
Blocked money is not spending. Allocated money that is not yet used by an
allotted result remains blocked until a refund is released or the application
completes.

**Refund**: record the actual amount released and the account it was released
to. A refund reduces the application's linked committed funds and releases
linked allocations proportionally across all allocations for that application.
The release calculation uses exact paise with largest-remainder attribution
across allocations (tie-break by allocation code), so the sum of releases always
equals the release total exactly. Refunding above the eligible amount requires
an override reason. A refund is not a new transfer and does not change transfer
totals.

**Return**: money returned by the friend to you. Status is `Requested`,
`Received` or `Cancelled`.

- Requested returns are informational and do not change any balance or reduce
  the amount owed by the friend.
- Only `Received` returns reduce the friend balance. Received requires a
  received date.
- The received-in account is optional/recommended; a source transfer link is
  optional.
- Cancelled returns have no balance effect.

Returns are separate from refunds: a refund is money coming back from the IPO
system to the funding account; a return is money coming back from the friend to
you.

## 7. Allotment

Record one allotment per application: date, result (`Allotted` or
`Not Allotted`), shares allotted, optional allotment price override and optional
actual debit override. Only one allotment per application is allowed.

- Actual debit = shares allotted × price used (allotment price override,
  application price override / IPO final price / max price), or the debit
  override when supplied.
- Cost of shares sold = actual debit × shares sold ÷ shares allotted, rounded to
  two decimals.
- Cost of shares held = actual debit × shares held ÷ shares allotted, rounded to
  two decimals.
- Allotment investment counts on the allotment date in P/L and reports.

Allotments are the only hard-deleted record. Delete is blocked while active
sales exist for the application; deletion is recorded in the append-only audit
log. Archiving/reactivating uses restore for other record types.

## 8. Sales and bank credits

### Share sales

A sale records application, sale date, shares sold, selling price per share,
charges and remarks.

- Shares sold cannot exceed shares held; overselling is blocked.
- Gross sale value = shares sold × selling price.
- Net sale value = gross sale value − charges.
- Realised P/L = net sale value − cost of shares sold, recognised on the
  **sale date**, not the bank-credit date.
- Partial sales are supported; remaining shares and cost held are recalculated.
- Archiving a sale is blocked while active bank credits reference it.

### Bank credits

A bank credit records actual money received against a sale: sale, credit date,
amount credited, receiving account, UTR/reference and remarks.

- Total credits against a sale should not exceed net sale value (excess is
  flagged / requires correction; import treats it as a warning row).
- Credits into Friend-owned accounts feed the friend pool and reduce sale-credit
  pending.
- Bank credits never change the timing or amount of realised P/L.

## 9. Reconciliation and validation

**More → Reconciliation** shows the friend-fund equation, IPO, account and
application integrity checks with statuses **OK**, **Reconciled**, **Pending**,
**Action Required** and **Mismatch**. A reconciled pool shows a zero difference.
When a difference is not zero, review the listed rows (unattributed
allocations, excess allocations/refunds/credits, pending refunds, pending sale
credits, missing links, duplicate application numbers, etc.) in dependency
order: IPO → Account → Application → Transfer → Allocation → Return/Refund →
Allotment → Sale → Bank Credit.

Every list/detail row shows a status pill with reason text. Validation issues
are never auto-corrected, auto-deleted or hidden. Inconsistent entries remain
visible and flagged until you edit them.

Hard blocks prevent saving clearly invalid data (missing references, invalid
amounts/dates, duplicate allotment, duplicate application number, overselling,
shares allotted > shares applied, etc.). Override-required actions (allocating
to a Self application, allocating above application amount, transfer
over-allocation, refund above eligible) need a written reason in a confirmation
dialog; the reason is stored in the audit log and the record remains flagged.

Archive/restore confirmation explains consequences and dependency blocks.
Restoring brings the record back immediately. Use **More → Audit Log** to review
the immutable history of creations, updates, archives, restores, deletes,
overrides, imports, backups, restores and database clears. Audit entries are
append-only and protected by SQLite triggers.

## 10. Reports, P&L, history and exports

**More → Reports** has five tabs:

1. **Overview** — all-time summary, net realised P/L by IPO bar chart, and
   investment vs sale proceeds per IPO.
2. **P & L** — choose a financial year (April–March). Monthly investment counts
   on allotment date; net sale value, cost of shares sold and net realised P/L
   count on sale date; bank credits count on credit date. Totals are shown at
   the bottom. P/L timing is never moved to the bank credit date.
3. **IPO-wise** — per-IPO application counts, allotted/not allotted counts,
   shares allotted/sold, investment, net sale value, credits, realised P/L,
   unrealised P/L at CMP and refund pending.
4. **Account-wise** — per-account applications, successful/unsuccessful counts,
   allotment ratio, investment, still blocked, actual debit, refunds released,
   bank credits and net realised P/L.
5. **History** — filter by financial year, funding method and result
   (Awaited/Allotted/Not Allotted), with full per-application details.

Each report/list can export **CSV** (UTF-8 with header) and **PDF** (A4 portrait,
generated locally with `PdfDocument`) through Android's system file picker
(SAF). Exported files stay wherever you choose; the app never uploads them.

Other useful calculations:

- Unrealised P/L = shares held × current market price − cost of shares held
  (uses IPO CMP where available).
- Average selling price = total net sale value ÷ total shares sold (where
  available).
- Return on cost of shares sold = net realised P/L ÷ cost of shares sold as a
  percentage with two decimals.

## 11. Backup, restore and CSV import/export

Open **More → Backup & Import**.

### Local backup

**Create backup file…** writes one `.ipobak` file containing the SQLite
database plus a manifest with schema version, app version, timestamp, row counts
for all 13 tables and a SHA-256 checksum. Before packaging, the app checkpoints
the SQLite WAL completely (`PRAGMA wal_checkpoint(TRUNCATE)`); if the database
is busy or the checkpoint is incomplete, the backup fails and can be retried
rather than producing a partial snapshot. Keep backups in a location you
control (Documents, SD card, USB drive). The last backup time and result are
shown in Backup and Settings.

### Restore

Choosing a backup runs validation **before** live data is touched: ZIP/
structure validation, manifest/checksum, schema version compatibility, SQLite
`integrity_check`, `foreign_key_check`, expected tables, row counts matching
metadata and required append-only audit triggers. If valid, the app shows a
summary and asks for explicit destructive confirmation. It then closes the live
database (checkpointing WAL), saves a safety copy of the current database to
app cache, stages and swaps in the backup, reopens the database and reloads the
UI. On any failure the live database is unchanged or restored from the safety
copy, and specific reasons are shown.

### CSV export

Pick a dataset, then **Export CSV…**: IPO, Account, Application, Fund Transfer,
Fund Allocation, Refund, Return, Allotment, Sale, Bank Credit. Export includes
active and archived rows with stable headers, business codes and referenced
record codes. Import datasets in dependency order: IPO → Account → Application
→ Transfer → Allocation → Refund → Return → Allotment → Sale → Bank Credit.

### CSV import

Choose a dataset, decide whether **Update matching codes** is on, then **Import
CSV…**. Import is always two-step:

1. **Preview** parses and validates every row without changing data. Each row
   is one of:
   - **New** — valid new row (blank code gets next sequential code).
   - **Update** — existing code will be updated (only when Update matching
     codes is enabled; otherwise existing codes are skipped).
   - **Warning** — parseable but inconsistent (for example over-allocation,
     over-credit, over-refund, Self-application allocation, missing source
     transfer, non-Self sender, rejected application with allotment). Warnings
     are imported only after you press Apply import and remain flagged by
     validation.
   - **Duplicate skip** — existing code skipped because updates are off.
   - **Error** — invalid date/number/enum, missing/unknown reference, duplicate
     code within file, duplicate application number, duplicate allotment,
     overselling, shares allotted > applied, invalid non-positive amounts,
     Not Allotted with existing sales, etc. Error rows are never imported.
2. **Apply import** imports all New/Update/Warning rows in one transaction with
   per-row audit entries and one batch `IMPORT` audit summary (including
   imported/skipped/failed and warning row counts). Any failure rolls the
   whole batch back. Cross-row checks accumulate sales, credits, allocations,
   refunds and allotments within the same preview file so splitting an
   over-allocation across rows cannot bypass checks.

Toggling **Update matching codes** or changing dataset clears the preview so
stale decisions cannot be applied. Updating includes Allotment rows by code,
while still enforcing one allotment per application.

## 12. Settings, lookups, sample data and help

**More → Settings** contains:

- **Theme**: System / Light / Dark (Material 3).
- **Scheduled local backup (optional)**: Off / Daily / Weekly / Monthly. You
  pick a SAF destination file once; the app persists the URI permission and
  schedules periodic local work with WorkManager (no internet). Each run
  replaces that chosen file with a fresh validated `.ipobak`. The last backup
  time and result (including failure reason) appear in Settings and Backup.
  No notification permission is requested; failures are recorded as the
  last-result status.
- **Data summary**: active/archived counts, record counts, audit entries,
  validation issues, app version.
- **Sample data**: explicitly loads a small labelled sample ledger (Self and
  Friend accounts, two IPOs, applications, transfer, allocation, allotment,
  sale, credit and refund) for exploring the app. Delete all data from the
  danger zone if you no longer want it.
- **Dropdown lists (lookups)**: manage applied-through, category, transfer
  mode, application platform and bank lists. Inactive lookups stay in old
  records but are hidden from new selections.
- **Danger zone**: wipe all data (double confirmation; keeps audit log and
  records a `DATABASE_CLEARED` event; prompts/reminds to take a backup first).

**More → Help** has the User Guide and a Data Dictionary covering every entity,
field, code prefix, relationship and formula. **More → Audit Log** shows the
immutable audit trail.

## 13. Field dictionary summary

| Entity | Code prefix | Purpose |
|---|---|---|
| IPO | `IPO####` | Issue master and timeline |
| Account | `ACC####` | Self / Family / Friend accounts |
| Application | `APP####` | One IPO application |
| Fund Transfer | `TRF####` | Money sent to friend |
| Fund Allocation | `ALC####` | Links transfer funds to an application |
| Refund | `RFD####` | Actual money released back from an application |
| Return | `RET####` | Friend returning money to you |
| Allotment | `ALT####` | One result per application |
| Sale | `SAL####` | Sale of allotted shares |
| Bank Credit | `CRD####` | Actual credit received against a sale |

Codes are sequential per prefix and never reused after deletes/imports; wiping
all data resets sequences to `0001`. All amounts are exact two-decimal rupees
stored as decimal text (never floating point) and displayed with Indian
grouping (₹1,23,456.78). Dates are ISO `yyyy-MM-dd`; transaction time is
`HH:mm`.

## 14. Troubleshooting and privacy

- **Backup failed / "Database is busy"** — another query or the system was busy;
  retry. The app refuses to package an incomplete WAL snapshot rather than
  silently losing recent writes.
- **Restore rejected** — read the listed reasons (checksum, schema, integrity,
  foreign key, row count or trigger mismatch). Nothing was changed.
- **Reconciliation mismatch** — open the listed failing checks, fix
  over-allocations, pending refunds/credits, missing links or duplicates, then
  re-check.
- **CSV rows not imported** — preview rows marked Error are intentionally
  excluded; correct the CSV and preview again. Warning rows are imported only
  after Apply import and remain flagged.
- **No internet** — by design. The app has no INTERNET permission, no cloud
  sync, no login, no analytics and `allowBackup=false` at the OS level; use
  manual `.ipobak` backups for moving or safeguarding data.
- **Sensitive data** — exports and backups are unencrypted files chosen by you;
  store them safely. Never enter bank passwords, UPI PINs, OTPs or full account
  numbers; only masked Demat IDs are supported.
