# Database Schema (Phase 0)

Engine: Room 2.6.1 over SQLite. Schema version 1 at Phase 1; `exportSchema =
true`, JSON schema exported to `app/schemas/`.
All financial values are computed in the pure-Kotlin engine from raw rows; the
database stores **facts only** plus audit/ID/sequence metadata. No derived
balance is ever persisted.

## 1. Conventions

| Topic | Rule |
|---|---|
| Primary keys | `id INTEGER PRIMARY KEY AUTOINCREMENT` internal surrogate on every table |
| Business IDs | `code TEXT NOT NULL UNIQUE` per operational table (`IPO0001`, `ACC0001`, `APP0001`, `TRF0001`, `ALC0001`, `RFD0001`, `RET0001`, `ALT0001`, `SAL0001`, `CRD0001`); format = prefix + zero-padded counter, minimum width 4, grows naturally past 9999 |
| Foreign keys | reference internal `id`; `ON DELETE RESTRICT` everywhere; `ON UPDATE NO ACTION`; indices on every FK column |
| Money / prices | Room `TypeConverter`: `BigDecimal ↔ String` stored as plain decimal at scale 2 (`"14986.00"`). Never REAL/INTEGER paise, never Float/Double. Room queries never SUM money; the Kotlin engine sums `BigDecimal`s |
| Shares / lots | `INTEGER` (whole units) |
| Dates | `TEXT` ISO-8601 `YYYY-MM-DD` (sortable, timezone-free); transaction time `HH:mm` |
| Timestamps | `created_at` / `updated_at` `INTEGER` epoch millis (UTC) |
| Soft delete | `archived_at INTEGER NULL` on operational tables; non-null = archived (excluded from all calculations and validation) |
| Active record | `archived_at IS NULL` |
| Enums | stored as uppercase TEXT through per-enum converters; values validated at the repository boundary |
| Currency | INR only; display formatting `en-IN` grouping (no currency stored per row) |

### Enum values (v1, workbook-reconciled)
- `IpoType`: `MAINBOARD`, `SME`
- `OwnerType`: `SELF`, `FRIEND`, `OTHER`
- `AccountStatus`: `ACTIVE`, `INACTIVE`
- `ApplicationMethod`: `SELF`, `FRIEND`
- `ApplicationStage`: `DRAFT`, `SUBMITTED`, `PAYMENT_PENDING`, `MANDATE_APPROVED`, `APPLICATION_CONFIRMED`, `REJECTED`
- `MandateStatus`: `PENDING`, `APPROVED`, `REJECTED`, `NOT_REQUIRED`
- `IpoStatus` (for `status_override`): `UPCOMING`, `OPEN`, `CLOSED`, `ALLOTMENT_PENDING`, `ALLOTTED`, `NOT_ALLOTTED`, `LISTED`, `COMPLETED`
- `ReturnStatus`: `REQUESTED`, `RECEIVED`, `CANCELLED`
- `AllotmentResult`: `ALLOTTED`, `NOT_ALLOTTED`
- `AppliedThrough`, `Category`, `TransferMode`, `ApplicationPlatform`: lookup values (TEXT, default lists editable in Settings; seed lists in `docs/WORKBOOK_RECONCILIATION.md` §2)

## 2. ER diagram

