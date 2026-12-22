# Open Questions & Working Assumptions (Phase 0)

> Status: **RECONCILED against `IPO_Manager.xlsx` / `IPO_Manager_Macros.bas`
> (2026-12-20).** Every item below is resolved or corrected in
> `docs/WORKBOOK_RECONCILIATION.md` §5. The workbook is authoritative; where
> this file or the calculation spec differed, the calculation spec has been
> updated. Nothing in this file is silently applied.
> Each item states the rule from the written specification, the proposed
> interpretation, and its impact.

## A. Source material

### A-01 — The original Excel workbook is not in this repository
- **Finding:** the repository contained only a single empty commit (`.git` only).
  No `.xlsx/.xlsm/.xls` file exists in `/root/projects/IPO-Manager` (or elsewhere
  on this device).
- **Consequence:** every workbook-derived detail (exact sheet column names,
  lookup lists, formula cell references, VBA details, extra mandate states,
  extra application stages, dashboard card captions) is taken **only from the
  written specification**.
- **Impact:** Low for the 10 core entities and the formulas stated explicitly in
  the spec. Medium for display-only fields (`Free Balance That Day`,
  `Dashboard/History Filter Status`, `Row Check`) and for the exact list of
  mandate/stage values.
- **Request:** if exact workbook parity is required, supply the workbook (or
  screenshots / CSV exports of the 21 sheets). Until then, documented
  interpretations apply.

## B. Fund & friend accounting

### A-02 — Single friend pool (no multi-friend dimension)
- **Spec:** Account Master `Owner Type` has only `Self / Friend`; one "friend".
- **Assumption:** all `FRIEND`-owned accounts and all transfers to "the friend"
  belong to **one** pooled friend balance. Family members' accounts are recorded
  as `SELF` (own side). Transfers are stored with a free-text `Receiver`.
- **Impact if wrong:** if two different friends must be balanced separately, add
  a `friend_group` dimension to accounts, transfers, returns, allocations and
  recalculate per group. Schema change, not a redesign.

### A-03 — Meaning of `Return.transfer_id` (optional)
- **Spec:** Return Ledger has an optional `Transfer ID`; Transfer Ledger defines
  `Returned (Linked)` inside `Unused From Transfer`.
- **Assumption:** `Return.transfer_id` is an optional link to the **original
  transfer from me to the friend** that this return settles. It is **not** a new
  transfer record.
- **Effect:** only `RECEIVED` returns with a `transfer_id` reduce that transfer's
  unused amount. Returns without a link reduce only the aggregate friend pool.

### A-04 — Only RECEIVED returns move money
- **Spec:** explicit (requested returns must not reduce available balance).
- **Assumption:** `REQUESTED` returns affect no balance and no transfer unused
  amount; they appear only as "requested / not received" and in the pending list.

### A-05 — `Money Committed` for Self applications
- **Spec:** defines Money Committed only for friend-funded apps (= Friend Funds
  Linked). It lists `Money Committed` as a calculated column on every
  application, and `Mandate Amount` as Self-app blocked money.
- **Assumption:** `Money Committed = Mandate Amount` for `SELF` applications,
  `= Friend Funds Linked` for `FRIEND` applications.
  `Mandate Amount = Application Amount if Mandate Status = Approved else 0`.

### A-06 — `Friend Funds Invested` literal formula
- **Spec:** `MAX(0, MIN(Money Committed, Friend Funds Linked − Released/Refunded))`.
- **Note:** since `Money Committed = Friend Funds Linked` for friend apps, this
  simplifies to `MAX(0, Linked − Released)`. Implemented literally (both forms
  are asserted equal in tests) so that the workbook column is reproduced.
- **Clarification:** this field is *not* the same as "IPO Investment" (actual
  debit). It is friend money currently tied up in the application net of
  releases. Investment in dashboards/reports = `Actual Debit`.

