# Workbook Reconciliation (Phase 0 → Phase 1 gate)

Source of truth inspected on 2026-12-20:

- `IPO_Manager.xlsx` — 21 visible sheets, one table per ledger, pre-built
  formulas, data validation lists, Settings helper columns.
- `IPO_Manager_Macros.bas` — VBA Save / Update / Delete / Search / duplicate
  check / ID allocation / audit-log macros.

This document records the **exact workbook behaviour** that the Android app
must reproduce, plus how each Phase 0 assumption in `OPEN_QUESTIONS.md` was
resolved. Where the workbook differs from the earlier written-spec design, the
workbook wins.

## 1. Sheets and their roles

| # | Sheet | Table | Role |
|---|---|---|---|
| 1 | Dashboard | — | Filtered cards + all-time friend balance |
| 2 | Entry Form | — | Single guided data-entry form driven by column H headers |
| 3 | IPO Master | `tbl_ipo` | IPO facts + derived issue price/status/aggregates |
| 4 | Account Master | `tbl_acc` | Accounts (holder, owner type, nickname) + derived label |
| 5 | Application Master | `tbl_app` | Applications + ~29 calculated columns |
| 6 | Fund Transfer Ledger | `tbl_trf` | Money sent to friend + derived unused/status |
| 7 | Fund Allocation Ledger | `tbl_alc` | Links transfer money to a Friend application + release share |
| 8 | Refund Ledger | `tbl_rfd` | Money released/unblocked from an application |
| 9 | Return Ledger | `tbl_ret` | Money friend returns to me (requested vs received) |
| 10 | Allotment Master | `tbl_alt` | One allotment result per application + debit |
| 11 | Share Sale Ledger | `tbl_sal` | Sales, cost of shares sold, realised P/L, credit status |
| 12 | Bank Credit Ledger | `tbl_crd` | Actual bank credits against a sale |
| 13 | Fund Reconciliation | — | Friend-money proof, free balance, 18 integrity checks |
| 14 | IPO Reports | — | IPO-wise summary row per IPO |
| 15 | Account Reports | — | Account-wise summary row per account |
| 16 | Profit & Loss | — | Monthly FY P&L + all-time summary |
| 17 | History Report | — | Filtered application history (print/PDF) |
| 18 | Settings | — | `TODAY`, FY/month/IPO/holder lists, ID prefix/last number table |
| 20 | Guide | — | User instructions |
| 21 | Data Dictionary | — | Field list, required flags, formula logic |

`Settings` rows 4–13 define the 10 business ID prefixes:

```
IPO, ACC, APP, TRF, ALC, RFD, RET, ALT, SAL, CRD
```

Each has `Last number used`, initialised to 0. New IDs are prefix + previous
counter + 1 formatted to 4 digits (`IPO0001`). IDs are never reused or
renumbered.

## 2. Enumerations and lookup lists (from data validation)

| Field | Allowed values |
|---|---|
| IPO Type | `Mainboard`, `SME` |
| IPO Status Override | `Upcoming`, `Open`, `Closed`, `Allotment Pending`, `Allotted`, `Not Allotted`, `Listed`, `Completed` (blank = automatic) |
| Account Owner Type | `Self`, `Friend`, `Other` |
| Account Status | `Active`, `Inactive` |
| Application Method | `Self`, `Friend` |
| Applied Through | `My App`, `Friend's App`, `Other` |
| Category | `Retail`, `HNI`, `SHNI`, `BHNI`, `Other` |
| Application Stage | `Draft`, `Submitted`, `Payment Pending`, `Mandate Approved`, `Application Confirmed`, `Rejected` |
| Mandate Status | `Pending`, `Approved`, `Rejected`, `Not Required` |
| Transfer Mode | `UPI`, `Bank Transfer`, `Cash`, `Other` |
| Return Status | `Requested`, `Received`, `Cancelled` |
| Allotment Result | `Allotted`, `Not Allotted` |
| Dashboard FY filter | `All` + FY labels (`FY 2023-24` … `FY 2038-39`) |
| Dashboard Month filter | `All`, `Jan` … `Dec` |
| Dashboard Method filter | `All`, `Self`, `Friend` |
| Dashboard Status filter | `All` + all derived application statuses: `Draft, Submitted, Payment Pending, Mandate Approved, Application Confirmed, Rejected, Allotment Pending, Allotted, Not Allotted, Refund Pending, Refund Received, Completed` |
| History Result filter | `All`, `Awaited` (blank result), plus `Allotted`/`Not Allotted` |
| Financial Year label | `FY YYYY-YY` with April–March boundary (`MONTH < 4` → previous year) |