```mermaid
erDiagram
    IPOS ||--o{ APPLICATIONS : "is applied in"
    ACCOUNTS ||--o{ APPLICATIONS : "used by"
    ACCOUNTS ||--o{ FUND_TRANSFERS : "sender of"
    ACCOUNTS ||--o{ REFUNDS : "released to"
    ACCOUNTS ||--o{ RETURNS : "received in"
    ACCOUNTS ||--o{ BANK_CREDITS : "credited to"
    FUND_TRANSFERS ||--o{ FUND_ALLOCATIONS : "sources (optional)"
    FUND_TRANSFERS ||--o{ RETURNS : "settled by (optional)"
    APPLICATIONS ||--o{ FUND_ALLOCATIONS : "funded by"
    APPLICATIONS ||--o{ REFUNDS : "released from"
    APPLICATIONS ||--o| ALLOTMENTS : "has at most one"
    APPLICATIONS ||--o{ SALES : "sold via"
    SALES ||--o{ BANK_CREDITS : "credited by"

    IPOS {
      int id PK
      text code UK
      text name
      text ipo_type
      text open_date
      text close_date
      text allotment_date
      text listing_date
      text price_min
      text price_max
      text final_issue_price
      int lot_size
      text max_investment
      text listing_price
      text current_market_price
      text status_override
      text remarks
      int archived_at
    }
    ACCOUNTS {
      int id PK
      text code UK
      text holder_name
      text owner_type
      text bank_name
      text nickname
      text demat_id_masked
      text upi_id
      text application_platform
      text status
      text remarks
      int archived_at
    }
    APPLICATIONS {
      int id PK
      text code UK
      int ipo_id FK
      text application_date
      int account_id FK
      text application_method
      text applied_through
      text application_number
      text upi_payment_ref
      text category
      int lots
      text price_override
      text application_stage
      text mandate_status
      text remarks
      int archived_at
    }
    FUND_TRANSFERS {
      int id PK
      text code UK
      text transaction_date
      text transaction_time
      text amount
      text transfer_mode
      int sender_account_id FK
      text receiver
      text utr_reference
      text purpose
      text remarks
      int archived_at
    }
    FUND_ALLOCATIONS {
      int id PK
      text code UK
      int transfer_id FK "nullable"
      int application_id FK
      text amount_used
      text utilization_date
      text remarks
      int archived_at
    }
    REFUNDS {
      int id PK
      text code UK
      int application_id FK
      text refund_date
      text amount_released
      int released_to_account_id FK
      text reference
      text remarks
      int archived_at
    }
    RETURNS {
      int id PK
      text code UK
      text request_date
      text amount
      text status
      text received_date
      int transfer_id FK "nullable"
      int received_in_account_id FK "nullable"
      text utr_reference
      text remarks
      int archived_at
    }
    ALLOTMENTS {
      int id PK
      text code UK
      int application_id FK "unique"
      text allotment_date
      text result
      int shares_allotted
      text allotment_price_override
      text debit_override
      text remarks
    }
    SALES {
      int id PK
      text code UK
      int application_id FK
      text sale_date
      int shares_sold
      text selling_price
      text charges
      text remarks
      int archived_at
    }
    BANK_CREDITS {
      int id PK
      text code UK
      int sale_id FK
      text credit_date
      text amount_credited
      int account_id FK
      text utr_reference
      text remarks
      int archived_at
    }
    AUDIT_LOGS {
      int id PK
      int timestamp
      text action
      text entity_type
      text record_code
      text previous_values
      text new_values
      text reason
    }
    ID_SEQUENCES {
      text prefix PK
      int last_number
    }
    LOOKUP_VALUES {
      int id PK
      text list_key
      text value
      int sort_order
      int is_active
    }
```

## 3. Table definitions

Every operational table also has `created_at INTEGER NOT NULL`,
`updated_at INTEGER NOT NULL`, and (unless noted) `archived_at INTEGER NULL`.

### `ipos`
| Column | Type | Null | Constraint / note |
|---|---|---|---|
| id | INTEGER | no | PK autoincrement |
| code | TEXT | no | unique (`IPO…`) |
| name | TEXT | no | non-blank |
| company_name | TEXT | no | default `''` |
| ipo_type | TEXT | no | `MAINBOARD`/`SME` |
| open_date, close_date, allotment_date, listing_date | TEXT | yes | ISO date |
| price_min, price_max, final_issue_price | TEXT | yes | decimal, ≥ 0 |
| lot_size | INTEGER | no | > 0 (validation; 0 allowed in import staging) |
| max_investment | TEXT | yes | decimal |
| listing_price, current_market_price | TEXT | yes | decimal, ≥ 0 |
| status_override | TEXT | yes | enum, nullable |
| remarks | TEXT | no | default `''` |

Indexes: unique `code`; `name`.