### A-07 — Refund pending vs still blocked (allotment-unknown phase)
- **Spec bullets (5.5):**
  - result not yet known and app not rejected → outstanding money is still
    blocked;
  - allotted → refund pending = amount to release after deducting actual debit;
  - not allotted or rejected → refund pending = remaining committed amount.
- **Proposed unified definitions:**
  ```
  ActualDebit   = (result = Allotted) ? (debitOverride ?? sharesAllotted × allotmentPrice) : 0
  Outstanding   = MAX(0, MoneyCommitted − ActualDebit − Released)
  EligibleToRelease =
      result = Allotted          → MAX(0, MoneyCommitted − ActualDebit)
      result = Not Allotted      → MoneyCommitted
      stage  = Rejected          → MAX(0, MoneyCommitted − ActualDebit)   (ActualDebit is 0 in valid data)
      otherwise (awaiting result)→ 0
  RefundPending = MAX(0, EligibleToRelease − Released)
  StillBlocked  = (allotmentResult = null AND stage ≠ Rejected) ? Outstanding : 0
  ```
- **Boundary:** an alloted application with zero excess (debit = committed) has
  Refund Pending 0 and Still Blocked 0 immediately. This is intended: the money
  was debited, nothing is left to release.
- **Note:** "Refund/Unblock Pending" here means *eligible to be released but no
  Refund Ledger record exists yet*. Once the release is recorded in the Refund
  Ledger it drops to zero — even before the money visibly lands in a bank
  account; the Refund Ledger entry is the proof of release/unblock.

### A-08 — Refunds on Self applications do not touch the friend pool
- **Spec:** "For Self applications, released funds return to the relevant
  personal account balance/reconciliation." "Friend-related Released Amounts"
  in the friend balance formula.
- **Assumption:** only refunds of applications whose `application_method =
  FRIEND` add back to the friend pool. A Self-app refund reduces only that
  application's outstanding. A (mismatched) allocation on a Self app still
  reduces the friend pool because the money physically left; the refund does not
  add back to the friend pool. Validation flags this mismatch.
- **Self account balance/reconciliation:** the workbook/spec has no entered
  opening bank balances, so "personal account reconciliation" is a derived
  per-account view (amounts applied, blocked, invested, refunds released to that
  account, sale credits received), not a running bank statement balance.

### A-09 — What counts as "Friend Sale Credits"
- **Spec (6.3, 9):** friend sale credits = IPO sale proceeds actually credited
  to friend's accounts; friend account credits increase friend available funds;
  my/other account credits do not.
- **Assumption:** `Friend Sale Credits = Σ BankCredits.amount WHERE
  account.owner_type = FRIEND` (active records only). It does **not** depend on
  whether the related application was Self- or Friend-funded. It counts only
  when a Bank Credit record exists (never when a Sale is recorded), and the
  credit date drives the "free balance that day" timeline and monthly P&L.
- **Validation note:** a sale of a Self-funded application credited to a friend
  account is unusual; it still increases the friend pool, and is listed in
  reconciliation drill-down so the user can see why.

### A-10 — Proportional release across allocations (rounding)
- **Spec:** release is distributed proportionally across the application's
  allocations; transfer A 10,000 + B 5,000, refund 6,000 → A 4,000, B 2,000;
  final allocation must equal the actual refund exactly.
- **Algorithm:** for active allocations `a_i` with `L_i` and total `L` and total
  released `R`:
  - if `L = 0`: no attribution possible (validation mismatch);
  - raw share `s_i = L_i × R / L` in paise; floor to paise;
  - distribute remaining paise one each to the allocations with the largest
    fractional remainders (ties: lowest allocation code);
  - when `R > L` (over-release): attribute `L_i` to each allocation (net used 0)
    and leave the excess `R − L` unattributed; validation reports the excess;
    the friend pool still increases by the full `R` actually released.
- **Cumulative:** released share is computed from the **total** released of the
  application in each calculation (not incrementally), so results are
  order-independent and idempotent.

### A-11 — Transfer-level unused vs aggregate friend balance
- **Spec formula:** `Unused From Transfer = Transfer Amount − Linked to
  Applications + Released Back − Returned (Linked)`.
