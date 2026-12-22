package com.ipomanager.app.domain.calc

import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.LocalDate

enum class CheckSeverity { OK, PENDING, ACTION_REQUIRED, MISMATCH }

data class CheckResult(val severity: CheckSeverity, val message: String) {
    val isOk: Boolean get() = severity == CheckSeverity.OK
}

data class ApplicationComputed(
    val app: Application,
    val ipo: Ipo?,
    val account: Account?,
    val ipoName: String,
    val accountHolder: String,
    val ipoPrice: BigDecimal?,
    val sharesApplied: Int,
    val applicationAmount: BigDecimal,
    val mandateAmount: BigDecimal,
    val allotmentResult: AllotmentResult?,
    val sharesAllotted: Int,
    val actualDebit: BigDecimal,
    val friendFundsLinked: BigDecimal,
    val released: BigDecimal,
    val lastRefundDate: LocalDate?,
    val moneyCommitted: BigDecimal,
    val outstanding: BigDecimal,
    val stillBlocked: BigDecimal,
    val refundPending: BigDecimal,
    val friendFundsInvested: BigDecimal,
    val sharesSold: Int,
    val sharesHeld: Int,
    val netSaleValue: BigDecimal,
    val bankCredited: BigDecimal,
    val saleCreditPending: BigDecimal,
    val netRealisedPnl: BigDecimal,
    val costOfSharesHeld: BigDecimal,
    val status: ApplicationStatus,
    val financialYear: String,
    val month: String,
    val ipoType: IpoType?,
    val sales: List<SaleComputed>,
    val rowCheck: CheckResult,
) {
    val ipoCode: String get() = ipo?.code ?: "NOT FOUND"
    val ipoLabel: String get() = ipo?.let { "${it.code} | ${it.name}" } ?: "NOT FOUND"
}

data class SaleComputed(
    val sale: Sale,
    val app: Application,
    val ipoId: Long?,
    val ipoName: String,
    val sharesAllotted: Int,
    val soldUpToRow: Int,
    val remainingAfter: Int,
    val grossSaleValue: BigDecimal,
    val netSaleAmount: BigDecimal,
    val costOfSharesSold: BigDecimal,
    val grossPnl: BigDecimal,
    val netRealisedPnl: BigDecimal,
    val actuallyCredited: BigDecimal,
    val creditPending: BigDecimal,
    val creditStatus: CreditStatus,
    val financialYear: String,
    val check: CheckResult,
)

data class AllotmentComputed(
    val allotment: Allotment,
    val app: ApplicationComputed?,
    val ipoName: String,
    val allotmentPrice: BigDecimal,
    val allotmentAmount: BigDecimal,
    val amountDebited: BigDecimal,
    val shouldBeUnblocked: BigDecimal,
    val unblockedSoFar: BigDecimal,
    val refundStillPending: BigDecimal,
    val check: CheckResult,
)

data class FundTransferComputed(
    val transfer: FundTransfer,
    val linkedToApplications: BigDecimal,
    val releasedBack: BigDecimal,
    val returnedLinked: BigDecimal,
    val unusedFromTransfer: BigDecimal,
    val status: TransferStatus,
)

data class AllocationComputed(
    val allocation: FundAllocation,
    val ipoId: Long?,
    val ipoName: String,
    val friendAccountUsed: String,
    val applicationAmount: BigDecimal?,
    val releasedShare: BigDecimal,
    val netStillUsed: BigDecimal,
    val freeBalanceThatDay: BigDecimal,
    val check: CheckResult,
)

data class RefundComputed(
    val refund: Refund,
    val ipoName: String,
    val applicationMethod: ApplicationMethod?,
    val freedWithFriend: BigDecimal,
)

data class ReturnComputed(
    val record: ReturnRecord,
    val actuallyReceived: BigDecimal,
    val requestedNotReceived: BigDecimal,
    val check: CheckResult,
)

data class BankCreditComputed(
    val credit: BankCredit,
    val ipoName: String,
    val ownerType: OwnerType?,
    val creditedToFriend: BigDecimal,
    val creditedToMyOrOther: BigDecimal,
)

data class IpoComputed(
    val ipo: Ipo,
    val issuePriceUsed: BigDecimal,
    val minimumInvestment: BigDecimal,
    val applications: Int,
    val successfulApps: Int,
    val unsuccessfulApps: Int,
    val resultsAwaited: Int,
    val refundPending: BigDecimal,
    val sharesAllotted: Int,
    val sharesSold: Int,
    val allotmentInvestment: BigDecimal,
    val netSaleValue: BigDecimal,
    val bankCredits: BigDecimal,
    val grossRealisedPnl: BigDecimal,
    val netRealisedPnl: BigDecimal,
    val costOfSharesSold: BigDecimal,
    val unrealisedPnl: BigDecimal?,
    val returnOnCostRatio: BigDecimal?,
    val currentStatus: IpoStatus?,
    val label: String,
)

data class IntegrityCheck(val name: String, val count: Int, val status: String)

data class Reconciliation(
    val transferredByMe: BigDecimal,
    val saleProceedsInFriendAccounts: BigDecimal,
    val totalReachedFriend: BigDecimal,
    val returnedToMeActuallyReceived: BigDecimal,
    val investedInAllottedShares: BigDecimal,
    val blockedInActiveIpos: BigDecimal,
    val pendingRefundNotReleased: BigDecimal,
    val availableForNewIpo: BigDecimal,
    val totalAccountedFor: BigDecimal,
    val unexplainedDifference: BigDecimal,
    val status: String,
    val releasedByRefundsCumulative: BigDecimal,
    val returnRequestedNotReceived: BigDecimal,
    val friendShouldReturnIfNotReused: BigDecimal,
    val usedButSourceUnknown: BigDecimal,
    val friendAppsStillNeedingFunds: BigDecimal,
    val totalPendingReconciliation: BigDecimal,
    val selfBlockedInOwnApplications: BigDecimal,
    val selfRefundPending: BigDecimal,
    val selfInvestedThroughOwnAccounts: BigDecimal,
    val saleProceedsToMyOrOther: BigDecimal,
    val saleProceedsAwaitingBankCredit: BigDecimal,
    val integrityChecks: List<IntegrityCheck>,
)

data class DashboardFilter(
    val financialYear: String? = null,
    val month: String? = null,
    val ipoCode: String? = null,
    val ipoType: IpoType? = null,
    val accountHolder: String? = null,
    val method: ApplicationMethod? = null,
    val status: ApplicationStatus? = null,
)

data class DashboardSummary(
    val totalIposTracked: Int,
    val totalApplications: Int,
    val activeApplications: Int,
    val iposAllotted: Int,
    val totalIpoInvestment: BigDecimal,
    val fundsBlocked: BigDecimal,
    val refundsPending: BigDecimal,
    val returnsRequestedPending: BigDecimal,
    val sharesAllotted: Int,
    val sharesSold: Int,
    val saleProceedsNet: BigDecimal,
    val netRealisedPnl: BigDecimal,
    val transferredToFriend: BigDecimal,
    val availableWithFriend: BigDecimal,
)

data class AccountReportRow(
    val account: Account,
    val applications: Int,
    val successful: Int,
    val unsuccessful: Int,
    val allotmentRatio: BigDecimal?,
    val investment: BigDecimal,
    val stillBlocked: BigDecimal,
    val actualDebit: BigDecimal,
    val released: BigDecimal,
    val bankCredits: BigDecimal,
    val netRealisedPnl: BigDecimal,
)