### `accounts`
| Column | Type | Null | Constraint / note |
|---|---|---|---|
| id | INTEGER | no | PK |
| code | TEXT | no | unique (`ACC…`) |
| holder_name | TEXT | no | |
| owner_type | TEXT | no | `SELF`/`FRIEND` |
| bank_name, nickname, demat_id_masked, upi_id, application_platform | TEXT | yes | demat only masked form; no full account numbers/passwords/PIN/OTP/card data ever requested |
| status | TEXT | no | `ACTIVE` default |
| remarks | TEXT | no | default `''` |

Indexes: unique `code`; `owner_type`; `holder_name`; `nickname`.

### `applications`
| Column | Type | Null | Constraint / note |
|---|---|---|---|
| id | INTEGER | no | PK |
| code | TEXT | no | unique (`APP…`) |
| ipo_id | INTEGER | no | FK → `ipos.id` RESTRICT, indexed |
| application_date | TEXT | no | ISO date |
| account_id | INTEGER | no | FK → `accounts.id` RESTRICT, indexed |
| application_method | TEXT | no | `SELF`/`FRIEND` |
| applied_through | TEXT | yes | |
| application_number | TEXT | yes | duplicate check among non-blank (repository tx + import validator) |
| upi_payment_ref | TEXT | yes | |
| category | TEXT | yes | lookup |
| lots | INTEGER | no | ≥ 0 in storage; form requires ≥ 1 for non-draft |
| price_override | TEXT | yes | decimal > 0 |
| application_stage | TEXT | no | `DRAFT` default |
| mandate_status | TEXT | no | `PENDING` default |
| remarks | TEXT | no | default `''` |

Indexes: unique `code`; `ipo_id`; `account_id`; `application_date`;
`application_number`; `application_method`; `application_stage`.

### `fund_transfers`
| Column | Type | Null | Constraint / note |
|---|---|---|---|
| id, code | | no | PK; unique `TRF…` |
| transaction_date | TEXT | no | ISO date |
| transaction_time | TEXT | yes | `HH:mm` |
| amount | TEXT | no | decimal > 0 |
| transfer_mode | TEXT | yes | lookup |
| sender_account_id | INTEGER | no | FK → `accounts.id` RESTRICT; normally a SELF account (flagged otherwise) |
| receiver | TEXT | no | free text (friend / destination note) |
| utr_reference | TEXT | yes | |
| purpose, remarks | TEXT | no | default `''` |

Indexes: unique `code`; `transaction_date`; `sender_account_id`; `utr_reference`.

### `fund_allocations`
| Column | Type | Null | Constraint / note |
|---|---|---|---|
| id, code | | no | PK; unique `ALC…` |
| transfer_id | INTEGER | **yes** | FK → `fund_transfers.id` RESTRICT; nullable by spec (unknown source) |
| application_id | INTEGER | no | FK → `applications.id` RESTRICT, indexed |
| amount_used | TEXT | no | decimal > 0 |
| utilization_date | TEXT | no | ISO date |
| remarks | TEXT | no | default `''` |

Indexes: unique `code`; `transfer_id`; `application_id`; `utilization_date`.

### `refunds`
| Column | Type | Null | Constraint / note |
|---|---|---|---|
| id, code | | no | PK; unique `RFD…` |
| application_id | INTEGER | no | FK → `applications.id` RESTRICT, indexed |
| refund_date | TEXT | no | ISO date |
| amount_released | TEXT | no | decimal > 0 |
| released_to_account_id | INTEGER | no | FK → `accounts.id` RESTRICT |
| reference | TEXT | yes | |
| remarks | TEXT | no | default `''` |

Indexes: unique `code`; `application_id`; `refund_date`; `released_to_account_id`.

### `returns`
| Column | Type | Null | Constraint / note |
|---|---|---|---|
| id, code | | no | PK; unique `RET…` |
| request_date | TEXT | no | ISO date |
| amount | TEXT | no | decimal > 0 |
| status | TEXT | no | `REQUESTED` / `RECEIVED` |
| received_date | TEXT | yes | required (form + validation) when status = RECEIVED |
| transfer_id | INTEGER | yes | FK → `fund_transfers.id` RESTRICT (optional original-transfer link) |
| received_in_account_id | INTEGER | yes | FK → `accounts.id` RESTRICT; optional per workbook (not required; recommended when RECEIVED) |
| utr_reference | TEXT | yes | |
| remarks | TEXT | no | default `''` |