- **Assumption:**
  - `Linked` = Σ allocations with this transfer id;
  - `Released Back` = Σ proportional release shares of those allocations;
  - `Returned (Linked)` = Σ RECEIVED returns with this transfer id.
  - Status: `< 0` → `Mismatch`, `> 0` → `Pending`, `= 0` → `Reconciled`.
- **Allowed gap:** allocations without a source transfer and returns without a
  transfer link affect the aggregate friend pool but no individual transfer.
  Therefore `Σ Unused From Transfer` need not equal `Free Balance with Friend`.
  The **aggregate friend balance is authoritative**; the transfer view is an
  attribution aid.

### A-12 — `Free Balance That Day` (allocation ledger, display field)
- **Spec:** only names the column; no formula given.
- **Proposed:** running friend available balance on the allocation's
  `utilization_date` **after** applying that allocation. Timeline for the day:
  inflows first (transfers, bank credits to friend accounts, friend-app refund
  releases on that date), then outflows (received returns, then allocations
  ordered by code). Only the final running balance of the day depends on stable
  ordering; this field is informational and never used in totals.

### A-13 — Reconciliation equation and difference
- **Spec (6.5):** `Transfers + Friend sale credits = Money returned + Money
  invested/blocked + Refund pending + Free balance`.
- **Proposed bucket definitions (all active records):**
  | Bucket | Definition |
  |---|---|
  | Total received | (A) Σ transfers + (B) Σ bank credits into FRIEND accounts |
  | Returned to me | (C) Σ `RECEIVED` returns |
  | Invested | (D) Σ actual debit over FRIEND applications |
  | Still blocked | (E) Σ StillBlocked over FRIEND applications |
  | Refund pending | (F) Σ RefundPending over FRIEND applications |
  | Free balance with friend | (G) = A + B − Σ all allocations + Σ released of FRIEND apps − C |
  | Misallocated to self apps | (H) Σ allocations on SELF apps (visible error bucket, must be 0 in clean data) |
  - `Difference = (A + B) − (C + D + E + F + G + H)`.
  - Clean data ⇒ difference exactly ₹0.00.
  - An over-release on a friend app (Released + Debit > Linked) makes the
    difference negative by the excess; the reconciliation screen shows a
    **warning**, the difference, and the offending applications/refunds/credits
    as drill-down rows. Balances are never silently adjusted.
  - `Returns requested (not received)` are shown separately and are not in any
    balance bucket.
  - `Sales recorded but not yet credited` are not in any bucket.

## C. Allotment, sales, credits

### A-14 — `Allotment Amount` vs `Amount Debited`
- **Assumption:** `Allotment Price = allotmentPriceOverride ?? Application
  Price`; `Allotment Amount = Shares Allotted × Allotment Price`;
  `Amount Debited = debitOverride ?? Allotment Amount`; for `Not Allotted`,
  shares = 0 and debited = 0 regardless of entered overrides (overrides kept in
  the record for audit, flagged by validation if non-zero).
- **Allotment should-be-unblocked** = `MAX(0, MoneyCommitted − AmountDebited)`
  for allotted apps; for Not Allotted = `MoneyCommitted`; computed on the
  Allotment screen as well using the same application rules.
- **Duplicate protection:** one allotment per application, enforced by a DB
  unique index. Deleting an allotment is a hard delete allowed only when no
  active sale exists for the application (full previous values preserved in the
  audit log). Otherwise the user must remove the sales (and credits) first.

