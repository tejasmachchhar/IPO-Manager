# Field Mapping — Excel Workbook → Android / Database

Source of truth: the 21-sheet workbook structure and field lists in the written
specification. The workbook itself was not supplied (see `OPEN_QUESTIONS.md`
A-01). Stored fields live in Room tables; **computed** fields are never stored
and are produced by the calculation engine (`FINANCIAL_CALCULATIONS.md`).

## 1. Sheet → Android module → table

| # | Excel sheet | Android module / screen | Underlying table(s) |
|---|---|---|---|
| 1 | Dashboard | **Home** tab (portfolio dashboard + pending actions, clickable drill-downs) | derived from all tables |
| 2 | Entry Form | Separate guided forms under each module (no giant form): Add/Edit IPO, Account, Application, Transfer, Allocation, Refund, Return, Allotment, Sale, Bank Credit | writes to the matching table |
| 3 | IPO Master | IPOs tab → list / search / detail / form | `ipos` |
| 4 | Account Master | More → Accounts | `accounts` |
| 5 | Application Master | Applications tab → list / filters / detail / form; history view | `applications` |
| 6 | Fund Transfer Ledger | More → Funds → Transfers (also Funds tab) | `fund_transfers` |
| 7 | Fund Allocation Ledger | Funds tab → Allocations | `fund_allocations` |
| 8 | Refund Ledger | Funds tab → Refunds | `refunds` |
| 9 | Return Ledger | Funds tab → Returns | `returns` |
| 10 | Allotment Master | More → Allotments | `allotments` |
| 11 | Share Sale Ledger | More → Share Sales | `sales` |
| 12 | Bank Credit Ledger | More → Bank Credits | `bank_credits` |
| 13 | Fund Reconciliation | More → Reconciliation (friend pool statement, transfer reconciliation, drill-downs) | derived |
| 14 | IPO Reports | More → Reports → IPO-wise | derived |
| 15 | Account Reports | More → Reports → Account-wise | derived |
| 16 | Profit & Loss | More → Reports → Monthly / FY P&L | derived (sale date / allotment date / credit date) |
| 17 | History Report | More → History (filters + CSV/PDF export) | derived from `applications` + related |
| 18 | Settings | More → Settings (lookups, theme, currency, defaults, sample data) | `lookup_values`, DataStore |
| 19 | Audit Log | More → Settings → Audit Log (read-only, filterable) | `audit_logs` |
| 20 | Guide | More → Help / Guide | static in-app content |
| 21 | Data Dictionary | More → Help → Data Dictionary (field & formula reference) | static from docs |

Additional screens: **Backup & Restore** (More), **Import CSV** (More → Backup
& Import), **Reports hub**, **Pending actions** views.

## 2. IPO Master → `ipos`

| Workbook field | Kind | DB column | Notes |
|---|---|---|---|
| IPO ID | stored | `code` | `IPO0001…`, unique |
| IPO Name | stored | `name` | required |
| Company Name | stored | `company_name` | |
| IPO Type | stored | `ipo_type` | `MAINBOARD` / `SME` lookup |
| Opening Date | stored | `open_date` | ISO date |
| Closing Date | stored | `close_date` | ISO date |
| Allotment Date | stored | `allotment_date` | ISO date |
| Listing Date | stored | `listing_date` | ISO date |
| Price Min | stored | `price_min` | decimal |
| Price Max | stored | `price_max` | decimal |
| Final Issue Price | stored | `final_issue_price` | decimal |
| Lot Size | stored | `lot_size` | integer |
| Maximum Investment | stored | `max_investment` | decimal, informational |
| Listing Price | stored | `listing_price` | decimal |
| Current Market Price | stored | `current_market_price` | decimal; enables unrealised P/L |
| Status Override | stored | `status_override` | built-in status enum or blank |
| Remarks | stored | `remarks` | |
| Issue Price Used | **calc** | — | `finalIssuePrice ?? priceMax` |
| Minimum Investment | **calc** | — | `Issue Price Used × Lot Size` |
| Total Applications | **calc** | — | count of non-archived apps |
| Successful Applications | **calc** | — | result Allotted |
| Results Awaited | **calc** | — | no result, stage ∉ {Draft, Rejected} |
| Refund Pending | **calc** | — | count of apps with RefundPending > 0 |
| Shares Allotted / Sold | **calc** | — | Σ app shares allotted / sold |
| Allotment Investment | **calc** | — | Σ actual debit |
| Net Sale Value | **calc** | — | Σ net sale |
| Bank Credits | **calc** | — | Σ credits on its sales |
| Gross Realised P/L | **calc** | — | Σ (gross sale − cost sold) |
| Net Realised P/L | **calc** | — | Σ (net sale − cost sold) |
| Unrealised P/L | **calc** | — | Σ app unrealised (only where CMP present) |
| Return % on Cost Sold | **calc** | — | Net Realised P/L ÷ Σ cost sold |
| Current Status | **calc** | — | override or date-derived (A-17) |