Indexes: unique `code`; `request_date`; `status`; `transfer_id`; `received_in_account_id`.

### `allotments`
| Column | Type | Null | Constraint / note |
|---|---|---|---|
| id, code | | no | PK; unique `ALT…` |
| application_id | INTEGER | no | FK → `applications.id` RESTRICT; **UNIQUE index** (one per application) |
| allotment_date | TEXT | no | ISO date |
| result | TEXT | no | `ALLOTTED` / `NOT_ALLOTTED` |
| shares_allotted | INTEGER | no | default 0; > 0 when ALLOTTED (form hard block), 0 when NOT_ALLOTTED |
| allotment_price_override | TEXT | yes | decimal > 0 |
| debit_override | TEXT | yes | decimal ≥ 0 |
| remarks | TEXT | no | default `''` |

Indexes: unique `code`; unique `application_id`. No `archived_at`: allotments are
edited in place or hard-deleted only when the application has no active sale
(full old values go to `audit_logs`).

### `sales`
| Column | Type | Null | Constraint / note |
|---|---|---|---|
| id, code | | no | PK; unique `SAL…` |
| application_id | INTEGER | no | FK → `applications.id` RESTRICT, indexed |
| sale_date | TEXT | no | ISO date |
| shares_sold | INTEGER | no | > 0 |
| selling_price | TEXT | no | decimal > 0 |
| charges | TEXT | no | default `0.00`, ≥ 0 |
| remarks | TEXT | no | default `''` |

Indexes: unique `code`; `application_id`; `sale_date`.

### `bank_credits`
| Column | Type | Null | Constraint / note |
|---|---|---|---|
| id, code | | no | PK; unique `CRD…` |
| sale_id | INTEGER | no | FK → `sales.id` RESTRICT, indexed |
| credit_date | TEXT | no | ISO date |
| amount_credited | TEXT | no | decimal > 0 |
| account_id | INTEGER | no | FK → `accounts.id` RESTRICT, indexed (credited account) |
| utr_reference | TEXT | yes | |
| remarks | TEXT | no | default `''` |

Indexes: unique `code`; `sale_id`; `account_id`; `credit_date`.

### `audit_logs` (append-only)
| Column | Type | Null | Note |
|---|---|---|---|
| id | INTEGER | no | PK autoincrement |
| timestamp | INTEGER | no | epoch millis UTC |
| action | TEXT | no | `CREATED`, `UPDATED`, `DELETED`, `ARCHIVED`, `RESTORED`, `BACKUP`, `RESTORE`, `IMPORT`, `REVERSED` |
| entity_type | TEXT | no | e.g. `APPLICATION`, `REFUND`, `DATABASE` |
| record_code | TEXT | no | business code (or scope for backup/import) |
| previous_values | TEXT | yes | JSON object of changed/removed fields |
| new_values | TEXT | yes | JSON object of created/changed fields |
| reason | TEXT | yes | user-supplied reason for overrides / deletions |

Indexes: `timestamp`; `(entity_type, record_code)`.
Immutability: DAO exposes only `insert` and read queries; a SQLite trigger
created in the Room callback rejects `UPDATE`/`DELETE` on `audit_logs`
(`RAISE(ABORT, 'audit_logs is append-only')`). Ordinary users cannot edit or
delete entries through the app.

### `id_sequences`
| Column | Type | Null | Note |
|---|---|---|---|
| prefix | TEXT | no | PK (`IPO`, `ACC`, `APP`, `TRF`, `ALC`, `RFD`, `RET`, `ALT`, `SAL`, `CRD`) |
| last_number | INTEGER | no | last issued number |

`nextCode(prefix)` runs inside the same Room transaction as the record insert:
`INSERT OR IGNORE …; UPDATE last_number = last_number + 1; SELECT` → format
`prefix + value.toString().padStart(4, '0')`. Never decremented or reset.
Import/restore advance `last_number = max(last_number, maxNumericSuffix)`.

