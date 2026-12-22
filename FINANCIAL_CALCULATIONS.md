# Financial Calculations Specification (Phase 0)

Single source of truth for every derived value in IPO Manager. All formulas
are implemented once in pure-Kotlin domain classes (`domain/calc`) and consumed
by UI, reports, validation and tests. Inputs are always **active** (non-archived)
records unless stated otherwise. Interpretations marked `A-nn` refer to
`docs/OPEN_QUESTIONS.md`.

## 0. Conventions

- **Decimal:** `BigDecimal` everywhere. Money & prices are stored/displayed at
  scale 2. Intermediate calculations keep full precision; rounding to 2 dp uses
  `HALF_UP`. Rounding only occurs where division is required (cost per share,
  pro-rata release, percentages) and at final display.
- **Helpers:** `round2(x) = x.setScale(2, HALF_UP)`, `max0(x) = x.max(ZERO)`.
- **Zero on missing:** when a required input is missing, the derived money
  value is `0.00` and the validation engine reports the missing input. A
  derived value that is *not applicable* (e.g. unrealised P/L without CMP, a
  percentage with zero denominator) is represented as `null` and displayed `—`.
- **Calendar:** `LocalDate` (ISO `YYYY-MM-DD`). Indian financial year (Apr–Mar):
  `FY(d) = (d.month ≥ APRIL) ? "${y}-${(y+1)%100 padded}" : "${y-1}-${y%100 padded}"`.
  `Month(d) = YYYY-MM` plus label like `Apr 2026`.
- **Percentage:** `ratio = numerator / denominator` at scale 6; displayed as
  `(ratio × 100)` rounded to 2 dp with `%`. `null` if denominator = 0.

## 1. IPO Master

```
issuePriceUsed     = finalIssuePrice ?? priceMax                  (null if both missing)
minimumInvestment  = issuePriceUsed × lotSize                     (null if price missing)
currentStatus      = statusOverride ?? dateDerivedStatus(today)   (A-17)
dateDerivedStatus (exact workbook):
   if openDate != null && today < openDate               -> UPCOMING
   else if closeDate != null && today <= closeDate        -> OPEN
   else if listingDate != null && today >= listingDate:
        if totalApplications > 0 && resultsAwaited = 0 && refundPendingCount = 0
           && sharesAllotted = sharesSold
           && round2(netSaleValue - bankCredits) <= 0      -> COMPLETED
        else                                               -> LISTED
   else if resultsAwaited > 0:
        if allotmentDate != null && today >= allotmentDate -> ALLOTMENT_PENDING
        else                                               -> CLOSED
   else if totalApplications = 0                          -> CLOSED
   else if successfulApplications > 0                     -> ALLOTTED
   else                                                   -> NOT_ALLOTTED
```

Aggregates over the IPO's non-archived applications `S` (one row per app):

```
totalApplications      = |S|
successfulApplications = |{a ∈ S : a.allotmentResult = ALLOTTED}|
resultsAwaited         = |{a ∈ S : a.allotmentResult = null ∧ a.stage ∉ {DRAFT, REJECTED}}|
refundPendingCount     = |{a ∈ S : a.refundPending > 0}|
sharesAllotted         = Σ a.sharesAllotted        sharesSold = Σ a.sharesSold
allotmentInvestment    = Σ a.actualDebit
netSaleValue           = Σ a.netSaleValue
bankCredits            = Σ a.bankCredited
grossRealisedPnl       = Σ over sales of S (grossSaleValue − costOfSharesSold)
netRealisedPnl         = Σ a.netRealisedPnl
unrealisedPnl          = Σ a.unrealisedPnl over apps where it is non-null (null if none)
costSold               = Σ costOfSharesSold
returnPctOnCostSold    = costSold > 0 ? netRealisedPnl / costSold : null
```

## 2. Application — quantities & prices

```
ipoPrice         = app.priceOverride ?? ipo.issuePriceUsed      (Application Price)
sharesApplied    = app.lots × ipo.lotSize
applicationAmount= round2(sharesApplied × ipoPrice)             (exact at 2 dp if inputs scale 2)
```

Test A: price 127, lot 118, lots 1 → sharesApplied 118, applicationAmount 14,986.00.

## 3. Application — funding model