### A-15 — Sales ordering and cost rounding
- **Proposed:**
  - `Gross Sale = Shares Sold × Selling Price`; `Net Sale = Gross Sale − Charges`.
  - `Cost of Shares Sold (sale) = ROUND_HALF_UP(ActualDebit × SharesSold /
    SharesAllotted, 2)` (0 if no shares allotted).
  - `Cost of Shares Held = ActualDebit − Σ Cost of Shares Sold` — cost is
    conserved so realised cost + held cost = actual debit exactly (a ≤ ₹0.01
    difference from the literal per-division formula is possible in rare cases).
  - `Gross P/L = Gross Sale − Cost Sold`; `Net Realised P/L = Net Sale − Cost
    Sold`; `Unrealised P/L = Shares Held × CurrentMarketPrice − Cost of Shares
    Held` only when `CurrentMarketPrice` is present, else N/A.
  - Realised P/L is dated by **sale date**, never by credit date.
  - `Sold up to this row` / `Remaining after`: chronological by `(sale_date,
    sale code)`; remaining after each row shown for audit. The current holding
    is always computed from totals, so back-dated sales recompute correctly.
  - Over-selling is **hard-blocked** in the app (never silently saved). If
    imported data violates it, the sale is imported flagged as `Mismatch`, never
    silently dropped.

### A-16 — Sale credit status
- `CreditedForSale = Σ bank credits of the sale`.
- `CreditPending = MAX(0, NetSale − CreditedForSale)`.
- Status: `Mismatch` if `Credited > NetSale`; `Received` if `Credited = NetSale`;
  `Pending` if `Credited = 0`; otherwise `Part Received`.
- `NetSale ≤ 0` edge: any positive credit is `Mismatch`; zero net with zero
  credits = `Received` (nothing to receive).

## D. Statuses, filters, dashboard, reports

### A-17 — IPO current status
- `Status Override` is a dropdown over built-in statuses; if set it wins.
- Derived from dates when no override:
  `today ≥ listingDate → Listed`; `today ≥ allotmentDate → Allotment Done`;
  `today > closeDate → Closed`; `today ≥ openDate → Open`;
  `today < openDate → Upcoming`; missing dates → `Unknown`.
- `Upcoming` / `Open` activity cards use the resulting current status.

### A-18 — Derived `Application Status` and filter statuses
- Manual `Application Stage` stays the six spec values: `Draft, Submitted,
  Mandate Approved, Payment Pending, Allotment Pending, Rejected`.
  `Mandate Status`: `Pending, Approved, Rejected`.
- Proposed derived **Application Status** (priority order):
  1. Stage `Draft` → `Draft`
  2. Stage `Rejected` or Mandate `Rejected` → `Rejected`
  3. Stage `Payment Pending` → `Payment Pending`
  4. Allotment result `Allotted`:
     - shares sold = 0 → `Allotted`
     - 0 < sold < allotted → `Partially Sold`
     - sold ≥ allotted → `Fully Sold`
  5. Allotment result `Not Allotted`:
     - RefundPending > 0 → `Refund Pending`
     - else Released > 0 → `Refunded`
     - else → `Not Allotted`
  6. No result: Stage `Allotment Pending` → `Allotment Pending`;
     Stage `Mandate Approved` → `Mandate Approved`;
     Stage `Submitted` with Mandate Pending → `Mandate Pending`;
     else the stage label.
- **Pending flags** (independent facets): `RefundPending > 0` (works for
  Allotted-with-excess too), `CreditPending > 0`, `StillBlocked > 0`.
- **Dashboard Filter Status** (for filter chips): `Draft`, `Active`
  (Pending flags + in-progress stages), `Allotted`, `Partially/Fully Sold`,
  `Not Allotted`, `Refunded`, `Rejected`.
- **History Filter Status**: same canonical `Application Status` plus the
  pending flags. (Workbook's exact captions to be aligned once workbook is
  available.)
- **Active Applications** (dashboard) = stage ∉ {Draft, Rejected} AND
  (allotment result = null OR RefundPending > 0 OR CreditPending > 0 OR SharesHeld > 0).
- **Applications to confirm** = stage = Draft. **Mandates to approve** = mandate
  status Pending AND stage ∉ {Draft, Rejected}. **Allotments to update** =
  non-draft, non-rejected applications with no allotment record whose IPO
  allotment date is today or passed (or date missing). **Refunds pending** =
  applications with RefundPending > 0. These definitions are the proposed
  reading of the pending-action list.

