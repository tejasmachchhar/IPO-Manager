# Testing Strategy (Phase 0)

Testing is mandatory for financial correctness. Rule: **nothing is marked
verified unless the test was actually executed and its output observed.**

## 1. Test layers

| Layer | Scope | Tooling | Where it runs |
|---|---|---|---|
| L1 — Financial engine unit tests | Every formula in `FINANCIAL_CALCULATIONS.md` (IPO, application, release allocation, transfers, returns, friend pool, reconciliation, allotment, sales, credits, reports, dashboard, FY/month) | JUnit4, pure Kotlin (`domain/calc`), no Android | JVM: `./gradlew :app:testDebugUnitTest` |
| L2 — Validation engine unit tests | Every rule code/severity in `FINANCIAL_CALCULATIONS.md` §13, including pass/fail/edge inputs | JUnit4 | JVM |
| L3 — Repository / Room tests | ID sequence atomicity, FK restrict, unique allotment index, transaction rollback, audit append-only triggers, archive exclusion, migrations | Room + AndroidX test (instrumented) or equivalent DB harness; executed only if a device/emulator is available | Android instrumented |
| L4 — Import / backup tests | CSV parse/validate/confirm, duplicate detection, missing refs, backup package validation (corrupt checksum, missing table, older schema), restore safety | JUnit for pure logic; instrumented for file/DB swap | JVM + Android |
| L5 — UI tests | Form hard blocks, override confirmations with reason, live computed previews, navigation from pending actions, exports | Compose UI test (instrumented) / manual checklist where no emulator | Android |
| L6 — End-to-end reconciliation | Scenario "K": full lifecycle chain; compare engine totals and difference = ₹0.00 | JUnit scenario tests building a `LedgerSnapshot` | JVM |

No emulator/device availability has been confirmed yet. L3/L5 feasibility will
be recorded honestly in `TEST_REPORT.md` (if not executed, status stays
"Not run" — not "passed").

## 2. Mandatory vectors (from user spec §17)

Each becomes one or more named tests. Expected values come from
`FINANCIAL_CALCULATIONS.md` §14:

- **A** Application amount: 118 shares × ₹127 = ₹14,986.00.
- **B** Self + approved mandate, no result: blocked 14,986; actual debit 0;
  invested 0; still blocked 14,986; refund pending 0.
- **C** Two transfers 10,000 each; 14,986 allocated on one friend app: linked
  14,986; unused totals 5,014 (A 0, B 5,014 with per-transfer allocations).
- **D** Not allotted friend app 14,986; refund 14,986: debit 0, refund pending
  0, friend free balance restored, transfer count unchanged.
- **E** Alloc A 10,000 + B 5,000, refund 6,000: release A 4,000, B 2,000,
  total 6,000.
- **F** Allotted 118, debit 14,986; sale 50 @ 150, charges 100: gross 7,500;
  net 7,400; cost sold 6,350; net realised P/L 1,050; held 68; cost held 8,636.
- **G** Credit 4,000 against net sale 7,400: credited 4,000; pending 3,400;
  `PART_RECEIVED`.
- **H** Friend free 20,000; return requested 5,000 → still 20,000; received
  with date → 15,000.
- **I** Sale credit 5,000 into friend account → free +5,000.
- **J** Allotted 118, sold 100, attempt 25 → blocked (repository/form); engine
  flags imported 125-sold data as `MISMATCH`.
- **K** Full chain scenario with multiple transfers, applications, allotments,
  partial refunds, returns, sales, credits to friend and self accounts →
  reconciliation difference = 0.00 and every bucket verified.

## 3. Additional test categories (planned)

1. **Release allocator**: 2/3/N allocations; paise rounding (largest remainder,
   tie-break by code); total equals refund exactly; R > L over-release; L = 0;
   zero refund; cumulative multi-refund idempotence; refunds on self apps.
2. **Transfers**: unused = 0 Reconciled, > 0 Pending, < 0 Mismatch; released
   back raising unused; received returns reducing unused; requested returns not
   reducing; unlinked allocations excluded from transfer but included in pool.
3. **Friend pool**: clean chain difference 0; over-release difference negative
   with diagnostic; allocations on self apps bucket H; credits to self accounts
   excluded; requested returns excluded; pending-result blocked money in E;
   allotted excess in F; negative pool flagged.
4. **Application states**: each derived status branch; refund pending for
   allotted-with-excess, not-allotted, rejected; pending result → refund
   pending 0 and still blocked outstanding; debit override; price override
   precedence (app override → final issue price → price max); not-allotted with
   overrides ignored; mandate pending/rejected; draft handling.
5. **Sales/cost**: multiple sales order independence; sold-up-to-row; remaining;
   full sale; zero charges; CMP absent → null unrealised; CMP present → formula;
   debit override affects cost basis; charges > gross negative net flagged.
6. **Allotment**: unique per application; shares > applied flagged/blocked;
   not allotted with shares flagged; missing shares/price validation.
7. **Bank credits**: multiple partial credits; exact full; over-credit mismatch;
    credited to friend vs self classification.
8. **FY/month**: 31 Mar vs 1 Apr boundary; month labels; P&L period buckets use
   allotment date / sale date / credit date respectively.
9. **Reports**: IPO-wise and account-wise totals vs engine primitives;
   allocation ratio and return % denominators zero → null; history filters.
10. **Dashboard**: application metrics filter-sensitive; friend pool and
    all-time cards invariant under application filters; pending action counts.
11. **Money & formatting**: scale 2, HALF_UP, reject >2 decimals, Indian
    grouping (e.g. `12,34,567.89`), no float anywhere (static check for
    `Float`/`Double` in domain source as an extra guard).
12. **IDs & audit**: sequential, non-reused after delete, import advances
    sequence, audit before/after JSON, append-only enforcement.
13. **Persistence & lifecycle**: data survives Room reopen; archive hides from
    engine; restore-from-backup roundtrip identical calculations.
14. **Migration**: v1 schema export present; each future migration tested.

## 4. Test design rules

- Build snapshots with small test-data builders (e.g. `snapshot { ipo(...);
  account(...); app(...) }`) that mirror DB rows exactly; no mocking of the
  engine internals.
- Each test asserts exact `BigDecimal` values using `compareTo == 0` after
  scale-2 expectation (money) and checks `scale` where relevant.
- Property-style checks (e.g. Σ release shares == refund for many random
  splits) implemented as loops over deterministic cases (no extra libraries).
- Regression tests are added for every bug fixed.

## 5. Phase gates

- **Phase 1 gate:** L1 + L2 test classes for formulas, money, FY, release
  allocator, reconciliation basics, and all vectors A–J logic (engine level)
  pass; build (`assembleDebug`) succeeds.
- **Phase 3 gate:** L1/L2 for friend pool/reconciliation incl. K pass.
- **Phase 4 gate:** F, G, J and sales/credit suites pass.
- **Phase 6 gate:** import/backup validation tests pass; DB roundtrip verified.
- **Phase 7 gate:** all tests pass; release APK built; TEST_REPORT contains only
  executed results.

## 6. Manual QA checklist (for phases without emulator)

Each phase's UI work is checked via: compile, unit tests on underlying use
cases, code review of composables for "no calculation in UI", and — if an
emulator/device becomes available — scripted manual smoke flows (create IPO →
account → app → allocate → allot → sell → credit → reports; backup/restore;
import preview). Not-yet-executed items stay listed as "Not run".