Inputs: `allocations` (active, app), `refunds` (active, app), `allotment` (if
any), `sales` (active, app), `credits` (active, per sale).

```
mandateAmount      = (method = SELF ∧ mandateStatus = APPROVED) ? applicationAmount : 0      [A-05]
friendFundsLinked  = Σ allocations.amountUsed                                                 (all methods, so mislinks are visible)
moneyCommitted     = (method = SELF) ? mandateAmount : friendFundsLinked                      [A-05]
released           = Σ refunds.amountReleased
lastRefundDate     = max(refunds.refundDate) or null
```

### 3.1 Allotment-derived debit

```
allotmentPrice     = allotment.allotmentPriceOverride ?? appPrice          (when allotment exists)
allotmentAmount    = (result = ALLOTTED) ? round2(sharesAllotted × allotmentPrice) : 0
actualDebit        = (result = ALLOTTED) ? (debitOverride ?? allotmentAmount) : 0
sharesAllotted     = (result = ALLOTTED) ? allotment.sharesAllotted : 0
```
If `debitOverride` is present it replaces the computed allotment amount (even if
higher/lower). Not Allotted ⇒ debit 0 and shares 0 regardless of stored inputs.

### 3.2 Outstanding / blocked / refund pending

```
outstanding        = max0(moneyCommitted − actualDebit − released)
eligibleToRelease  = when {
    result = ALLOTTED      -> max0(moneyCommitted − actualDebit)
    result = NOT_ALLOTTED  -> moneyCommitted
    stage  = REJECTED      -> max0(moneyCommitted − actualDebit)   // actualDebit is 0 in valid data
    else                   -> 0                                    // awaiting result (A-07)
}
refundPending      = max0(eligibleToRelease − released)
stillBlocked       = (result = null ∧ stage ≠ REJECTED) ? outstanding : 0
friendFundsInvested= max0(min(actualDebit, friendFundsLinked − released))      [workbook AE]
```
Derived flags: `hasRefundPending = refundPending > 0`.

Test B (Self, approved, 14,986, no result): mandateAmount 14,986, moneyCommitted
14,986, actualDebit 0, outstanding 14,986, stillBlocked 14,986, refundPending 0,
FriendFundsInvested 0. "Invested" (reports) = actualDebit = 0.

## 4. Fund transfers

For each active transfer `t`:

```
linkedToApplications = Σ allocations.amountUsed where transferId = t.id
releasedBack         = Σ releaseShare(a) for all allocations of t (see §5)
returnedLinked       = Σ returns.amount where status = RECEIVED ∧ transferId = t.id   [A-03, A-04]
unusedFromTransfer   = t.amount − linkedToApplications + releasedBack − returnedLinked
status               = unused < 0 ? MISMATCH : (unused > 0 ? PENDING : RECONCILED)    [A-11]
```

## 5. Refund (release) attribution across allocations

For an application with active allocations `a₁…aₙ`, amounts `Lᵢ`, total `L`,
and total released `R` (Σ refunds):

```
if L = 0: every releaseShare = 0 (validation mismatch if R > 0)
else:
  cappedTotal = min(R, L)
  for each i: exact_i = Lᵢ × cappedTotal / L            (full precision)
  base_i      = floor to 2 dp (paise)
  remainder   = cappedTotal − Σ base_i                   (0 … n−1 paise)
  give +0.01 to the `remainder` allocations with the largest fractional part;
  ties broken by ascending allocation code                           [A-10]

releaseShareᵢ   = base_i (+0.01 if awarded)
netStillUsedᵢ   = max0(Lᵢ − releaseShareᵢ)
unattributedExcess = max0(R − L)                        // over-release; flagged Mismatch
```

- Per allocation `Released Share` = `releaseShareᵢ`, `Net Still Used` = above.
- Per transfer `Released Back` = Σ `releaseShareᵢ` over that transfer's allocations.
- The attribution is always recomputed from the application's **total**
  released, making it idempotent and independent of refund entry order.
- **Refund never creates a transfer.** Refund effects on the friend pool are
  exactly the `released` figures already in §6.

Test E: L_A 10,000, L_B 5,000 (L 15,000), R 6,000 → exact A 4,000.00, B 2,000.00.
Tie/rounding example: L = 30.00 split 10/10/10, R = 1.00 → floors 0.33 each,
remainder 0.01 → first allocation by code gets 0.34, others 0.33; Σ = 1.00.