data class MonthlyPnlRow(
    val monthLabel: String,
    val monthStart: LocalDate,
    val investment: BigDecimal,
    val netSaleValue: BigDecimal,
    val costOfSharesSold: BigDecimal,
    val netRealisedPnl: BigDecimal,
    val bankCredits: BigDecimal,
)

data class FinancialYearPnl(
    val fyLabel: String,
    val rows: List<MonthlyPnlRow>,
    val totalInvestment: BigDecimal,
    val totalNetSaleValue: BigDecimal,
    val totalCostOfSharesSold: BigDecimal,
    val totalNetRealisedPnl: BigDecimal,
    val totalBankCredits: BigDecimal,
)

data class AllTimeSummary(
    val totalAllotmentInvestment: BigDecimal,
    val totalSharesAllotted: Int,
    val totalSharesSold: Int,
    val sharesStillHeld: Int,
    val averageSellingPrice: BigDecimal,
    val netSaleProceedsExpected: BigDecimal,
    val bankCreditsActuallyReceived: BigDecimal,
    val grossRealisedPnl: BigDecimal,
    val netRealisedPnl: BigDecimal,
    val costOfSharesStillHeld: BigDecimal,
    val unrealisedPnl: BigDecimal?,
    val netReturnOnCostOfSharesSold: BigDecimal?,
)

data class HistoryFilter(
    val financialYear: String? = null,
    val ipoCode: String? = null,
    val accountHolder: String? = null,
    val method: ApplicationMethod? = null,
    /** null = All; "" = Awaited (blank result); otherwise result name. */
    val result: String? = null,
)