## 3. Exact sheet formulas

### 3.1 IPO Master (row 4 example)

```
Issue Price Used  R = finalIssuePrice if <> "" else priceMax
Minimum Investment S = round? issuePriceUsed * lotSize
Applications      T = count applications for IPO where stage <> "Draft"
Successful Apps   U = count applications for IPO where result = "Allotted"
Results Awaited   V = count applications for IPO where result = "" and stage not Draft/Rejected
Refund Pending    W = sum application.RefundPending for IPO
Shares Allotted   X = sum application.SharesAllotted for IPO
Shares Sold       Y = sum application.SharesSold for IPO
Allotment Investment Z = sum application.ActualDebit for IPO
Net Sale Value    AA = sum application.NetSaleValue for IPO
Bank Credits      AB = sum application.BankCredited for IPO
Gross Realised P/L AC = sum sale.GrossP/L for IPO
Net Realised P/L  AD = sum application.NetRealisedP/L for IPO
Unrealised P/L    AE = if currentMarketPrice > 0 then
                        sum(application.SharesHeld for IPO) * currentMarketPrice
                        - sum(application.CostOfSharesHeld for IPO)
                      else ""
Return % on Cost Sold AF = if sum(sale.CostOfSharesSold for IPO) > 0 then
                        NetRealisedP/L / sum(sale.CostOfSharesSold for IPO) else ""
Current Status    AG = statusOverride if non-blank else
   if today < openDate -> "Upcoming"
   else if today <= closeDate -> "Open"
   else if listingDate <> "" and today >= listingDate:
        if applications > 0 and resultsAwaited = 0 and refundPending = 0
           and sharesAllotted = sharesSold
           and round(netSaleValue - bankCredits, 2) <= 0 -> "Completed"
        else -> "Listed"
   else if resultsAwaited > 0:
        if allotmentDate <> "" and today >= allotmentDate -> "Allotment Pending"
        else -> "Closed"
   else if applications = 0 -> "Closed"
   else if successfulApps > 0 -> "Allotted"
   else -> "Not Allotted"
Picker Label AH = "ID | Name"
```

Note: `Current Status` uses `TODAY` compared against **raw** dates; the app
computes the same using the device date and passed `today`.

### 3.2 Application Master

Inputs: A App ID, B IPO ID, C Application Date, D Account ID, E Application
Method, F Applied Through, G Application Number, H UPI/Payment Ref, I Category,
J Number of Lots, K Price Override, L Application Stage, M Mandate Status,
N Remarks.

Derived:

```
IPO Name O          = resolve IPO name (NOT FOUND if missing)
Account Holder P    = resolve account holder (NOT FOUND if missing)
IPO Price Q         = priceOverride if <> "" else IPO.IssuePriceUsed
Shares Applied R    = lots * IPO.LotSize
Application Amount S = sharesApplied * price
Mandate Amount T    = if mandateStatus = "Approved" then S else 0
Allotment Result U  = allotment.result for this app ("" if none)
Shares Allotted V   = sum allotment.sharesAllotted where result = "Allotted"
Actual Debit W      = sum allotment.AmountDebited (all allotments for app; 0 when not allotted)
Friend Funds Linked X = sum allocation.AmountUsed for app
Released / Refunded Y = sum refund.AmountReleased for app
Last Refund Date Z  = max refund.RefundDate if released > 0 else ""
Money Committed AA  = if method = "Friend" then FriendFundsLinked else MandateAmount
Outstanding AB      = max(0, round(MoneyCommitted - ActualDebit - Released, 2))
Still Blocked AC    = if allotmentResult = "" and stage <> "Rejected" then Outstanding else 0
Refund Pending AD   = if allotmentResult <> "" or stage = "Rejected" then Outstanding else 0
Friend Funds Invested AE = if method = "Friend" then max(0, min(ActualDebit, FriendFundsLinked - Released)) else 0
Shares Sold AF      = sum sale.SharesSold for app
Shares Held AG      = SharesAllotted - SharesSold
Net Sale Value AH   = sum sale.NetSaleAmount for app
Bank Credited AI    = sum sale.ActuallyCredited for app
Sale Credit Pending AJ = sum sale.CreditPending for app
Net Realised P/L AK = sum sale.NetRealisedP/L for app
Cost of Shares Held AL = if SharesAllotted > 0 then round(ActualDebit * SharesHeld / SharesAllotted, 2) else 0
Application Status AM =
   if stage = "Rejected":
       if RefundPending > 0 then "Refund Pending" else "Rejected"
   else if AllotmentResult = "":
       if stage = "Draft" then "Draft"
       else if IPO.allotmentDate > 0 and today >= IPO.allotmentDate then "Allotment Pending"
       else stage
   else if RefundPending > 0 then "Refund Pending"
   else if AllotmentResult = "Not Allotted":
       if Released > 0 then "Refund Received" else "Not Allotted"
   else if SharesAllotted > 0 and SharesHeld <= 0 and SaleCreditPending = 0 then "Completed"
   else "Allotted"
Financial Year AN   = from Application Date (Apr–Mar, "FY YYYY-YY")
Month AO            = three-letter month from Application Date
IPO Type AP         = IPO.type
In Dashboard Filter AQ = 1 when all active dashboard filters match (FY, Month,
   IPO label "ID | Name", IPO type, Account Holder, Method, Application Status)
History Row AR      = sequence number within active History filters
First Win For IPO AS = 1 when this app is Allotted & filtered & is the first
   such Allotted filtered row for this IPO (used for dashboard "IPOs Allotted")
Row Check AT        = ordered first-match checks (see §4)
Picker Label AU     = "AppID | IPOName | Holder"
```

`Shares Held` can be negative only via imported/legacy data and is flagged
`Mismatch: oversold`; the app blocks overselling at entry.

### 3.3 Fund Transfer Ledger

```
Linked to Applications K = sum allocation.AmountUsed for transfer
Released Back L          = sum allocation.ReleasedShare for transfer
Returned (Linked) M      = sum return.ActuallyReceived for transfer
Unused From Transfer N   = round(TransferAmount - K + L - M, 2)
Status O                 = N < 0 ? "Mismatch" : (N > 0 ? "Pending" : "Reconciled")
```

### 3.4 Fund Allocation Ledger

```
IPO ID G              = app.IPO ID
IPO Name H            = app.IPO name (NOT FOUND)
Friend Account Used I = app.Account ID
Application Amount J  = app.ApplicationAmount
Released Share K      = round? AmountUsed * min(1, app.Released / app.FriendFundsLinked)
Net Still Used L      = AmountUsed - ReleasedShare
Free Balance That Day M = round(
   sum transfers with date <= utilizationDate
 + sum bank credits to Friend accounts with date <= utilizationDate
 + sum refund-derived friend releases (Refund.FreedWithFriend) with date <= utilizationDate
 - sum allocations with date <= utilizationDate
 - sum returns received with date <= utilizationDate, 2)
Check N = unknown app -> "Mismatch: unknown application";
          balance < 0 -> "Mismatch: used more than friend held";
          transfer blank -> "Pending: source transfer unknown";
          else "Reconciled"
```

### 3.5 Refund Ledger

```
IPO Name H            = app.IPO name
Application Method I  = app.method
Freed With Friend J   = if method = "Friend" then
                          AmountReleased * min(1, app.FriendFundsLinked / app.Released)
                        else 0
```