## 6. Refunds, returns

- Refund record: `refundDate`, `amountReleased`, `releasedToAccountId`. Its only
  financial effect is increasing `released` for its application (thus reducing
  outstanding / refund pending, and via §5 changing release shares and friend
  pool availability for FRIEND applications).
- Self applications: `released` reduces that application's balances only; no
  effect on the friend pool [A-08].
- Return record:
  ```
  actuallyReceived       = (status = RECEIVED) ? amount : 0
  requestedNotReceived   = (status = REQUESTED) ? amount : 0
  ```
  A RECEIVED return requires `receivedDate` (form hard block; import/validation
  flags missing date). REQUESTED returns never enter any balance [A-04].

## 7. Friend pool available balance

All active records, all-time, independent of dashboard filters:

```
A = Σ fundTransfers.amount
B = Σ bankCredits.amountCredited where creditedAccount.ownerType = FRIEND      [A-09]
L_all = Σ fundAllocations.amountUsed (all applications)
R_friend = Σ refunds.amountReleased where application.applicationMethod = FRIEND
C = Σ returns.amount where status = RECEIVED
D = Σ applications.actualDebit where method = FRIEND
E = Σ applications.stillBlocked where method = FRIEND
F = Σ applications.refundPending where method = FRIEND
H = Σ fundAllocations.amountUsed where application.method = SELF               (misallocated, visible)

freeBalanceWithFriend = A + B − L_all + R_friend − C
totalReceived         = A + B
totalUtilised         = L_all − R_friend          // informational
reconciliationDifference = (A + B) − (C + D + E + F + freeBalanceWithFriend + H)
```

Clean data ⇒ `reconciliationDifference = 0.00` exactly. (Because for every
FRIEND app `linked − released = actualDebit + stillBlocked + refundPending`
when there is no over-release; misallocated Self allocations are exposed via
`H`; bank credits to friend accounts enter `B` and `freeBalance` equally.)

If difference ≠ 0 the reconciliation screen shows the amount, a warning, and a
drill-down of records that can cause it: over-released applications
(`released + actualDebit > moneyCommitted`), refunds on archived/edited data,
Self-app allocations with refunds, etc. **Balances are never adjusted to force
zero.**

Other reconciliation figures:
```
salesRecordedNotCredited = Σ sales.creditPending           (informational)
salesCreditedToFriend    = B
returnsRequestedNotReceived = Σ requestedNotReceived
friendSaleCreditsPending = Σ sales of FRIEND apps not yet fully credited  (informational)
unusedPerTransfer        = Σ transfer.unusedFromTransfer   (attribution view, A-11)
```

Test H: start free 20,000; requested 5,000 → unchanged 20,000; received with
date → 15,000. Test I: credit 5,000 to friend account → free +5,000.
Test D: not allotted 14,986 → refund 14,986, no new transfer → free +14,986,
actualDebit 0, refundPending 0.

## 8. Share sales, cost, P/L, bank credits

Per application with an ALLOTTED allotment (total allotted `T`, actual debit
`D`), active sales ordered by `(saleDate, code)`; `totalSold = Σ sharesSold`:

```
per sale s:
  grossSaleValue_s   = round2(sharesSold_s × sellingPrice_s)
  netSaleAmount_s    = grossSaleValue_s − charges_s
  costOfSharesSold_s = (T > 0) ? round2(D × sharesSold_s / T) : 0
  grossPnl_s         = grossSaleValue_s − costOfSharesSold_s
  netRealisedPnl_s   = netSaleAmount_s  − costOfSharesSold_s
  credited_s         = Σ bankCredits.amountCredited (active, for s)
  creditPending_s    = max0(netSaleAmount_s − credited_s)
  creditStatus_s     = credited_s > netSaleAmount_s ? MISMATCH
                     : credited_s = netSaleAmount_s ? RECEIVED
                     : credited_s = 0               ? PENDING
                     : PART_RECEIVED
  soldUpToRow_s      = Σ sharesSold of sales up to and including s (same order)
  remainingAfter_s   = T − soldUpToRow_s
app:
  sharesSold         = totalSold
  sharesHeld         = T − totalSold                 (negative signals overselling → validation)
  netSaleValue       = Σ netSaleAmount_s
  bankCredited       = Σ credited_s over its sales
  saleCreditPending  = Σ creditPending_s
  costOfSharesSold   = Σ costOfSharesSold_s
  netRealisedPnl     = Σ netRealisedPnl_s
  grossRealisedPnl   = Σ grossPnl_s
  costOfSharesHeld   = (T > 0) ? round2(D × sharesHeld / T) : 0   [workbook AL; not conservation, A-15 revised]
  unrealisedPnl      = ipo.currentMarketPrice == null ? null
                       : round2(sharesHeld × currentMarketPrice − costOfSharesHeld)
```