class FinancialEngine(
    snapshot: LedgerSnapshot,
    val today: LocalDate,
) {
    private val data: LedgerSnapshot = snapshot.activeOnly()

    val ipoById: Map<Long, Ipo> = data.ipos.associateBy { it.id }
    val accountById: Map<Long, Account> = data.accounts.associateBy { it.id }
    val appById: Map<Long, Application> = data.applications.associateBy { it.id }
    val saleById: Map<Long, Sale> = data.sales.associateBy { it.id }
    val transferById: Map<Long, FundTransfer> = data.fundTransfers.associateBy { it.id }

    private val allotmentsByApp: Map<Long, List<Allotment>> =
        data.allotments.sortedBy { it.code }.groupBy { it.applicationId }
    private val allocationsByApp: Map<Long, List<FundAllocation>> =
        data.fundAllocations.sortedBy { it.code }.groupBy { it.applicationId }
    private val refundsByApp: Map<Long, List<Refund>> =
        data.refunds.sortedBy { it.code }.groupBy { it.applicationId }
    private val salesByApp: Map<Long, List<Sale>> =
        data.sales.sortedWith(compareBy({ it.saleDate }, { it.code })).groupBy { it.applicationId }
    private val creditsBySale: Map<Long, List<BankCredit>> =
        data.bankCredits.groupBy { it.saleId }

    private val applicationNumberCounts: Map<String, Int> =
        data.applications.mapNotNull { it.applicationNumber?.trim()?.takeIf { n -> n.isNotEmpty() } }
            .groupingBy { it }.eachCount()

    /** Release share per allocation id, computed deterministically per application. */
    private val releaseShareByAllocation: Map<Long, BigDecimal> = buildMap {
        for (app in data.applications) {
            val allocs = allocationsByApp[app.id].orEmpty()
            val released = refundsByApp[app.id].orEmpty().fold(Money.ZERO) { acc, r -> acc + r.amountReleased }
            val shares = ReleaseCalculator.allocate(allocs, released)
            putAll(shares)
        }
    }

    private data class SaleBase(
        val allotmentResult: AllotmentResult?,
        val sharesAllotted: Int,
        val actualDebit: BigDecimal,
    )

    private val saleBases: Map<Long, SaleBase> = data.applications.associate { app ->
        val alts = allotmentsByApp[app.id].orEmpty()
        val result = alts.firstOrNull()?.result
        val sharesAllotted = alts.filter { it.result == AllotmentResult.ALLOTTED }
            .sumOf { it.sharesAllotted }
        val debit = alts.fold(Money.ZERO) { acc, alt -> acc + allotmentDebited(alt, app) }
        app.id to SaleBase(result, sharesAllotted, Money.round2(debit))
    }

    val sales: List<SaleComputed> by lazy {
        val result = mutableListOf<SaleComputed>()
        for (app in data.applications) {
            val ipo = ipoById[app.ipoId]
            val base = saleBases.getValue(app.id)
            val appName = ipo?.name ?: "NOT FOUND"
            var cumulative = 0
            for (sale in salesByApp[app.id].orEmpty()) {
                cumulative += sale.sharesSold
                val gross = Money.round2(Money.of(sale.sharesSold) * sale.sellingPrice)
                val net = Money.round2(gross - sale.charges)
                val cost = if (base.sharesAllotted > 0) {
                    Money.round2(
                        base.actualDebit.multiply(Money.of(sale.sharesSold))
                            .divide(Money.of(base.sharesAllotted), 10, RoundingMode.HALF_UP)
                    )
                } else Money.ZERO
                val grossPnl = Money.round2(gross - cost)
                val netPnl = Money.round2(net - cost)
                val credited = Money.round2(
                    creditsBySale[sale.id].orEmpty().fold(Money.ZERO) { acc, c -> acc + c.amountCredited }
                )
                val pending = Money.max0(Money.round2(net - credited))
                val status = when {
                    Money.round2(credited - net).signum() > 0 -> CreditStatus.MISMATCH
                    Money.isZero(credited) -> CreditStatus.PENDING
                    pending.signum() > 0 -> CreditStatus.PART_RECEIVED
                    else -> CreditStatus.RECEIVED
                }
                val remaining = base.sharesAllotted - cumulative
                val check = when {
                    ipo == null -> CheckResult(CheckSeverity.MISMATCH, "Mismatch: unknown application")
                    remaining < 0 -> CheckResult(CheckSeverity.MISMATCH, "Mismatch: sold more than held")
                    status == CreditStatus.MISMATCH -> CheckResult(
                        CheckSeverity.MISMATCH, "Mismatch: credit exceeds net sale"
                    )
                    pending.signum() > 0 -> CheckResult(CheckSeverity.PENDING, "Pending")
                    else -> CheckResult(CheckSeverity.OK, "Reconciled")
                }
                result += SaleComputed(
                    sale = sale,
                    app = app,
                    ipoId = ipo?.id,
                    ipoName = appName,
                    sharesAllotted = base.sharesAllotted,
                    soldUpToRow = cumulative,
                    remainingAfter = remaining,
                    grossSaleValue = gross,
                    netSaleAmount = net,
                    costOfSharesSold = cost,
                    grossPnl = grossPnl,
                    netRealisedPnl = netPnl,
                    actuallyCredited = credited,
                    creditPending = pending,
                    creditStatus = status,
                    financialYear = FinancialCalendar.financialYear(sale.saleDate),
                    check = check,
                )
            }
        }
        result.sortedWith(compareBy({ it.sale.saleDate }, { it.sale.code }))
    }

    private val salesByAppComputed: Map<Long, List<SaleComputed>> = sales.groupBy { it.sale.applicationId }

    val applications: List<ApplicationComputed> by lazy {
        data.applications.map { app -> computeApplication(app) }
            .sortedBy { it.app.code }
    }

    val applicationsByCode: Map<String, ApplicationComputed> by lazy {
        applications.associateBy { it.app.code }
    }

    val applicationsById: Map<Long, ApplicationComputed> by lazy {
        applications.associateBy { it.app.id }
    }

    private fun computeApplication(app: Application): ApplicationComputed {
        val ipo = ipoById[app.ipoId]
        val account = accountById[app.accountId]
        val ipoName = ipo?.name ?: "NOT FOUND"
        val accountHolder = account?.holderName ?: "NOT FOUND"
        val ipoPrice: BigDecimal? = app.priceOverride ?: ipo?.let { it.finalIssuePrice ?: it.priceMax }
        val sharesApplied = app.lots * (ipo?.lotSize ?: 0)
        val applicationAmount = if (ipoPrice != null) {
            Money.round2(Money.of(sharesApplied) * ipoPrice)
        } else Money.ZERO
        val mandateAmount = if (app.mandateStatus == MandateStatus.APPROVED) applicationAmount else Money.ZERO

        val base = saleBases.getValue(app.id)
        val linked = Money.round2(
            allocationsByApp[app.id].orEmpty().fold(Money.ZERO) { acc, a -> acc + a.amountUsed }
        )
        val released = Money.round2(
            refundsByApp[app.id].orEmpty().fold(Money.ZERO) { acc, r -> acc + r.amountReleased }
        )
        val lastRefundDate = refundsByApp[app.id].orEmpty().maxOfOrNull { it.refundDate }
        val moneyCommitted = if (app.applicationMethod == ApplicationMethod.FRIEND) linked else mandateAmount
        val outstanding = Money.max0(Money.round2(moneyCommitted - base.actualDebit - released))
        val stillBlocked = if (base.allotmentResult == null && app.applicationStage != ApplicationStage.REJECTED) {
            outstanding
        } else Money.ZERO
        val refundPending = if (base.allotmentResult != null || app.applicationStage == ApplicationStage.REJECTED) {
            outstanding
        } else Money.ZERO
        val friendFundsInvested = if (app.applicationMethod == ApplicationMethod.FRIEND) {
            Money.max0(Money.min(base.actualDebit, Money.round2(linked - released)))
        } else Money.ZERO

        val appSales = salesByAppComputed[app.id].orEmpty()
        val sharesSold = appSales.sumOf { it.sale.sharesSold }
        val sharesHeld = base.sharesAllotted - sharesSold
        val netSale = Money.round2(appSales.fold(Money.ZERO) { acc, s -> acc + s.netSaleAmount })
        val bankCredited = Money.round2(appSales.fold(Money.ZERO) { acc, s -> acc + s.actuallyCredited })
        val saleCreditPending = Money.round2(appSales.fold(Money.ZERO) { acc, s -> acc + s.creditPending })
        val netPnl = Money.round2(appSales.fold(Money.ZERO) { acc, s -> acc + s.netRealisedPnl })
        val costHeld = if (base.sharesAllotted > 0) {
            Money.round2(
                base.actualDebit.multiply(Money.of(sharesHeld))
                    .divide(Money.of(base.sharesAllotted), 10, RoundingMode.HALF_UP)
            )
        } else Money.ZERO

        val status = deriveStatus(app, ipo, base.allotmentResult, refundPending, released, base.sharesAllotted, sharesHeld, saleCreditPending)
        val rowCheck = applicationRowCheck(
            app = app,
            ipo = ipo,
            account = account,
            base = base,
            sharesApplied = sharesApplied,
            linked = linked,
            released = released,
            moneyCommitted = moneyCommitted,
            sharesSold = sharesSold,
            sharesHeld = sharesHeld,
            allotmentResult = base.allotmentResult,
            refundPending = refundPending,
            saleCreditPending = saleCreditPending,
            status = status,
            applicationAmount = applicationAmount,
        )

        return ApplicationComputed(
            app = app,
            ipo = ipo,
            account = account,
            ipoName = ipoName,
            accountHolder = accountHolder,
            ipoPrice = ipoPrice,
            sharesApplied = sharesApplied,
            applicationAmount = applicationAmount,
            mandateAmount = mandateAmount,
            allotmentResult = base.allotmentResult,
            sharesAllotted = base.sharesAllotted,
            actualDebit = base.actualDebit,
            friendFundsLinked = linked,
            released = released,
            lastRefundDate = lastRefundDate,
            moneyCommitted = moneyCommitted,
            outstanding = outstanding,
            stillBlocked = stillBlocked,
            refundPending = refundPending,
            friendFundsInvested = friendFundsInvested,
            sharesSold = sharesSold,
            sharesHeld = sharesHeld,
            netSaleValue = netSale,
            bankCredited = bankCredited,
            saleCreditPending = saleCreditPending,
            netRealisedPnl = netPnl,
            costOfSharesHeld = costHeld,
            status = status,
            financialYear = FinancialCalendar.financialYear(app.applicationDate),
            month = FinancialCalendar.monthLabel(app.applicationDate),
            ipoType = ipo?.ipoType,
            sales = appSales,
            rowCheck = rowCheck,
        )
    }

    private fun deriveStatus(
        app: Application,
        ipo: Ipo?,
        allotmentResult: AllotmentResult?,
        refundPending: BigDecimal,
        released: BigDecimal,
        sharesAllotted: Int,
        sharesHeld: Int,
        saleCreditPending: BigDecimal,
    ): ApplicationStatus {
        if (app.applicationStage == ApplicationStage.REJECTED) {
            return if (refundPending.signum() > 0) ApplicationStatus.REFUND_PENDING else ApplicationStatus.REJECTED
        }
        if (allotmentResult == null) {
            if (app.applicationStage == ApplicationStage.DRAFT) return ApplicationStatus.DRAFT
            val allotDate = ipo?.allotmentDate
            if (allotDate != null && !today.isBefore(allotDate)) return ApplicationStatus.ALLOTMENT_PENDING
            return stageToStatus(app.applicationStage)
        }
        if (refundPending.signum() > 0) return ApplicationStatus.REFUND_PENDING
        if (allotmentResult == AllotmentResult.NOT_ALLOTTED) {
            return if (released.signum() > 0) ApplicationStatus.REFUND_RECEIVED else ApplicationStatus.NOT_ALLOTTED
        }
        if (sharesAllotted > 0 && sharesHeld <= 0 && Money.isZero(saleCreditPending)) {
            return ApplicationStatus.COMPLETED
        }
        return ApplicationStatus.ALLOTTED
    }

    private fun stageToStatus(stage: ApplicationStage): ApplicationStatus = when (stage) {
        ApplicationStage.DRAFT -> ApplicationStatus.DRAFT
        ApplicationStage.SUBMITTED -> ApplicationStatus.SUBMITTED
        ApplicationStage.PAYMENT_PENDING -> ApplicationStatus.PAYMENT_PENDING
        ApplicationStage.MANDATE_APPROVED -> ApplicationStatus.MANDATE_APPROVED
        ApplicationStage.APPLICATION_CONFIRMED -> ApplicationStatus.APPLICATION_CONFIRMED
        ApplicationStage.REJECTED -> ApplicationStatus.REJECTED
    }

    private fun applicationRowCheck(
        app: Application,
        ipo: Ipo?,
        account: Account?,
        base: SaleBase,
        sharesApplied: Int,
        linked: BigDecimal,
        released: BigDecimal,
        moneyCommitted: BigDecimal,
        sharesSold: Int,
        sharesHeld: Int,
        allotmentResult: AllotmentResult?,
        refundPending: BigDecimal,
        saleCreditPending: BigDecimal,
        status: ApplicationStatus,
        applicationAmount: BigDecimal,
    ): CheckResult {
        val appNo = app.applicationNumber?.trim().orEmpty()
        return when {
            ipo == null || account == null ->
                CheckResult(CheckSeverity.MISMATCH, "Mismatch: unknown IPO or account")
            appNo.isNotEmpty() && (applicationNumberCounts[appNo] ?: 0) > 1 ->
                CheckResult(CheckSeverity.MISMATCH, "Mismatch: duplicate application number")
            Money.round2(released + base.actualDebit - moneyCommitted).signum() > 0 ->
                CheckResult(CheckSeverity.MISMATCH, "Mismatch: release + debit exceeds money blocked")
            app.applicationMethod == ApplicationMethod.SELF && Money.isPositive(linked) ->
                CheckResult(CheckSeverity.MISMATCH, "Mismatch: friend funds linked to Self application")
            Money.round2(linked - applicationAmount).signum() > 0 ->
                CheckResult(CheckSeverity.MISMATCH, "Mismatch: funds linked exceed application")
            sharesSold > base.sharesAllotted -> CheckResult(CheckSeverity.MISMATCH, "Mismatch: oversold")
            base.sharesAllotted > sharesApplied ->
                CheckResult(CheckSeverity.MISMATCH, "Mismatch: allotted more than applied")
            app.applicationMethod == ApplicationMethod.FRIEND &&
                app.mandateStatus == MandateStatus.APPROVED &&
                Money.round2(applicationAmount - linked).signum() > 0 ->
                CheckResult(CheckSeverity.ACTION_REQUIRED, "Action Required: link friend funds")
            status == ApplicationStatus.ALLOTMENT_PENDING ->
                CheckResult(CheckSeverity.ACTION_REQUIRED, "Action Required: record allotment")
            refundPending.signum() > 0 -> CheckResult(CheckSeverity.PENDING, "Pending: refund")
            saleCreditPending.signum() > 0 -> CheckResult(CheckSeverity.PENDING, "Pending: sale credit")
            else -> CheckResult(CheckSeverity.OK, "OK")
        }
    }

    private fun allotmentDebited(allotment: Allotment, app: Application): BigDecimal {
        if (allotment.result != AllotmentResult.ALLOTTED) return Money.ZERO
        val ipo = ipoById[app.ipoId]
        val appPrice = app.priceOverride ?: ipo?.let { it.finalIssuePrice ?: it.priceMax } ?: Money.ZERO
        val price = allotment.allotmentPriceOverride ?: appPrice
        val amount = Money.round2(Money.of(allotment.sharesAllotted) * price)
        return allotment.debitOverride ?: amount
    }

    val allotments: List<AllotmentComputed> by lazy {
        data.allotments.sortedBy { it.code }.map { alt ->
            val appComp = applicationsById[alt.applicationId]
            val app = appById[alt.applicationId]
            val ipo = app?.let { ipoById[it.ipoId] }
            val appPrice = app?.let { a ->
                a.priceOverride ?: ipo?.let { it.finalIssuePrice ?: it.priceMax }
            } ?: Money.ZERO
            val price = alt.allotmentPriceOverride ?: appPrice
            val amount = if (alt.result == AllotmentResult.ALLOTTED) {
                Money.round2(Money.of(alt.sharesAllotted) * price)
            } else Money.ZERO
            val debited = allotmentDebited(alt, app ?: dummyApp(alt.applicationId))
            val should = Money.max0(Money.round2((appComp?.moneyCommitted ?: Money.ZERO) - debited))
            val unblocked = appComp?.released ?: Money.ZERO
            val stillPending = Money.max0(Money.round2(should - unblocked))
            val duplicate = (allotmentsByApp[alt.applicationId]?.size ?: 0) > 1
            val check = when {
                app == null || ipo == null ->
                    CheckResult(CheckSeverity.MISMATCH, "Mismatch: unknown application")
                duplicate -> CheckResult(CheckSeverity.MISMATCH, "Mismatch: two allotment records")
                alt.result == AllotmentResult.ALLOTTED && alt.sharesAllotted <= 0 ->
                    CheckResult(CheckSeverity.ACTION_REQUIRED, "Action Required: enter shares")
                alt.result == AllotmentResult.ALLOTTED && debited.signum() <= 0 ->
                    CheckResult(CheckSeverity.ACTION_REQUIRED, "Action Required: no investment value")
                stillPending.signum() > 0 -> CheckResult(CheckSeverity.PENDING, "Pending")
                else -> CheckResult(CheckSeverity.OK, "Reconciled")
            }
            AllotmentComputed(
                allotment = alt,
                app = appComp,
                ipoName = appComp?.ipoName ?: "NOT FOUND",
                allotmentPrice = price,
                allotmentAmount = amount,
                amountDebited = debited,
                shouldBeUnblocked = should,
                unblockedSoFar = unblocked,
                refundStillPending = stillPending,
                check = check,
            )
        }
    }

    /** Dummy fallback only used if an orphaned allotment exists (flagged by validation). */
    private fun dummyApp(appId: Long): Application = Application(
        id = appId, code = "UNKNOWN", ipoId = -1, applicationDate = today, accountId = -1,
        applicationMethod = ApplicationMethod.SELF, lots = 0,
    )

    val returns: List<ReturnComputed> by lazy {
        data.returns.sortedBy { it.code }.map { r ->
            val received = if (r.status == ReturnStatus.RECEIVED) r.amount else Money.ZERO
            val requested = if (r.status == ReturnStatus.REQUESTED) r.amount else Money.ZERO
            val check = when {
                r.status == ReturnStatus.RECEIVED && r.receivedDate == null ->
                    CheckResult(CheckSeverity.ACTION_REQUIRED, "Action Required: add received date")
                r.status == ReturnStatus.REQUESTED -> CheckResult(CheckSeverity.PENDING, "Pending")
                else -> CheckResult(CheckSeverity.OK, "Reconciled")
            }
            ReturnComputed(r, Money.round2(received), Money.round2(requested), check)
        }
    }

    val refunds: List<RefundComputed> by lazy {
        data.refunds.sortedBy { it.code }.map { r ->
            val appComp = applicationsById[r.applicationId]
            val method = appComp?.app?.applicationMethod
            val freed = if (method == ApplicationMethod.FRIEND && appComp != null && appComp.released.signum() > 0) {
                val ratio = Money.min(
                    BigDecimal.ONE,
                    appComp.friendFundsLinked.divide(appComp.released, 10, RoundingMode.HALF_UP),
                )
                Money.round2(r.amountReleased.multiply(ratio))
            } else Money.ZERO
            RefundComputed(
                refund = r,
                ipoName = appComp?.ipoName ?: "NOT FOUND",
                applicationMethod = method,
                freedWithFriend = freed,
            )
        }
    }

    private val refundFreedByDate: List<Pair<LocalDate, BigDecimal>> =
        refunds.mapNotNull { r ->
            if (r.freedWithFriend.signum() > 0) r.refund.refundDate to r.freedWithFriend else null
        }

    val transfers: List<FundTransferComputed> by lazy {
        data.fundTransfers.sortedBy { it.code }.map { t ->
            val linked = Money.round2(
                data.fundAllocations.filter { it.transferId == t.id }
                    .fold(Money.ZERO) { acc, a -> acc + a.amountUsed }
            )
            val releasedBack = Money.round2(
                data.fundAllocations.filter { it.transferId == t.id }
                    .fold(Money.ZERO) { acc, a -> acc + (releaseShareByAllocation[a.id] ?: Money.ZERO) }
            )
            val returned = Money.round2(
                returns.filter {
                    it.record.status == ReturnStatus.RECEIVED && it.record.transferId == t.id
                }.fold(Money.ZERO) { acc, r -> acc + r.actuallyReceived }
            )
            val unused = Money.round2(t.amount - linked + releasedBack - returned)
            val status = when {
                unused.signum() < 0 -> TransferStatus.MISMATCH
                unused.signum() > 0 -> TransferStatus.PENDING
                else -> TransferStatus.RECONCILED
            }
            FundTransferComputed(t, linked, releasedBack, returned, unused, status)
        }
    }

    private fun freeBalanceOn(date: LocalDate): BigDecimal {
        val transfersToDate = data.fundTransfers.filter { !it.transactionDate.isAfter(date) }
            .fold(Money.ZERO) { acc, t -> acc + t.amount }
        val friendCredits = data.bankCredits.filter { !it.creditDate.isAfter(date) }
            .fold(Money.ZERO) { acc, c ->
                val owner = accountById[c.accountId]?.ownerType
                if (owner == OwnerType.FRIEND) acc + c.amountCredited else acc
            }
        val freed = refundFreedByDate.filter { !it.first.isAfter(date) }
            .fold(Money.ZERO) { acc, p -> acc + p.second }
        val alloc = data.fundAllocations.filter { !it.utilizationDate.isAfter(date) }
            .fold(Money.ZERO) { acc, a -> acc + a.amountUsed }
        val ret = returns.filter { it.record.receivedDate != null && !it.record.receivedDate.isAfter(date) }
            .fold(Money.ZERO) { acc, r -> acc + r.actuallyReceived }
        return Money.round2(transfersToDate + friendCredits + freed - alloc - ret)
    }

    val allocations: List<AllocationComputed> by lazy {
        data.fundAllocations.sortedBy { it.code }.map { a ->
            val appComp = applicationsById[a.applicationId]
            val share = releaseShareByAllocation[a.id] ?: Money.ZERO
            val netStill = Money.round2(a.amountUsed - share)
            val balanceDay = freeBalanceOn(a.utilizationDate)
            val check = when {
                appComp == null || appComp.app.id != a.applicationId ->
                    CheckResult(CheckSeverity.MISMATCH, "Mismatch: unknown application")
                balanceDay.signum() < 0 ->
                    CheckResult(CheckSeverity.MISMATCH, "Mismatch: used more than friend held")
                a.transferId == null || transferById[a.transferId] == null ->
                    CheckResult(CheckSeverity.PENDING, "Pending: source transfer unknown")
                else -> CheckResult(CheckSeverity.OK, "Reconciled")
            }
            AllocationComputed(
                allocation = a,
                ipoId = appComp?.ipo?.id,
                ipoName = appComp?.ipoName ?: "NOT FOUND",
                friendAccountUsed = appComp?.app?.accountId?.toString() ?: "",
                applicationAmount = appComp?.applicationAmount,
                releasedShare = share,
                netStillUsed = netStill,
                freeBalanceThatDay = balanceDay,
                check = check,
            )
        }
    }

    val bankCredits: List<BankCreditComputed> by lazy {
        data.bankCredits.sortedBy { it.code }.map { c ->
            val sale = saleById[c.saleId]
            val app = sale?.let { appById[it.applicationId] }
            val ipo = app?.let { ipoById[it.ipoId] }
            val owner = accountById[c.accountId]?.ownerType
            val toFriend = if (owner == OwnerType.FRIEND) Money.round2(c.amountCredited) else Money.ZERO
            BankCreditComputed(
                credit = c,
                ipoName = ipo?.name ?: "NOT FOUND",
                ownerType = owner,
                creditedToFriend = toFriend,
                creditedToMyOrOther = Money.round2(c.amountCredited - toFriend),
            )
        }
    }

    val ipos: List<IpoComputed> by lazy {
        data.ipos.sortedBy { it.code }.map { ipo -> computeIpo(ipo) }
    }

    val iposByCode: Map<String, IpoComputed> by lazy { ipos.associateBy { it.ipo.code } }

    private fun computeIpo(ipo: Ipo): IpoComputed {
        val issuePrice = ipo.finalIssuePrice ?: ipo.priceMax
        val minimum = Money.round2(issuePrice * Money.of(ipo.lotSize))
        val apps = applications.filter { it.app.ipoId == ipo.id }
        val nonDraft = apps.filter { it.app.applicationStage != ApplicationStage.DRAFT }
        val successful = apps.count { it.allotmentResult == AllotmentResult.ALLOTTED }
        val unsuccessful = apps.count { it.allotmentResult == AllotmentResult.NOT_ALLOTTED }
        val awaited = apps.count {
            it.allotmentResult == null &&
                it.app.applicationStage != ApplicationStage.DRAFT &&
                it.app.applicationStage != ApplicationStage.REJECTED
        }
        val refundPending = Money.round2(apps.fold(Money.ZERO) { acc, a -> acc + a.refundPending })
        val sharesAllotted = apps.sumOf { it.sharesAllotted }
        val sharesSold = apps.sumOf { it.sharesSold }
        val investment = Money.round2(apps.fold(Money.ZERO) { acc, a -> acc + a.actualDebit })
        val netSale = Money.round2(apps.fold(Money.ZERO) { acc, a -> acc + a.netSaleValue })
        val credits = Money.round2(apps.fold(Money.ZERO) { acc, a -> acc + a.bankCredited })
        val appIds = apps.map { it.app.id }.toSet()
        val ipoSales = sales.filter { it.sale.applicationId in appIds }
        val grossPnl = Money.round2(ipoSales.fold(Money.ZERO) { acc, s -> acc + s.grossPnl })
        val netPnl = Money.round2(apps.fold(Money.ZERO) { acc, a -> acc + a.netRealisedPnl })
        val costSold = Money.round2(ipoSales.fold(Money.ZERO) { acc, s -> acc + s.costOfSharesSold })
        val sharesHeld = apps.sumOf { it.sharesHeld }
        val costHeld = Money.round2(apps.fold(Money.ZERO) { acc, a -> acc + a.costOfSharesHeld })
        val unrealised = ipo.currentMarketPrice?.takeIf { it.signum() > 0 }?.let { cmp ->
            Money.round2(Money.of(sharesHeld) * cmp - costHeld)
        }
        val returnRatio = if (costSold.signum() > 0) {
            netPnl.divide(costSold, 6, RoundingMode.HALF_UP)
        } else null

        val derivedStatus = when {
            ipo.openDate != null && today.isBefore(ipo.openDate) -> IpoStatus.UPCOMING
            ipo.closeDate != null && !today.isAfter(ipo.closeDate) -> IpoStatus.OPEN
            ipo.listingDate != null && !today.isBefore(ipo.listingDate) -> {
                if (nonDraft.isNotEmpty() && awaited == 0 && refundPending.signum() == 0 &&
                    sharesAllotted == sharesSold && Money.round2(netSale - credits).signum() <= 0
                ) IpoStatus.COMPLETED else IpoStatus.LISTED
            }
            awaited > 0 -> {
                if (ipo.allotmentDate != null && !today.isBefore(ipo.allotmentDate)) IpoStatus.ALLOTMENT_PENDING
                else IpoStatus.CLOSED
            }
            nonDraft.isEmpty() -> IpoStatus.CLOSED
            successful > 0 -> IpoStatus.ALLOTTED
            else -> IpoStatus.NOT_ALLOTTED
        }
        return IpoComputed(
            ipo = ipo,
            issuePriceUsed = issuePrice,
            minimumInvestment = minimum,
            applications = nonDraft.size,
            successfulApps = successful,
            unsuccessfulApps = unsuccessful,
            resultsAwaited = awaited,
            refundPending = refundPending,
            sharesAllotted = sharesAllotted,
            sharesSold = sharesSold,
            allotmentInvestment = investment,
            netSaleValue = netSale,
            bankCredits = credits,
            grossRealisedPnl = grossPnl,
            netRealisedPnl = netPnl,
            costOfSharesSold = costSold,
            unrealisedPnl = unrealised,
            returnOnCostRatio = returnRatio,
            currentStatus = ipo.statusOverride ?: derivedStatus,
            label = "${ipo.code} | ${ipo.name}",
        )
    }

    fun reconciliation(statedFriendBalance: BigDecimal? = null): Reconciliation {
        val transferred = Money.round2(data.fundTransfers.fold(Money.ZERO) { acc, t -> acc + t.amount })
        val friendCredits = Money.round2(bankCredits.fold(Money.ZERO) { acc, c -> acc + c.creditedToFriend })
        val totalReached = Money.round2(transferred + friendCredits)
        val returnedReceived = Money.round2(returns.fold(Money.ZERO) { acc, r -> acc + r.actuallyReceived })
        val invested = Money.round2(applications.fold(Money.ZERO) { acc, a -> acc + a.friendFundsInvested })
        val blocked = Money.round2(
            applications.filter { it.app.applicationMethod == ApplicationMethod.FRIEND }
                .fold(Money.ZERO) { acc, a -> acc + a.stillBlocked }
        )
        val pendingRefund = Money.round2(
            applications.filter { it.app.applicationMethod == ApplicationMethod.FRIEND }
                .fold(Money.ZERO) { acc, a -> acc + a.refundPending }
        )
        val totalAlloc = Money.round2(data.fundAllocations.fold(Money.ZERO) { acc, a -> acc + a.amountUsed })
        val totalAllocReleased = Money.round2(
            allocations.fold(Money.ZERO) { acc, a -> acc + a.releasedShare }
        )
        val available = Money.round2(transferred + friendCredits - totalAlloc + totalAllocReleased - returnedReceived)
        val accounted = Money.round2(returnedReceived + invested + blocked + pendingRefund + available)
        val diff = Money.round2(totalReached - accounted)
        val status = if (diff.signum() != 0 || available.signum() < 0) "Mismatch" else "Reconciled"

        val requestedPending = Money.round2(returns.fold(Money.ZERO) { acc, r -> acc + r.requestedNotReceived })
        val usedUnknown = Money.round2(
            data.fundAllocations.filter { it.transferId == null }
                .fold(Money.ZERO) { acc, a -> acc + a.amountUsed }
        )
        val approvedFriendApps = applications.filter {
            it.app.applicationMethod == ApplicationMethod.FRIEND &&
                it.app.mandateStatus == MandateStatus.APPROVED
        }
        val needing = Money.max0(
            Money.round2(
                approvedFriendApps.fold(Money.ZERO) { acc, a -> acc + a.applicationAmount } -
                    approvedFriendApps.fold(Money.ZERO) { acc, a -> acc + a.friendFundsLinked }
            )
        )
        val selfBlocked = Money.round2(
            applications.filter { it.app.applicationMethod == ApplicationMethod.SELF }
                .fold(Money.ZERO) { acc, a -> acc + a.stillBlocked }
        )
        val selfPending = Money.round2(
            applications.filter { it.app.applicationMethod == ApplicationMethod.SELF }
                .fold(Money.ZERO) { acc, a -> acc + a.refundPending }
        )
        val selfInvested = Money.round2(
            applications.filter { it.app.applicationMethod == ApplicationMethod.SELF }
                .fold(Money.ZERO) { acc, a -> acc + a.actualDebit }
        )
        val toMyOther = Money.round2(bankCredits.fold(Money.ZERO) { acc, c -> acc + c.creditedToMyOrOther })
        val saleAwaiting = Money.round2(sales.fold(Money.ZERO) { acc, s -> acc + s.creditPending })

        val appChecks = applications.map { it.rowCheck }
        val integrity = listOf(
            IntegrityCheck(
                "Transfers with unused money",
                transfers.count { it.unusedFromTransfer.signum() > 0 },
                if (transfers.any { it.unusedFromTransfer.signum() > 0 }) "Pending" else "Reconciled",
            ),
            IntegrityCheck(
                "Transfers over-allocated",
                transfers.count { it.unusedFromTransfer.signum() < 0 },
                if (transfers.any { it.unusedFromTransfer.signum() < 0 }) "Mismatch" else "Reconciled",
            ),
            IntegrityCheck(
                "Allocations exceeding money held on that date",
                allocations.count { it.freeBalanceThatDay.signum() < 0 },
                if (allocations.any { it.freeBalanceThatDay.signum() < 0 }) "Mismatch" else "Reconciled",
            ),
            IntegrityCheck(
                "Allocations with unknown source transfer",
                allocations.count { it.allocation.transferId == null && it.allocation.amountUsed.signum() > 0 },
                if (allocations.any { it.allocation.transferId == null && it.allocation.amountUsed.signum() > 0 })
                    "Pending" else "Reconciled",
            ),
            IntegrityCheck(
                "Release + debit exceeds money blocked",
                appChecks.count { it.message.startsWith("Mismatch: release") },
                if (appChecks.any { it.message.startsWith("Mismatch: release") }) "Mismatch" else "Reconciled",
            ),
            IntegrityCheck(
                "Friend applications without linked funds",
                appChecks.count { it.message.startsWith("Action Required: link") },
                if (appChecks.any { it.message.startsWith("Action Required: link") }) "Action Required" else "Reconciled",
            ),
            IntegrityCheck(
                "Funds linked to Self app or above application amount",
                appChecks.count {
                    it.message.startsWith("Mismatch: friend funds") || it.message.startsWith("Mismatch: funds linked")
                },
                if (appChecks.any {
                        it.message.startsWith("Mismatch: friend funds") || it.message.startsWith("Mismatch: funds linked")
                    }) "Mismatch" else "Reconciled",
            ),
            IntegrityCheck(
                "Duplicate application numbers",
                appChecks.count { it.message.startsWith("Mismatch: duplicate") },
                if (appChecks.any { it.message.startsWith("Mismatch: duplicate") }) "Mismatch" else "Reconciled",
            ),
            IntegrityCheck(
                "Allotment result missing after allotment date",
                applications.count { it.status == ApplicationStatus.ALLOTMENT_PENDING },
                if (applications.any { it.status == ApplicationStatus.ALLOTMENT_PENDING }) "Action Required" else "Reconciled",
            ),
            IntegrityCheck(
                "Allotment records: duplicate / unknown",
                allotments.count { it.check.message.startsWith("Mismatch") },
                if (allotments.any { it.check.message.startsWith("Mismatch") }) "Mismatch" else "Reconciled",
            ),
            IntegrityCheck(
                "Allotted without shares or investment value",
                allotments.count { it.check.message.startsWith("Action Required") },
                if (allotments.any { it.check.message.startsWith("Action Required") }) "Action Required" else "Reconciled",
            ),
            IntegrityCheck(
                "Refunds pending",
                applications.count { it.refundPending.signum() > 0 },
                if (applications.any { it.refundPending.signum() > 0 }) "Pending" else "Reconciled",
            ),
            IntegrityCheck(
                "Shares sold exceeding holdings",
                applications.count { it.sharesHeld < 0 },
                if (applications.any { it.sharesHeld < 0 }) "Mismatch" else "Reconciled",
            ),
            IntegrityCheck(
                "Sales awaiting bank credit",
                sales.count { it.creditPending.signum() > 0 },
                if (sales.any { it.creditPending.signum() > 0 }) "Pending" else "Reconciled",
            ),
            IntegrityCheck(
                "Bank credit above net sale amount",
                sales.count { it.creditStatus == CreditStatus.MISMATCH },
                if (sales.any { it.creditStatus == CreditStatus.MISMATCH }) "Mismatch" else "Reconciled",
            ),
            IntegrityCheck(
                "Broken references (unknown ID)",
                appChecks.count { it.message.startsWith("Mismatch: unknown") },
                if (appChecks.any { it.message.startsWith("Mismatch: unknown") }) "Mismatch" else "Reconciled",
            ),
            IntegrityCheck(
                "Friend fund balance negative or unexplained",
                if (status == "Mismatch") 1 else 0,
                if (status == "Mismatch") "Mismatch" else "Reconciled",
            ),
            IntegrityCheck(
                "Friend's figure differs from ledger",
                if (statedFriendBalance != null && Money.round2(statedFriendBalance - available).signum() != 0) 1 else 0,
                if (statedFriendBalance != null && Money.round2(statedFriendBalance - available).signum() != 0)
                    "Mismatch" else "Reconciled",
            ),
        )

        return Reconciliation(
            transferredByMe = transferred,
            saleProceedsInFriendAccounts = friendCredits,
            totalReachedFriend = totalReached,
            returnedToMeActuallyReceived = returnedReceived,
            investedInAllottedShares = invested,
            blockedInActiveIpos = blocked,
            pendingRefundNotReleased = pendingRefund,
            availableForNewIpo = available,
            totalAccountedFor = accounted,
            unexplainedDifference = diff,
            status = status,
            releasedByRefundsCumulative = totalAllocReleased,
            returnRequestedNotReceived = requestedPending,
            friendShouldReturnIfNotReused = Money.max0(available),
            usedButSourceUnknown = usedUnknown,
            friendAppsStillNeedingFunds = needing,
            totalPendingReconciliation = Money.round2(usedUnknown + needing),
            selfBlockedInOwnApplications = selfBlocked,
            selfRefundPending = selfPending,
            selfInvestedThroughOwnAccounts = selfInvested,
            saleProceedsToMyOrOther = toMyOther,
            saleProceedsAwaitingBankCredit = saleAwaiting,
            integrityChecks = integrity,
        )
    }

    fun dashboard(filter: DashboardFilter = DashboardFilter()): DashboardSummary {
        val filtered = applications.filter { a -> matchesDashboardFilter(a, filter) }
        val rec = reconciliation()
        return DashboardSummary(
            totalIposTracked = data.ipos.size,
            totalApplications = filtered.count { it.app.applicationStage != ApplicationStage.DRAFT },
            activeApplications = filtered.count {
                it.allotmentResult == null &&
                    it.status != ApplicationStatus.DRAFT &&
                    it.status != ApplicationStatus.REJECTED
            },
            iposAllotted = filtered.filter { it.allotmentResult == AllotmentResult.ALLOTTED }
                .map { it.app.ipoId }.distinct().size,
            totalIpoInvestment = Money.round2(filtered.fold(Money.ZERO) { acc, a -> acc + a.applicationAmount }),
            fundsBlocked = Money.round2(filtered.fold(Money.ZERO) { acc, a -> acc + a.stillBlocked }),
            refundsPending = Money.round2(filtered.fold(Money.ZERO) { acc, a -> acc + a.refundPending }),
            returnsRequestedPending = rec.returnRequestedNotReceived,
            sharesAllotted = filtered.sumOf { it.sharesAllotted },
            sharesSold = filtered.sumOf { it.sharesSold },
            saleProceedsNet = Money.round2(filtered.fold(Money.ZERO) { acc, a -> acc + a.netSaleValue }),
            netRealisedPnl = Money.round2(filtered.fold(Money.ZERO) { acc, a -> acc + a.netRealisedPnl }),
            transferredToFriend = rec.transferredByMe,
            availableWithFriend = rec.availableForNewIpo,
        )
    }

    private fun matchesDashboardFilter(a: ApplicationComputed, f: DashboardFilter): Boolean {
        if (f.financialYear != null && a.financialYear != f.financialYear) return false
        if (f.month != null && a.month != f.month) return false
        if (f.ipoCode != null && a.ipo?.code != f.ipoCode) return false
        if (f.ipoType != null && a.ipoType != f.ipoType) return false
        if (f.accountHolder != null && a.account?.holderName != f.accountHolder) return false
        if (f.method != null && a.app.applicationMethod != f.method) return false
        if (f.status != null && a.status != f.status) return false
        return true
    }

    fun history(filter: HistoryFilter = HistoryFilter()): List<ApplicationComputed> {
        return applications.filter { a ->
            (filter.financialYear == null || a.financialYear == filter.financialYear) &&
                (filter.ipoCode == null || a.ipo?.code == filter.ipoCode) &&
                (filter.accountHolder == null || a.account?.holderName == filter.accountHolder) &&
                (filter.method == null || a.app.applicationMethod == filter.method) &&
                when (filter.result) {
                    null -> true
                    "Awaited" -> a.allotmentResult == null
                    "Allotted" -> a.allotmentResult == AllotmentResult.ALLOTTED
                    "Not Allotted" -> a.allotmentResult == AllotmentResult.NOT_ALLOTTED
                    else -> false
                }
        }
    }

    fun accountReports(): List<AccountReportRow> {
        return data.accounts.sortedBy { it.code }.map { acc ->
            val apps = applications.filter { it.app.accountId == acc.id }
            val successful = apps.count { it.allotmentResult == AllotmentResult.ALLOTTED }
            val unsuccessful = apps.count { it.allotmentResult == AllotmentResult.NOT_ALLOTTED }
            val ratio = if (successful + unsuccessful > 0) {
                BigDecimal.valueOf(successful.toLong())
                    .divide(BigDecimal.valueOf((successful + unsuccessful).toLong()), 6, RoundingMode.HALF_UP)
            } else null
            AccountReportRow(
                account = acc,
                applications = apps.count { it.app.applicationStage != ApplicationStage.DRAFT },
                successful = successful,
                unsuccessful = unsuccessful,
                allotmentRatio = ratio,
                investment = Money.round2(
                    apps.filter { it.app.applicationStage != ApplicationStage.DRAFT }
                        .fold(Money.ZERO) { s, a -> s + a.applicationAmount }
                ),
                stillBlocked = Money.round2(apps.fold(Money.ZERO) { s, a -> s + a.stillBlocked }),
                actualDebit = Money.round2(apps.fold(Money.ZERO) { s, a -> s + a.actualDebit }),
                released = Money.round2(apps.fold(Money.ZERO) { s, a -> s + a.released }),
                bankCredits = Money.round2(
                    bankCredits.filter { it.credit.accountId == acc.id }
                        .fold(Money.ZERO) { s, c -> s + c.credit.amountCredited }
                ),
                netRealisedPnl = Money.round2(apps.fold(Money.ZERO) { s, a -> s + a.netRealisedPnl }),
            )
        }
    }

    fun profitAndLoss(fyStartYear: Int): FinancialYearPnl {
        val rows = mutableListOf<MonthlyPnlRow>()
        val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        for (offset in 0 until 12) {
            val monthIndex = (3 + offset) % 12 // April = 3
            val year = fyStartYear + ((3 + offset) / 12)
            val start = LocalDate.of(year, monthIndex + 1, 1)
            val end = start.plusMonths(1)
            val monthLabel = monthNames[monthIndex]
            val investment = Money.round2(
                data.allotments.filter {
                    it.result == AllotmentResult.ALLOTTED &&
                        !it.allotmentDate.isBefore(start) && it.allotmentDate.isBefore(end)
                }.fold(Money.ZERO) { acc, alt ->
                    acc + (allotments.firstOrNull { it.allotment.id == alt.id }?.amountDebited ?: Money.ZERO)
                }
            )
            val monthSales = sales.filter { !it.sale.saleDate.isBefore(start) && it.sale.saleDate.isBefore(end) }
            val netSale = Money.round2(monthSales.fold(Money.ZERO) { acc, s -> acc + s.netSaleAmount })
            val cost = Money.round2(monthSales.fold(Money.ZERO) { acc, s -> acc + s.costOfSharesSold })
            val pnl = Money.round2(monthSales.fold(Money.ZERO) { acc, s -> acc + s.netRealisedPnl })
            val credits = Money.round2(
                data.bankCredits.filter { !it.creditDate.isBefore(start) && it.creditDate.isBefore(end) }
                    .fold(Money.ZERO) { acc, c -> acc + c.amountCredited }
            )
            rows += MonthlyPnlRow(monthLabel, start, investment, netSale, cost, pnl, credits)
        }
        return FinancialYearPnl(
            fyLabel = FinancialCalendar.fyLabel(fyStartYear),
            rows = rows,
            totalInvestment = Money.round2(rows.fold(Money.ZERO) { acc, r -> acc + r.investment }),
            totalNetSaleValue = Money.round2(rows.fold(Money.ZERO) { acc, r -> acc + r.netSaleValue }),
            totalCostOfSharesSold = Money.round2(rows.fold(Money.ZERO) { acc, r -> acc + r.costOfSharesSold }),
            totalNetRealisedPnl = Money.round2(rows.fold(Money.ZERO) { acc, r -> acc + r.netRealisedPnl }),
            totalBankCredits = Money.round2(rows.fold(Money.ZERO) { acc, r -> acc + r.bankCredits }),
        )
    }

    fun allTimeSummary(): AllTimeSummary {
        val totalInvestment = Money.round2(applications.fold(Money.ZERO) { acc, a -> acc + a.actualDebit })
        val sharesAllotted = applications.sumOf { it.sharesAllotted }
        val sharesSold = applications.sumOf { it.sharesSold }
        val sharesHeld = applications.sumOf { it.sharesHeld }
        val grossSale = Money.round2(sales.fold(Money.ZERO) { acc, s -> acc + s.grossSaleValue })
        val netSale = Money.round2(sales.fold(Money.ZERO) { acc, s -> acc + s.netSaleAmount })
        val credits = Money.round2(data.bankCredits.fold(Money.ZERO) { acc, c -> acc + c.amountCredited })
        val grossPnl = Money.round2(sales.fold(Money.ZERO) { acc, s -> acc + s.grossPnl })
        val netPnl = Money.round2(sales.fold(Money.ZERO) { acc, s -> acc + s.netRealisedPnl })
        val costHeld = Money.round2(applications.fold(Money.ZERO) { acc, a -> acc + a.costOfSharesHeld })
        val costSold = Money.round2(sales.fold(Money.ZERO) { acc, s -> acc + s.costOfSharesSold })
        val avgPrice = if (sharesSold > 0) {
            Money.divide(grossSale, Money.of(sharesSold), 2)
        } else Money.ZERO
        val unrealisedList = ipos.mapNotNull { it.unrealisedPnl }
        val unrealised = if (unrealisedList.isEmpty()) null else Money.round2(unrealisedList.fold(Money.ZERO) { a, b -> a + b })
        val returnRatio = if (costSold.signum() > 0) {
            netPnl.divide(costSold, 6, RoundingMode.HALF_UP)
        } else null
        return AllTimeSummary(
            totalAllotmentInvestment = totalInvestment,
            totalSharesAllotted = sharesAllotted,
            totalSharesSold = sharesSold,
            sharesStillHeld = sharesHeld,
            averageSellingPrice = avgPrice,
            netSaleProceedsExpected = netSale,
            bankCreditsActuallyReceived = credits,
            grossRealisedPnl = grossPnl,
            netRealisedPnl = netPnl,
            costOfSharesStillHeld = costHeld,
            unrealisedPnl = unrealised,
            netReturnOnCostOfSharesSold = returnRatio,
        )
    }
}