## 3. Account Master → `accounts`

| Workbook field | Kind | DB column |
|---|---|---|
| Account ID | stored | `code` (`ACC0001…`) |
| Account Holder | stored | `holder_name` |
| Owner Type | stored | `owner_type` (`SELF` / `FRIEND`) |
| Bank Name | stored | `bank_name` |
| Account Nickname | stored | `nickname` |
| Demat ID (masked) | stored | `demat_id_masked` (never full number) |
| UPI ID | stored | `upi_id` (identifier only, no PIN) |
| Application Platform | stored | `application_platform` |
| Account Status | stored | `status` (`ACTIVE` / `INACTIVE`) |
| Remarks | stored | `remarks` |

No bank account number, password, OTP or card data is requested or stored.

## 4. Application Master → `applications`

| Workbook field | Kind | DB column / source |
|---|---|---|
| App ID | stored | `code` (`APP0001…`) |
| IPO ID | stored FK | `ipo_id` → `ipos.id` |
| Application Date | stored | `application_date` |
| Account ID | stored FK | `account_id` → `accounts.id` |
| Application Method | stored | `application_method` (`SELF` / `FRIEND`) |
| Applied Through | stored | `applied_through` |
| Application Number | stored | `application_number` (duplicate check) |
| UPI / Payment Reference | stored | `upi_payment_ref` |
| Category | stored | `category` (lookup) |
| Number of Lots | stored | `lots` |
| Price Override | stored | `price_override` |
| Application Stage | stored | `application_stage` (6 values) |
| Mandate Status | stored | `mandate_status` (`PENDING/APPROVED/REJECTED`) |
| Remarks | stored | `remarks` |
| IPO Name | **calc** | IPO |
| Account Holder | **calc** | account |
| IPO Price (= Application Price) | **calc** | `priceOverride ?? ipo.issuePriceUsed` |
| Shares Applied | **calc** | `lots × lotSize` |
| Application Amount | **calc** | `sharesApplied × applicationPrice` |
| Mandate Amount | **calc** | Self + Approved ? applicationAmount : 0 |
| Allotment Result | **calc** | allotment.result |
| Shares Allotted | **calc** | allotted result ? allotment.sharesAllotted : 0 |
| Actual Debit | **calc** | see FINANCIAL_CALCULATIONS §4 |
| Friend Funds Linked | **calc** | Σ active allocations |
| Released / Refunded | **calc** | Σ active refunds |
| Last Refund Date | **calc** | max refund_date |
| Money Committed | **calc** | Self → mandateAmount; Friend → linked |
| Outstanding | **calc** | `max(0, committed − debit − released)` |
| Still Blocked | **calc** | see A-07 |
| Refund Pending | **calc** | see A-07 |
| Friend Funds Invested | **calc** | `max(0, min(committed, linked − released))` |
| Shares Sold / Held | **calc** | Σ sales / `allotted − sold` |
| Net Sale Value | **calc** | Σ net sale |
| Bank Credited | **calc** | Σ credits on app's sales |
| Sale Credit Pending | **calc** | Σ per-sale credit pending |
| Net Realised P/L | **calc** | sales engine |
| Cost of Shares Held | **calc** | debit − Σ cost sold |
| Application Status | **calc** | derived (A-18) |
| Financial Year / Month | **calc** | from application date (Indian FY) |
| IPO Type | **calc** | IPO |
| Dashboard / History Filter Status | **calc** | derived groupings (A-18) |
| Row Check | **calc** | worst validation severity |

## 5. Fund ledgers