`Freed With Friend` totals across all refunds of an application to
`min(FriendFundsLinked, Released)`; it is an attribution view (the aggregate
pool uses released amounts on Friend applications / allocation release shares).

### 3.6 Return Ledger

```
Actually Received J         = if Status = "Received"  then ReturnAmount else 0
Requested, Not Received K   = if Status = "Requested" then ReturnAmount else 0
Check L                     = if Status = "Received" and ReceivedDate = ""
                                then "Action Required: add received date"
                              else if Status = "Requested" then "Pending"
                              else "Reconciled"
```

`Cancelled` moves no money. `ReceivedInAccountId` is optional in the workbook
(not marked required in Entry Form or Data Dictionary); it is not a hard gate.
Workbook check only requires Received Date for Received.

### 3.7 Allotment Master

```
IPO Name I           = app.IPO name
Allotment Price J    = AllotmentPriceOverride if non-blank else app.IPO Price
Allotment Amount K   = if Result = "Allotted" then SharesAllotted * AllotmentPrice else 0
Amount Debited L     = if Result = "Allotted" then (DebitOverride if non-blank else K) else 0
Should Be Unblocked M = max(0, app.MoneyCommitted - AmountDebited)
Unblocked So Far N   = sum refund.AmountReleased for app
Refund Still Pending O = max(0, round(M - N, 2))
Check P              = unknown app / duplicate allotment for app /
                       Allotted with shares <= 0 -> "Action Required: enter shares" /
                       Allotted with debit <= 0 -> "Action Required: no investment value" /
                       still pending > 0 -> "Pending" / else "Reconciled"
```

### 3.8 Share Sale Ledger

```
IPO ID H            = app.IPO ID
IPO Name I          = app.IPO name
Shares Allotted J   = app.SharesAllotted
Sold Up To This Row K = cumulative sum of SharesSold for app up to this row
Remaining After L   = SharesAllotted - cumulativeSold
Gross Sale Value M  = SharesSold * SellingPrice
Net Sale Amount N   = Gross - Charges
Cost of Shares Sold O = if SharesAllotted > 0 then round(app.ActualDebit * SharesSold / SharesAllotted, 2) else 0
Gross P/L P         = Gross - CostOfSharesSold
Net Realised P/L Q  = NetSaleAmount - CostOfSharesSold
Actually Credited R = sum bankCredit.AmountCredited for sale
Credit Pending S    = max(0, round(NetSaleAmount - ActuallyCredited, 2))
Bank Credit Status T = round(Credited - Net, 2) > 0 -> "Mismatch"
                       else Credited = 0 -> "Pending"
                       else CreditPending > 0 -> "Part Received"
                       else "Received"
Financial Year U    = from Sale Date
Check V             = unknown app / RemainingAfter < 0 -> "Mismatch: sold more than held" /
                      T = "Mismatch" -> "Mismatch: credit exceeds net sale" /
                      pending > 0 -> "Pending" / else "Reconciled"
Picker Label W      = "SaleID | IPOName | AppID"
```

Cost of shares uses each sale's `SharesSold / SharesAllotted` rounded to 2 dp;
cost of shares held (`AL` on application) is **not** `Debit − costSold` in the
workbook — it is `round(Debit * SharesHeld / SharesAllotted, 2)`. This can
differ from cost conservation by 1 paise on odd divisions; the app reproduces
the workbook formula. (A-15 revised.)

### 3.9 Bank Credit Ledger

```
IPO Name H            = sale.IPO name
Owner Type I          = credited account.OwnerType
Credited To Friend J  = if OwnerType = "Friend" then AmountCredited else 0
Credited To My / Other K = if OwnerType = "Friend" then 0 else AmountCredited
```

### 3.10 Fund Reconciliation

Friend side:

```
Transferred by me B4            = sum transfer.Amount
Sale proceeds in friend accounts B5 = sum bankCredit.CreditedToFriend
Total reached friend B6         = B4 + B5
Returned to me (actually received) B9 = sum return.ActuallyReceived
Invested in allotted shares B10 = sum application.FriendFundsInvested
Blocked in active IPOs B11      = sum application.StillBlocked where method = Friend
Pending refund (not released) B12 = sum application.RefundPending where method = Friend
Available for new IPO B13       = round(B4 + B5 - sum allocation.AmountUsed
                                  + sum allocation.ReleasedShare - sum return.ActuallyReceived, 2)
Total accounted for B14         = sum(B9:B13)
Unexplained difference B15      = round(B6 - B14, 2)
Status B16                      = if B15 <> 0 or B13 < 0 then "Mismatch" else "Reconciled"
```

Memo rows:

```
Released by refunds cumulative B18 = sum allocation.ReleasedShare
Return requested not received B19  = sum return.RequestedNotReceived
Friend should return if not reused B20 = max(0, B13)
Allocations with unknown source B21 = sum allocation.AmountUsed where transfer blank
Friend apps still needing funds B22 = max(0, sum approved Friend app amounts - sum linked Friend app amounts)
Total pending reconciliation B23    = B21 + B22
Friend stated balance minus ledger B28 = user input - B13
Match status B29 = pending / reconciled / mismatch
```

Integrity checks (A32:D49): unused transfers, over-allocated transfers,
allocations exceeding friend balance that day, unknown-source allocations,
released + debit exceeding committed, Friend apps without linked funds, funds
linked to Self or above application amount, duplicate application numbers,
allotment missing after allotment date, duplicate/unknown allotment records,
Allotted with zero shares/debit, refunds pending, oversold shares, sales
awaiting credit, bank credit over net sale, broken references, friend balance
reconciliation.

Self-side panel:

```
Blocked in my own-account applications D4 = sum stillBlocked where method = Self
Refund pending to my accounts D5 = sum refundPending where method = Self
Invested through my own accounts D6 = sum actualDebit where method = Self
Sale proceeds to my/other accounts D7 = sum bankCredit.CreditedToMyOrOther
Money returned by friend D8 = B9
Sale proceeds awaiting bank credit D9 = sum sale.CreditPending
```

### 3.11 Dashboard (filtered unless stated)

Filters (B4:H5): Financial Year, Month, IPO (picker label "ID | Name"), IPO Type,
Account Holder, Method, Application Status. Filters match application rows via
`In Dashboard Filter` (computed from Application Date FY/Month, IPO label, IPO
type, account holder, method, application status).

Filtered cards:

```
Total Applications B8  = count filtered apps with stage <> "Draft"
Active Applications C8 = count filtered apps where Allotment Result = ""
                         and Application Status <> "Draft" and <> "Rejected"
IPOs Allotted D8       = sum First Win For IPO flags
Total IPO Investment E8 = sum Application Amount of filtered apps
Funds Blocked A11      = sum Still Blocked of filtered apps
Refunds Pending B11    = sum Refund Pending of filtered apps
Shares Allotted D11    = sum Shares Allotted of filtered apps
Shares Sold E11        = sum Shares Sold of filtered apps
Sale Proceeds (net) F11 = sum Net Sale Value of filtered apps
Net Realised P/L G11   = sum Net Realised P/L of filtered apps
```

All-time / unfiltered cards:

```
Total IPOs Tracked A8  = all IPOs
Transferred to Friend F8 = sum all transfer amounts
Available with Friend G8 = Fund Reconciliation B13
Return Requested, Pending C11 = sum return.RequestedNotReceived
```

### 3.12 Reports

**IPO Reports** (one row per IPO): IPO ID, Name, Type, Current Status,
Applications (`T`), Successful (`U`), Unsuccessful (count result = Not
Allotted), Allotment Ratio (`successful / (successful + unsuccessful)`),
Investment (`Z` = allotment investment), Shares Allotted (`X`), Shares Sold
(`Y`), Net Sale Value (`AA`), Bank Credits (`AB`), Net Realised P/L (`AD`),
Return % (`AF`), Unrealised P/L (`AE`), Refund Pending (`W`).