/**
 * Deterministic proportional release attribution across allocations of one
 * application. Matches workbook `AmountUsed × min(1, Released / Linked)` in
 * aggregate and uses largest-remainder paise allocation so per-row shares sum
 * exactly to min(Released, Linked).
 */
object ReleaseCalculator {
    fun allocate(
        allocations: List<FundAllocation>,
        released: BigDecimal,
    ): Map<Long, BigDecimal> {
        val sorted = allocations.sortedBy { it.code }
        if (sorted.isEmpty()) return emptyMap()
        val linked = sorted.fold(Money.ZERO) { acc, a -> acc + a.amountUsed }
        if (linked.signum() <= 0 || released.signum() <= 0) {
            return sorted.associate { it.id to Money.ZERO }
        }
        val capped = Money.min(Money.round2(released), linked)
        val linkedCents = linked.movePointRight(2).toBigIntegerExact()
        val cappedCents = capped.movePointRight(2).toBigIntegerExact()
        data class Part(val allocation: FundAllocation, val base: BigInteger, val remainder: BigInteger, val cents: BigInteger)
        val parts = sorted.map { a ->
            val cents = a.amountUsed.movePointRight(2).toBigIntegerExact()
            val product = cents.multiply(cappedCents)
            val base = product.divide(linkedCents)
            val rem = product.remainder(linkedCents)
            Part(a, base, rem, cents)
        }
        var remaining = cappedCents.subtract(parts.fold(BigInteger.ZERO) { acc, p -> acc + p.base })
        val order = parts.sortedWith(
            compareByDescending<Part> { it.remainder }.thenBy { it.allocation.code }
        )
        val extra = mutableMapOf<Long, BigInteger>()
        var i = 0
        while (remaining.signum() > 0 && order.isNotEmpty()) {
            val p = order[i % order.size]
            extra[p.allocation.id] = (extra[p.allocation.id] ?: BigInteger.ZERO) + BigInteger.ONE
            remaining = remaining.subtract(BigInteger.ONE)
            i++
        }
        return parts.associate { p ->
            val cents = p.base + (extra[p.allocation.id] ?: BigInteger.ZERO)
            p.allocation.id to BigDecimal(cents, 2)
        }
    }
}

object FinancialCalendar {
    fun financialYear(date: LocalDate): String {
        val startYear = if (date.monthValue < 4) date.year - 1 else date.year
        return fyLabel(startYear)
    }

    fun fyLabel(startYear: Int): String {
        val endYear2 = (startYear + 1) % 100
        return "FY $startYear-${endYear2.toString().padStart(2, '0')}"
    }

    private val MONTH_LABELS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    fun monthLabel(date: LocalDate): String = MONTH_LABELS[date.monthValue - 1]

    fun financialYearStart(date: LocalDate): Int = if (date.monthValue < 4) date.year - 1 else date.year
}