### A-19 — Dashboard filter semantics
- Filters: Financial Year, Month, IPO, IPO Type, Account Holder, Application
  Method, Application Status.
- **Application metrics** (application counts, IPOs allotted, IPO investment,
  funds blocked, refunds pending, shares allotted/sold, net sale proceeds, net
  realised P/L, current-activity counts, pending actions) are computed on the
  subset of applications matching the filters, where **FY/Month match the
  application's `application_date`** (a cohort view).
- **All-time balances not affected by dashboard filters:** Total IPOs Tracked
  (IPO filter/type may narrow it), Total Funds Transferred to Friend, Available
  with Friend, Returns Requested, and friend reconciliation; these come from
  the all-time friend ledger. (IPO/Type filters do not alter the friend pool
  either.)
- **Alternative offered:** period filters could instead use transaction dates
  (allotment date for investment, sale date for P/L, credit date for credits) —
  that is what the Monthly/FY P&L report does. Confirm which reading is wanted
  for the dashboard.

### A-20 — Report definitions
- **IPO-wise:** all non-archived applications of the IPO (Draft included in
  "Applications"); Successful = result Allotted; Unsuccessful = result Not
  Allotted; Allocation Ratio = Successful / (Successful + Unsuccessful), N/A if
  denominator 0; Investment = Σ actual debit; Net Sale Value = Σ net sale;
  Bank Credits = Σ credits of its sales; Net Realised P/L = Σ net realised;
  Return % = Net Realised P/L / Σ cost sold (N/A if 0); Refund Pending = Σ
  RefundPending; Unrealised P/L = Σ defined values (shown only when CMP exists).
- **Account-wise:** "application account" = Application Master's account;
  Amount Applied = Σ application amounts; Currently Blocked = Σ StillBlocked;
  Invested = Σ actual debit; Refunds Released = Σ released amounts on that
  account's applications; Sale Credits Received = Σ bank credits into this
  account; Net Realised P/L = Σ net realised of this account's applications'
  sales; Success % = successful / (successful + unsuccessful).
- **Monthly / FY P&L:** per Indian month (Apr–Mar): Investment by
  `allotment_date` (actual debits), Net Sale Value, Cost of Shares Sold and Net
  Realised P/L by `sale_date`, Bank Credits by `credit_date` (all accounts,
  split friend/self in the detail). FY label: Apr–Dec = `YYYY-(YY+1)`;
  Jan–Mar belongs to the prior FY.
- **History:** filters FY (application date), IPO, account holder, method,
  allotment result, application status; columns as listed; PDF + CSV export.

### A-21 — IPO / Account / Application derived definitions
- IPO: `Issue Price Used = finalIssuePrice ?? priceMax`; `Minimum Investment =
  Issue Price Used × Lot Size`; `Issue Price Used` missing → validation.
  `Applications` (IPO Master column) = all non-archived apps for the IPO;
  `Successful` = Allotted; `Results Awaited` = no result AND stage ∉ {Draft,
  Rejected}; `Refund Pending` (IPO column) = count of apps with RefundPending >
  0; `Gross Realised P/L = Σ (Gross Sale − Cost Sold)`; `Net Realised P/L = Σ
  (Net Sale − Cost Sold)`; `Return % = Net Realised / Σ Cost Sold`;
  `Unrealised P/L` summed over apps with CMP present.
- Application `Row Check` = worst severity of that application's validation
  results (OK < Pending < Action Required < Mismatch). Same pattern for
  allotment/sale/allocation checks.

## E. Data handling

### A-22 — Money storage & precision
- All money and price fields are `BigDecimal` in the domain; stored as canonical
  decimal TEXT at scale 2 (e.g. `14986.00`) through a Room `TypeConverter`.
- Inputs accept at most 2 decimal places; more → validation error (not silently
  rounded). Computations use unlimited intermediate precision; rounding is
  `HALF_UP` to 2 dp only where division occurs and on final displayed results.