- P/L is booked on `saleDate`. Bank credits never move P/L.
- `unrealisedPnl` is `null` (displayed "—") without a CMP; it is 0 when CMP is
  present and `sharesHeld = 0`.
- Overselling is blocked at entry (total sold may never exceed `T`). Imported
  violations remain visible and flagged `MISMATCH`; formula clamps nothing
  except display of "shares held" as `max0`.
- Not Allotted / no allotment ⇒ no valid sales (validation `MISMATCH`), all sale
  money values 0.

Test F: T 118, D 14,986; sell 50 @150, charges 100 → gross 7,500.00, net
7,400.00, cost sold 6,350.00, net realised P/L 1,050.00, shares held 68, cost
held 8,636.00, unrealised (CMP 160) = 68×160 − 8,636 = 2,244.00.
Test G: credit 4,000 on that sale → credited 4,000, pending 3,400, PART_RECEIVED.

## 9. Allotment screen derived fields

```
allotmentPrice         = allotmentPriceOverride ?? applicationPrice
allotmentAmount        = round2(sharesAllotted × allotmentPrice)  (ALLOTTED only; else 0)
amountDebited          = actualDebit (§3.1)
shouldBeUnblocked      = ALLOTTED ? max0(moneyCommitted − actualDebit) : moneyCommitted
unblockedSoFar         = released
refundStillPending     = max0(shouldBeUnblocked − unblockedSoFar)
check                  = validation of the allotment + parent application
```
Not Allotted: sharesAllotted stored/displayed 0, amountDebited 0, entire
eligible committed amount becomes refundable.

## 10. Derived application status & filters

Exact workbook formula (A-18 corrected):
```
if stage = REJECTED:
    refundPending > 0 ? REFUND_PENDING : REJECTED
else if allotmentResult = null:
    stage = DRAFT ? DRAFT
    : (ipo.allotmentDate != null && today >= ipo.allotmentDate) ? ALLOTMENT_PENDING : stage
else if refundPending > 0: REFUND_PENDING
else if allotmentResult = NOT_ALLOTTED:
    released > 0 ? REFUND_RECEIVED : NOT_ALLOTTED
else if sharesAllotted > 0 && sharesHeld <= 0 && saleCreditPending = 0: COMPLETED
else: ALLOTTED
```
Status labels: `Draft, Submitted, Payment Pending, Mandate Approved,
Application Confirmed, Rejected, Allotment Pending, Allotted, Not Allotted,
Refund Pending, Refund Received, Completed`.

`financialYear` & `month` of an application use `applicationDate`.
`lastRefundDate` = max refund date.
`rowCheck` = worst severity of all validation results for the application.

## 11. Reports

### 11.1 IPO-wise (one row per non-archived IPO)
Fields per §1. `allotmentRatio = successful / (successful + unsuccessful)`
(null when both zero; unsuccessful = result NOT_ALLOTTED). `returnPct =
netRealisedPnl / costSold` (null if 0).

### 11.2 Account-wise (one row per non-archived account)
Let `S` = non-archived applications with this account.
```
applications        = |S|
successful          = count(allotmentResult = ALLOTTED)
unsuccessful        = count(allotmentResult = NOT_ALLOTTED)
successPct          = successful / (successful + unsuccessful)        (null if denominator 0)
amountApplied       = Σ applicationAmount
currentlyBlocked    = Σ stillBlocked
invested            = Σ actualDebit
refundsReleased     = Σ released
saleCreditsReceived = Σ bankCredits.amountCredited where creditedAccount = this account (by credit_date)
netRealisedPnl      = Σ netRealisedPnl
```