**Account Reports** (one row per account): Account ID, Holder, Owner Type,
Nickname, Applications (stage <> Draft), Successful (Allotted), Unsuccessful
(Not Allotted), Allotment Ratio, Investment (sum application amount, stage <>
Draft), Still Blocked (sum AC), Actual Debit (sum W), Released (sum Y), Bank
Credits (sum bank credits credited to this account), Net Realised P/L (sum AK).

**Profit & Loss** (FY Apr–Mar, monthly rows): Investment = sum allotment Amount
Debited where allotment date in month; Net Sale Value, Cost of Shares Sold, Net
Realised P/L = sums from Share Sale Ledger by sale date; Bank Credits = sum bank
credits by credit date. FY total row. All-time summary cards: total allotment
investment, total shares allotted/sold/held, average selling price (Σ gross sale
value / Σ shares sold), expected net sale proceeds, actual bank credits, gross
and net realised P/L, cost of shares still held, unrealised P/L (only IPOs with
market price), net return on cost sold. Chart: last 12 IPOs by Net Realised P/L
and Allotment Investment.

**History Report**: filters FY, IPO, Account Holder, Method, Result; columns App
ID, IPO, Date, Holder, Method, Lots, Amount, Result, Shares, Debited, Released,
Refund Pending, Net P/L, Status. `Awaited` matches blank result.

## 4. Validation / Row Check order (workbook)

Application `Row Check` priority:

1. unknown IPO or account → `Mismatch: unknown IPO or account`
2. duplicate non-blank application number → `Mismatch: duplicate application number`
3. `round(Released + ActualDebit − MoneyCommitted, 2) > 0` → `Mismatch: release + debit exceeds money blocked`
4. Self app with friend funds linked > 0 → `Mismatch: friend funds linked to Self application`
5. `round(FriendFundsLinked − ApplicationAmount, 2) > 0` → `Mismatch: funds linked exceed application`
6. `SharesSold > SharesAllotted` → `Mismatch: oversold`
7. `SharesAllotted > SharesApplied` → `Mismatch: allotted more than applied`
8. Friend app with mandate Approved AND `round(ApplicationAmount − Linked, 2) > 0` → `Action Required: link friend funds`
9. Application status `Allotment Pending` → `Action Required: record allotment`
10. Refund pending > 0 → `Pending: refund`
11. Sale credit pending > 0 → `Pending: sale credit`
12. else `OK`

Other ledgers: see exact checks in §3.3–3.9. Fund Reconciliation shows all 18
integrity checks with counts and `Reconciled / Pending / Mismatch / Action
Required` status.

Entry-time hard blocks from the VBA macro (confirm dialogs where noted):

- IPO: name required, type required, price max ≥ 0, lot size > 0; duplicate
  IPO name asks confirmation; duplicate full record asks confirmation.
- Account: holder + owner type + nickname required; duplicate nickname asks
  confirmation; owner type Self/Friend/Other.
- Application: IPO and account required, lots > 0, application date required;
  method must be Self/Friend; method/account owner-type mismatch asks
  confirmation; duplicate application number asks confirmation; duplicate
  same IPO+account asks confirmation; application date after IPO close asks
  confirmation; application stage and mandate status must be valid lists.
- Transfer: date + amount > 0 + receiver required; duplicate UTR asks
  confirmation.
- Allocation: app required, amount > 0, date required; only for Friend
  applications (Self blocked/flagged); linked total > application amount asks
  confirmation; total allocations > free balance on that date asks confirmation;
  amount > transfer unused asks confirmation.
- Refund: app + date + amount > 0 required; amount > outstanding asks
  confirmation.
- Return: amount > 0, status required; Received requires received date;
  amount > free balance asks confirmation; duplicate UTR asks confirmation;
  transfer link optional.
- Allotment: app required, unique allotment per app; result required; Allotted
  requires shares > 0 and shares ≤ shares applied; Not Allotted forces shares 0.
- Sale: app required, date required, shares > 0, price > 0; application must be
  Allotted; selling more than holdings blocked; duplicate full record asks
  confirmation.