### Fund Transfer Ledger → `fund_transfers`
Stored: `code` (TRF), `transaction_date`, `transaction_time`, `amount`,
`transfer_mode`, `sender_account_id` (FK), `receiver`, `utr_reference`,
`purpose`, `remarks`. Derived: Linked to Applications, Released Back, Returned
(Linked), Unused From Transfer, Status (Mismatch/Pending/Reconciled) — A-11.

### Fund Allocation Ledger → `fund_allocations`
Stored: `code` (ALC), `transfer_id` (nullable FK), `application_id` (FK),
`amount_used`, `utilization_date`, `remarks`. Derived: IPO ID, IPO Name, Friend
Account Used (application account when method Friend), Application Amount,
Released Share, Net Still Used, Free Balance That Day, Check.

### Refund Ledger → `refunds`
Stored: `code` (RFD), `application_id`, `refund_date`, `amount_released`,
`released_to_account_id`, `reference`, `remarks`. Behaviour: reduces
Outstanding and Refund Pending; adds back to friend pool for Friend apps;
pro-rata release across allocations; never creates a transfer.

### Return Ledger → `returns`
Stored: `code` (RET), `request_date`, `amount`, `status`
(Requested/Received), `received_date`, `transfer_id` (optional original
transfer), `received_in_account_id`, `utr_reference`, `remarks`. Derived:
Actually Received (Received ? amount : 0), Requested Not Received (Requested ?
amount : 0), Check.

## 6. Allotment Master → `allotments`

Stored: `code` (ALT), `application_id` (unique FK), `allotment_date`, `result`
(Allotted/Not Allotted), `shares_allotted`, `allotment_price_override`,
`debit_override`, `remarks`. Derived: IPO Name, Allotment Price, Allotment
Amount, Amount Debited, Should Be Unblocked, Unblocked So Far, Refund Still
Pending, Check.

## 7. Share Sale Ledger → `sales`

Stored: `code` (SAL), `application_id`, `sale_date`, `shares_sold`,
`selling_price`, `charges` (brokerage + other charges), `remarks`. Derived: IPO
ID, IPO Name, Shares Allotted, Sold Up To This Row, Remaining After, Gross Sale
Value, Net Sale Amount, Cost of Shares Sold, Gross P/L, Net Realised P/L,
Actually Credited, Credit Pending, Bank Credit Status, Financial Year, Check.

## 8. Bank Credit Ledger → `bank_credits`

Stored: `code` (CRD), `sale_id`, `credit_date`, `amount_credited`,
`account_id` (credited account), `utr_reference`, `remarks`. Derived: IPO Name,
Owner Type, Credited To Friend, Credited To My/Other A/c (derived from the
credited account's owner type).

## 9. Non-entity screens

| Sheet | Android | Content source |
|---|---|---|
| Fund Reconciliation | Reconciliation screen | `FINANCIAL_CALCULATIONS.md` §9–10, drill-downs from transfers, allocations, refunds, returns, bank credits, applications |
| IPO Reports | Reports → IPO-wise | `FINANCIAL_CALCULATIONS.md` §12 |
| Account Reports | Reports → Account-wise | §12 |
| Profit & Loss | Reports → P&L | §12 (allotment date / sale date / credit date) |
| History Report | More → History | §12, filters listed in spec §10.4 |
| Settings | Settings screen | lookups in `lookup_values`, preferences in DataStore |
| Audit Log | Settings → Audit Log | `audit_logs` (append-only) |
| Guide | Help → Guide | `USER_GUIDE.md` condensed in-app |
| Data Dictionary | Help → Data Dictionary | field & formula reference from this doc + `FINANCIAL_CALCULATIONS.md` |

## 10. ID prefixes

| Entity | Prefix | Example |
|---|---|---|
| IPO | `IPO` | IPO0001 |
| Account | `ACC` | ACC0001 |
| Application | `APP` | APP0001 |
| Transfer | `TRF` | TRF0001 |
| Allocation | `ALC` | ALC0001 |
| Refund | `RFD` | RFD0001 |
| Return | `RET` | RET0001 |
| Allotment | `ALT` | ALT0001 |
| Sale | `SAL` | SAL0001 |
| Bank Credit | `CRD` | CRD0001 |