### 11.3 Monthly & financial-year P&L (transaction-date basis)
For each month (YYYY-MM) and FY:
```
investment          = Σ applications.actualDebit where allotment.allotmentDate in period
netSaleValue        = Σ sales.netSaleAmount where sale.saleDate in period
costOfSharesSold    = Σ sales.costOfSharesSold where sale.saleDate in period
netRealisedPnl      = Σ sales.netRealisedPnl where sale.saleDate in period
bankCredits         = Σ bankCredits.amountCredited where creditDate in period
bankCreditsFriend / bankCreditsSelf  = split by creditedAccount.ownerType
```
Yearly = Apr–Mar aggregates; All-time = all periods. Months with no activity may
be shown with zeros (default: last 12 months in current FY or a chosen FY).

### 11.4 History
Filtered application rows (FY and Month on applicationDate, IPO, holder,
method, allotment result, application status). Columns: App ID, IPO,
Application Date, Holder, Method, Lots, Application Amount, Allotment Result,
Shares Allotted, Actual Debit, Released, Refund Pending. CSV and PDF export of
the current filtered set.

## 12. Dashboard (see A-19 for filter semantics)

Application-derived cards, computed over `F` = applications matching dashboard
filters (FY/month on applicationDate, IPO label "ID | Name", IPO type,
account holder, method, derived application status):
```
totalApplications  = |{a ∈ F : stage ∉ {DRAFT}}|
activeApplications = |{a ∈ F : allotmentResult = null
                        ∧ derivedStatus ∉ {DRAFT, REJECTED}}|
iposAllotted       = number of distinct IPOs in F having an ALLOTTED app
                     (workbook: sum of First-Win-For-IPO flag)
ipoInvestment      = Σ a.applicationAmount       (workbook E8, not actualDebit)
fundsBlocked       = Σ a.stillBlocked
refundsPending     = Σ a.refundPending
sharesAllotted     = Σ a.sharesAllotted
sharesSold         = Σ a.sharesSold
netSaleProceeds    = Σ a.netSaleValue
netRealisedPnl     = Σ a.netRealisedPnl
```
All-time / unfiltered cards (not affected by application filters):
```
totalIposTracked           = count(non-archived IPOs)
totalTransferredToFriend   = A = Σ transfers.amount
availableWithFriend        = freeBalanceWithFriend (workbook B13)
returnsRequested           = Σ returns.amount where status = REQUESTED
```
Current IPO activity: Upcoming / Open = count of IPOs whose current status is
UPCOMING / OPEN (IPO filter / type may narrow; not otherwise affected by
application filters). Applications Submitted = count in F with stage ∉ {DRAFT,
REJECTED}; Allotment Pending = count in F with result null ∧ stage ∉ {DRAFT,
REJECTED}; Refund Pending = count in F with refundPending > 0.

Pending actions (all-time unless noted; each navigates to a filtered list):
```
applicationsToConfirm    = stage = DRAFT
mandatesToApprove        = mandateStatus = PENDING ∧ stage ∉ {DRAFT, REJECTED}
allotmentsToUpdate       = result = null ∧ stage ∉ {DRAFT, REJECTED}
                           ∧ (ipo.allotmentDate = null ∨ ipo.allotmentDate ≤ today)
refundsPendingCount      = refundPending > 0
salesAwaitingCredit      = count(sales with creditPending > 0)
transferMismatches       = count(transfers with unusedFromTransfer < 0)
reconciliationMismatch   = reconciliationDifference ≠ 0 ∨ freeBalanceWithFriend < 0
                           ∨ (any application with release + debit > committed)
validationErrors         = records with rowCheck ∈ {ACTION_REQUIRED, MISMATCH}
```

## 13. Validation rules (engine)

Severities: `OK < PENDING < ACTION_REQUIRED < MISMATCH` (A-24). Each result
carries record type, record code, code, message, actual vs expected values, and
underlying IDs for drill-down.