- Bank Credit: sale required, date required, amount > 0, account required;
  duplicate UTR asks confirmation; amount > sale credit pending asks
  confirmation.

## 5. Resolutions of `OPEN_QUESTIONS.md`

| Assumption | Resolution after workbook |
|---|---|
| A-01 | **Resolved** — workbook and macro supplied and inspected; this document + code are the source of truth. |
| A-02 | **Confirmed** — single pooled friend balance; Owner Type includes `Other` (treated as non-friend for bank credits). |
| A-03 | **Confirmed** — `Return.transfer_id` optional link to original transfer; `Returned (Linked)` sums Received returns by transfer. |
| A-04 | **Confirmed** — only Received moves money; Requested and Cancelled do not. |
| A-05 | **Confirmed** — Money Committed = Mandate Amount (Self) / Friend Funds Linked (Friend); Mandate Amount = app amount when mandate Approved. |
| A-06 | **Corrected** — Friend Funds Invested = `max(0, min(ActualDebit, Linked − Released))`, not simplified. |
| A-07 | **Confirmed equivalent** — Workbook computes Refund Pending = Outstanding when result exists or stage Rejected; specific eligible formula matches. |
| A-08 | **Confirmed** — Self refunds do not feed friend pool. |
| A-09 | **Confirmed** — Bank credit `Credited To Friend` = amount when credited account owner type is Friend; otherwise credited to My/Other. |
| A-10 | **Confirmed with note** — workbook per-allocation release = amount × min(1, Released/Linked); total = min(Released, Linked). App uses exact proportional attribution with deterministic paise remainder for per-row display; aggregates identical. |
| A-11 | **Confirmed** — Unused per transfer = amount − linked + releasedBack − returnedLinked; negative = Mismatch. |
| A-12 | **Confirmed** — `Free Balance That Day` formula in §3.4; display field. |
| A-13 | **Confirmed** — workbook B13 uses allocation release shares (capped at linked); difference B15 exposes over-release. |
| A-14 | **Confirmed** — Allotment Amount vs Amount Debited override; debit only when Allotted. |
| A-15 | **Corrected** — Cost of Shares Held = `round(ActualDebit × SharesHeld / SharesAllotted, 2)` per workbook (not cost-conservation subtraction). Cost of Shares Sold = `round(ActualDebit × SharesSold / SharesAllotted, 2)` per sale. |
| A-16 | **Confirmed** — Credit status: Mismatch / Pending / Part Received / Received. |
| A-17 | **Corrected** — exact 8-value status override and derived Current Status formula in §3.1. |
| A-18 | **Corrected** — exact derived Application Status formula in §3.2; stage list has 6 values; mandate list has 4 (`Not Required` added); Owner Type has 3 (`Other` added); Return status has 3 (`Cancelled`). |
| A-19 | **Corrected** — Dashboard filters match via application date FY/Month, IPO label, IPO type, account holder, method, derived Application Status; Total IPO Investment = Σ Application Amount (not ActualDebit); IPOs Allotted = distinct IPO first-allotted flag; Active Applications = blank result, not Draft/Rejected. |
| A-20 | **Confirmed** — reports as §3.12; P&L investment keyed by allotment date. |
| A-21 | **Confirmed** — derived labels and columns as §3.2. |
| A-22 | **Confirmed** — BigDecimal stored as decimal TEXT; no Float/Double. |
| A-23 | **Confirmed** — IDs prefix + 4 digits; archival soft-delete; allocation/refund etc. append-only business records; VBA logs audit on Save/Update/Delete with old values. |
| A-24 | **Confirmed** — severity ladder; workbook check strings mapped to Pending / Action Required / Mismatch. |
| A-25 | **Confirmed** — VBA blocks referenced-record deletion, asks confirmation, logs before-values. |
| A-26 | **Confirmed** — sample data is the single example IPO in workbook (Atomberg Technologies) — app may seed sample optionally. |
| A-27 | **Confirmed** — Android stack decisions unaffected by workbook. |