### `lookup_values`
| Column | Type | Null | Note |
|---|---|---|---|
| id | INTEGER | no | PK |
| list_key | TEXT | no | e.g. `CATEGORY`, `PLATFORM`, `TRANSFER_MODE`, `BANK` |
| value | TEXT | no | |
| sort_order | INTEGER | no | default 0 |
| is_active | INTEGER | no | default 1 |

Unique index `(list_key, value)`.

### Preferences (DataStore, not SQLite)
Theme mode (system/light/dark), last-used dashboard filters (transient), backup
schedule + last backup time, optional SAF backup document URI, "sample data
seeded" flag, default application platform/category. No secrets stored.

## 4. Dependency order (for import, restore validation, and deletion)

1. `ipos`
2. `accounts`
3. `applications` → requires IPO + account
4. `fund_transfers` → requires sender account
5. `fund_allocations` → requires application; optional transfer
6. `refunds` → requires application + released-to account
7. `returns` → optional transfer; optional received-in account (recommended when RECEIVED)
8. `allotments` → requires application (unique)
9. `sales` → requires application (requires allotment shares in practice)
10. `bank_credits` → requires sale + credited account

Deletion/archive rules: block when active dependants exist (IPO ← applications;
account ← applications, transfers, refunds, returns as received-in, bank
credits; application ← allocations, refunds, sales, allotment; sale ← credits;
allotment ← sales). The confirmation dialog lists the dependants before any
action. No cascading deletes. See `BUSINESS_RULES.md` §6.

## 5. Database-level vs engine-level enforcement

| Rule | DB level | Engine / repository level |
|---|---|---|
| Unknown IPO/account/application references | FK RESTRICT | Import preview & validation (`Mismatch`) |
| One allotment per application | UNIQUE index | Form hard block + validation duplicate report (legacy/import) |
| Unique business codes | UNIQUE index | ID sequence transaction |
| Duplicate application number (non-blank) | — (partial index not expressible in Room entity) | Repository transaction check + import validator |
| Overselling, over-refund, over-allocation, over-credit, shares allotted > applied | — | Validation engine + form blocks/overrides; imported legacy data flagged, never dropped |
| Amount > 0, shares > 0, valid enums, scale ≤ 2 | column formats | Domain `require`/validators at save boundary |
| Audit immutability | SQLite triggers on `audit_logs` | DAO has no update/delete methods |

## 6. Migration strategy

- Version 1 baseline. Every later schema change bumps `@Database(version)` and
  adds an explicit `Migration(n, n+1)` covering schema + any data backfill, with
  migration tests in Phase 6.
- `exportSchema = true`; schema JSON checked in under `app/schemas/`.
- Backup/restore carries `schemaVersion`, app version, timestamp, row counts per
  table, and a SHA-256 checksum. Restore validates: SQLite `PRAGMA
  integrity_check = ok`, expected tables present, `user_version` known and
  ≤ current version, checksum matches, FK consistency (`PRAGMA
  foreign_key_check` empty) **before** replacing the live database; older
  schema versions are migrated through the same migration chain after copying
  into a staging file. Invalid backups are rejected with reasons; the live
  database is untouched.
- Destructive `fallbackToDestructiveMigration` is never enabled.

## 7. Query patterns

- Repositories expose `Flow` of active records; list screens observe DAO flows
  filtered by archive flag and indexed columns (date ranges, FK columns).
- The calculation engine consumes a consistent snapshot (all active rows needed
  for the screen/report, or a scoped snapshot for a single application) and is a
  pure function — no DB access inside it.
- Multi-record mutations (`save application`, `record refund` with allocation
  release, `save allotment`, `save sale`, `record bank credit`, `archive`,
  `commit import batch`, `restore`) run in a single `withTransaction` block
  together with the `audit_logs` insert and ID allocation.
- Dataset size is personal-finance scale (hundreds–low thousands of rows per
  table), so whole-ledger Flow recomputation in Kotlin is cheap and keeps every
  figure traceable to raw rows.