### Application
| Code | Condition | Severity |
|---|---|---|
| APP_MISSING_IPO / APP_MISSING_ACCOUNT | reference unresolved (import/legacy) | MISMATCH |
| APP_DUPLICATE_NUMBER | non-blank applicationNumber appears on >1 active app | MISMATCH |
| APP_RELEASE_DEBIT_EXCEEDS_COMMITTED | released + actualDebit > moneyCommitted | MISMATCH |
| APP_DEBIT_EXCEEDS_COMMITTED | actualDebit > moneyCommitted | MISMATCH |
| APP_FRIEND_FUNDS_ON_SELF | method = SELF ∧ friendFundsLinked > 0 | MISMATCH |
| APP_LINKED_EXCEEDS_AMOUNT | friendFundsLinked > applicationAmount | MISMATCH |
| APP_SOLD_EXCEEDS_ALLOTTED | sharesSold > sharesAllotted | MISMATCH (blocked at entry) |
| APP_ALLOTTED_EXCEEDS_APPLIED | sharesAllotted > sharesApplied | MISMATCH (blocked at entry) |
| APP_SALE_WITHOUT_ALLOTMENT | sales exist ∧ no ALLOTTED allotment | MISMATCH |
| APP_FRIEND_INSUFFICIENT_FUNDS | method = FRIEND ∧ stage ∉ {DRAFT, REJECTED} ∧ friendFundsLinked < applicationAmount | ACTION_REQUIRED |
| APP_FRIEND_INSUFFICIENT_FOR_DEBIT | method = FRIEND ∧ actualDebit > friendFundsLinked | MISMATCH |
| APP_MISSING_PRICE | applicationAmount computed without price (priceUsed null) | ACTION_REQUIRED |
| APP_INVALID_LOTS | lots ≤ 0 on non-draft app | ACTION_REQUIRED |
| APP_SELF_MANDATE_NOT_APPROVED | method = SELF ∧ stage ∉ {DRAFT, REJECTED} ∧ mandateStatus ≠ APPROVED | ACTION_REQUIRED |
| APP_REJECTED_WITH_ALLOTMENT | stage = REJECTED ∧ allotment exists | MISMATCH |
| APP_ALLOTMENT_PENDING | result null ∧ stage ∉ {DRAFT, REJECTED} | PENDING |
| APP_REFUND_PENDING | refundPending > 0 | PENDING |
| APP_SALE_CREDIT_PENDING | saleCreditPending > 0 | PENDING |
| APP_STAGE_MANDATE_CONFLICT | stage = SUBMITTED ∧ mandateStatus = APPROVED (stage not advanced) | ACTION_REQUIRED (info) |

### Allotment
| Code | Condition | Severity |
|---|---|---|
| ALT_UNKNOWN_APPLICATION | FK unresolved | MISMATCH |
| ALT_DUPLICATE | >1 active allotment for an application | MISMATCH (blocked at entry) |
| ALT_MISSING_SHARES | ALLOTTED ∧ sharesAllotted ≤ 0 | ACTION_REQUIRED |
| ALT_SHARES_EXCEED_APPLIED | sharesAllotted > sharesApplied | MISMATCH (blocked) |
| ALT_NOT_ALLOTTED_WITH_SHARES | NOT_ALLOTTED ∧ sharesAllotted ≠ 0 | MISMATCH |
| ALT_MISSING_INVESTMENT | ALLOTTED ∧ (allotmentPrice null ∨ actualDebit ≤ 0) | ACTION_REQUIRED |
| ALT_EXCEEDS_COMMITTED | actualDebit > moneyCommitted | MISMATCH |
| ALT_REFUND_PENDING | refundStillPending > 0 | PENDING |

### Fund allocation
| Code | Condition | Severity |
|---|---|---|
| ALC_UNKNOWN_APPLICATION | FK unresolved | MISMATCH |
| ALC_SELF_APPLICATION | application.method = SELF | MISMATCH |
| ALC_EXCEEDS_APPLICATION | Σ allocations on app > applicationAmount | MISMATCH |
| ALC_MISSING_SOURCE_TRANSFER | transferId = null | PENDING (allowed by design) |
| ALC_NEGATIVE_FRIEND_BALANCE | freeBalanceWithFriend < 0 (reported on allocations & pool) | MISMATCH |
| ALC_ZERO_AMOUNT | amountUsed ≤ 0 | ACTION_REQUIRED |