- Shares/lots: non-negative whole numbers (`Int`). No floats/doubles anywhere in
  financial code. SQL aggregation of money is never used; the pure-Kotlin engine
  computes from raw rows.

### A-23 — IDs, soft delete, archives
- Internal PK `id` (auto-increment Long) + human-readable business code
  (`IPO0001`, …) unique; FKs reference internal ids; CSV/UI use codes.
- `id_sequences` table allocates codes inside the same DB transaction as the
  insert; numbers are never reused (even after deletion/restore). Import/restore
  advance sequences to at least the highest imported number. Width is minimum 4
  digits, expanding naturally after 9999.
- `Archive` (soft delete) sets `archived_at`; archived rows are excluded from
  all calculations/validation and shown only in archived filters; restorable.
  Archiving a master with active dependants is blocked with the dependency list.
  Allotment rows are the one hard-delete exception (see A-14). Audit log keeps
  full before/after values in all cases.
- `Application Number`: duplicates are detected among non-blank values (partial
  uniqueness enforced in the repository transaction because Room entity indices
  cannot express a partial unique index; import validation also checks it).

### A-24 — Validation severities
- `OK` — no issue. `Reconciled` — closed balance check passes (transfers,
  reconciliation, credits received). `Pending` — normal workflow waiting
  (allotment pending, refund pending for a known result, credit pending, unused
  transfer balance, requested return, missing optional source transfer).
  `Action Required` — missing/contradictory input data that the user should fix
  (received return without date, missing shares/price on an allotted result,
  draft/friend-funds consistency). `Mismatch` — arithmetic/integrity violation
  that distorts balances (over-refund, over-allocation, oversold, over-credit,
  insufficient linked funds, negative balances, release+debit > committed,
  friend funds on Self app, duplicate application number, shares allotted >
  applied, etc.). A record's `Check` = worst severity among its checks.
- **Hard blocks in forms** (cannot save): overselling, duplicate allotment,
  Received return without received date, amounts/shares ≤ 0, shares allotted >
  shares applied, duplicate application number, missing required references,
  credits exceeding net sale amount.
- **Override required** (save only after explicit confirmation + reason; result
  still flagged `Mismatch`): refund exceeding the eligible amount (per spec
  18.10), allocations exceeding the application amount, allocations on a Self
  application (friend money on a Self app), transfer linked allocations
  exceeding the transfer amount.
- **Always allowed, flagged only:** pending checks and imported legacy data that
  fails validation (never silently changed, hidden or dropped).

### A-25 — Deletion vs reversal
- Master data (IPO, Account) and Applications with dependants cannot be
  deleted; use Archive.
- Ledger records (transfer, allocation, refund, return, sale, credit) use
  Archive (soft void) when they have no active downstream dependants; if they
  do, the user must handle the dependants first (the confirmation dialog lists
  them). No automatic cascading deletes. Audit logs record previous values.
- No negative "reversal entries" are needed for v1 because updates create an
  audit trail of old/new values and soft-void removes a record from all
  calculations; this preserves the original transaction history. (Revisit if
  the workbook used explicit reversal rows.)

### A-26 — Sample data & seed
- No sample IPO/account/application is loaded automatically. A "Load sample
  data" action in Settings explains what will be inserted and requires explicit
  confirmation. Import of CSV files is always an explicit, previewed action.

### A-27 — Platform decisions (not workbook rules)
- Single `app` module with strict package layering (domain / data / ui /
  platform) — chosen for build speed on the phone-hosted environment; pure
  Kotlin domain has no Android imports so all financial tests run on the JVM.
- Manual dependency container (no Hilt) to avoid extra annotation processing
  memory. Room 2.6.1 with KSP, Compose BOM 2024.12.01, Material 3, Navigation
  Compose 2.8.5, DataStore 1.1.1, WorkManager 2.10.0, custom Canvas charts,
  `android.graphics.pdf.PdfDocument` for PDFs, SAF for backup/restore/export.
- minSdk 26, compile/target SDK 35, Java 17 (matches the toolchain available
  and verified by sibling projects on this device).