### Transfer
| Code | Condition | Severity |
|---|---|---|
| TRF_ALLOCATIONS_EXCEED_AMOUNT | linkedToApplications > amount | MISMATCH |
| TRF_UNUSED_NEGATIVE / TRF_RECON_MISMATCH | unusedFromTransfer < 0 | MISMATCH |
| TRF_UNUSED_PENDING | unusedFromTransfer > 0 | PENDING |
| TRF_SENDER_NOT_SELF | sender account ownerType ≠ SELF | ACTION_REQUIRED (confirmation at entry) |
| TRF_RETURNS_EXCEED_UNUSED | linked RECEIVED returns > transfer amount − linked allocations + releasedBack (i.e. unused < 0) | MISMATCH |

### Sale / credit
| Code | Condition | Severity |
|---|---|---|
| SAL_UNKNOWN_APPLICATION | FK unresolved | MISMATCH |
| SAL_EXCEEDS_HELD | total sold > sharesAllotted | MISMATCH (blocked at entry) |
| SAL_CREDITS_EXCEED_NET | credited > netSaleAmount | MISMATCH (blocked at entry) |
| SAL_CREDIT_PENDING | creditPending > 0 | PENDING |
| SAL_NO_ALLOTMENT | sale on app without ALLOTTED allotment | MISMATCH |
| CRD_INVALID_AMOUNT | amountCredited ≤ 0 | ACTION_REQUIRED |

### Return
| Code | Condition | Severity |
|---|---|---|
| RET_RECEIVED_WITHOUT_DATE | status = RECEIVED ∧ receivedDate = null | ACTION_REQUIRED (blocked at entry) |
| RET_REQUESTED_PENDING | status = REQUESTED | PENDING |
| RET_EXCEEDS_AVAILABLE | RECEIVED returns push pool negative (pool check) | MISMATCH |

### Refund
| Code | Condition | Severity |
|---|---|---|
| RFD_EXCEEDS_ELIGIBLE | released + actualDebit > moneyCommitted (i.e. refund beyond eligible) | MISMATCH (override required at entry) |

Never auto-fix, auto-delete or hide records failing validation.

## 14. Required test vectors (Phase 1, JVM unit tests)

| Case | Input | Expected |
|---|---|---|
| A | price 127, lot 118, lots 1 | sharesApplied 118, applicationAmount 14,986.00 |
| B | Self, approved mandate, 14,986, no result | mandate blocked 14,986; actual debit 0; invested 0; still blocked 14,986; refund pending 0 |
| C | Transfers A 10,000, B 10,000; allocation(s) 14,986 on one friend app | linked 14,986; Σ unused 5,014 (A allocated 10,000 → unused 0; B allocated 4,986 → unused 5,014) |
| D | Not allotted friend app 14,986; refund 14,986 | debit 0, refund pending 0, free balance restored +14,986, transfers unchanged (no new transfer) |
| E | Alloc A 10,000 + B 5,000 (app total 15,000), refund 6,000 | A release 4,000, B release 2,000, Σ 6,000 |
| F | Allotted 118, debit 14,986; sell 50 @150, charges 100 | gross 7,500; net 7,400; cost sold 6,350; net P/L 1,050; shares held 68; cost held 8,636 |
| G | Net sale 7,400; credit 4,000 | credited 4,000; pending 3,400; PART_RECEIVED |
| H | Friend free 20,000; return requested 5,000; then received with date | stays 20,000; then 15,000 |
| I | Bank credit 5,000 to friend account | friend free +5,000 |
| J | Allotted 118, sold 100; attempt sale 25 | rejected by form hard block; validation flags imported attempt |
| K | Full chain: transfers → multiple apps → allotments → partial refunds → returns → sales → credits to friend & self | reconciliationDifference = 0.00 |

Extra boundary tests to add: multiple transfers/refunds/sales/credits; rounding
paise splits (largest remainder, tie-break); zero values; all-not-allotted;
allotted with zero excess; debit override; price override; unused
transfer+released+returned to zero; CMP absent; full sale; multiple friends'
accounts pooling; Self app refund not touching pool; friend app refund touching
pool; partial bank credit then full credit; over-credit MISMATCH; received
return without date; archive exclusion; FY boundaries (31 Mar / 1 Apr).

## 15. Traceability

Every derived value in the UI must offer a drill-down to its raw rows
(applications → allocations/refunds/allotment/sales/credits; friend balance →
transfers, credits to friend accounts, allocations, refunds on friend apps,
returns; sale cost → allotment debit; release → allocation list with shares).
The engine exposes `CalculationTrace` objects (inputs + intermediate values)
for tests and for the drill-down UI.
