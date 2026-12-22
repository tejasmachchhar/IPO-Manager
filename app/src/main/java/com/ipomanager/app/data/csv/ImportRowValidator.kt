package com.ipomanager.app.data.csv

import com.ipomanager.app.domain.model.Account
import com.ipomanager.app.domain.model.Allotment
import com.ipomanager.app.domain.model.AllotmentResult
import com.ipomanager.app.domain.model.Application
import com.ipomanager.app.domain.model.ApplicationMethod
import com.ipomanager.app.domain.model.ApplicationStage
import com.ipomanager.app.domain.model.BankCredit
import com.ipomanager.app.domain.model.FundAllocation
import com.ipomanager.app.domain.model.FundTransfer
import com.ipomanager.app.domain.model.Ipo
import com.ipomanager.app.domain.model.LedgerSnapshot
import com.ipomanager.app.domain.model.MandateStatus
import com.ipomanager.app.domain.model.OwnerType
import com.ipomanager.app.domain.model.Refund
import com.ipomanager.app.domain.model.ReturnRecord
import com.ipomanager.app.domain.model.Sale
import com.ipomanager.app.domain.money.Money
import java.math.BigDecimal

enum class ImportFindingSeverity { WARNING, ERROR }

data class ImportFinding(
    val severity: ImportFindingSeverity,
    val message: String,
)

/**
 * Running deltas (new value minus replaced value) for rows already accepted
 * earlier in the same CSV preview. Lets the preview detect duplicate numbers,
 * overselling, over-allocation and over-crediting across rows in one file
 * without touching the database.
 */
class ImportBatchState {
    val saleSharesByApp: MutableMap<Long, Int> = mutableMapOf()
    val creditedBySale: MutableMap<Long, BigDecimal> = mutableMapOf()
    val allocatedByTransfer: MutableMap<Long, BigDecimal> = mutableMapOf()
    val allocatedByApp: MutableMap<Long, BigDecimal> = mutableMapOf()
    val releasedByApp: MutableMap<Long, BigDecimal> = mutableMapOf()
    val applicationNumberCounts: MutableMap<String, Int> = mutableMapOf()
    val allotmentApps: MutableSet<Long> = mutableSetOf()
    val allotmentMovedFrom: MutableMap<Long, String> = mutableMapOf()

    fun recordAccepted(dataset: ImportDataset, record: Any, existing: Any?) {
        fun addInt(map: MutableMap<Long, Int>, key: Long, delta: Int) {
            if (delta != 0) map[key] = (map[key] ?: 0) + delta
        }
        fun addMoney(map: MutableMap<Long, BigDecimal>, key: Long, delta: BigDecimal) {
            map[key] = Money.round2((map[key] ?: Money.ZERO) + delta)
        }
        when (dataset) {
            ImportDataset.APPLICATION -> {
                val old = existing as? Application
                val new = record as Application
                fun keyOf(app: Application?): String? =
                    app?.applicationNumber?.trim()?.takeIf { it.isNotEmpty() }
                keyOf(old)?.let { key ->
                    val next = (applicationNumberCounts[key] ?: 0) - 1
                    if (next == 0) applicationNumberCounts.remove(key) else applicationNumberCounts[key] = next
                }
                keyOf(new)?.let { key ->
                    applicationNumberCounts[key] = (applicationNumberCounts[key] ?: 0) + 1
                }
            }
            ImportDataset.FUND_ALLOCATION -> {
                val old = existing as? FundAllocation
                val new = record as FundAllocation
                if (old != null) {
                    old.transferId?.let { addMoney(allocatedByTransfer, it, old.amountUsed.negate()) }
                    addMoney(allocatedByApp, old.applicationId, old.amountUsed.negate())
                }
                new.transferId?.let { addMoney(allocatedByTransfer, it, new.amountUsed) }
                addMoney(allocatedByApp, new.applicationId, new.amountUsed)
            }
            ImportDataset.REFUND -> {
                val old = existing as? Refund
                val new = record as Refund
                if (old != null) addMoney(releasedByApp, old.applicationId, old.amountReleased.negate())
                addMoney(releasedByApp, new.applicationId, new.amountReleased)
            }
            ImportDataset.SALE -> {
                val old = existing as? Sale
                val new = record as Sale
                if (old != null) addInt(saleSharesByApp, old.applicationId, -old.sharesSold)
                addInt(saleSharesByApp, new.applicationId, new.sharesSold)
            }
            ImportDataset.BANK_CREDIT -> {
                val old = existing as? BankCredit
                val new = record as BankCredit
                if (old != null) addMoney(creditedBySale, old.saleId, old.amountCredited.negate())
                addMoney(creditedBySale, new.saleId, new.amountCredited)
            }
            ImportDataset.ALLOTMENT -> {
                val old = existing as? Allotment
                val new = record as Allotment
                if (old != null && old.applicationId != new.applicationId) {
                    allotmentMovedFrom[old.applicationId] = old.code
                    allotmentApps.remove(old.applicationId)
                }
                allotmentApps.add(new.applicationId)
            }
            else -> Unit
        }
    }
}

/**
 * Pure cross-entity checks for CSV import previews. ERROR findings keep the row
 * out of the import; WARNING findings mark the row as inconsistent-but-parseable
 * (importable only with explicit confirmation, and left flagged by validation).
 */
object ImportRowValidator {

    fun existingRecord(dataset: ImportDataset, snapshot: LedgerSnapshot, code: String): Any? {
        if (code.isBlank()) return null
        return when (dataset) {
            ImportDataset.IPO -> snapshot.ipos.firstOrNull { it.code == code }
            ImportDataset.ACCOUNT -> snapshot.accounts.firstOrNull { it.code == code }
            ImportDataset.APPLICATION -> snapshot.applications.firstOrNull { it.code == code }
            ImportDataset.FUND_TRANSFER -> snapshot.fundTransfers.firstOrNull { it.code == code }
            ImportDataset.FUND_ALLOCATION -> snapshot.fundAllocations.firstOrNull { it.code == code }
            ImportDataset.REFUND -> snapshot.refunds.firstOrNull { it.code == code }
            ImportDataset.RETURN -> snapshot.returns.firstOrNull { it.code == code }
            ImportDataset.ALLOTMENT -> snapshot.allotments.firstOrNull { it.code == code }
            ImportDataset.SALE -> snapshot.sales.firstOrNull { it.code == code }
            ImportDataset.BANK_CREDIT -> snapshot.bankCredits.firstOrNull { it.code == code }
        }
    }

    fun validate(
        dataset: ImportDataset,
        record: Any,
        snapshot: LedgerSnapshot,
        batch: ImportBatchState,
        existing: Any?,
    ): List<ImportFinding> {
        val findings = mutableListOf<ImportFinding>()
        fun error(message: String) = findings.add(ImportFinding(ImportFindingSeverity.ERROR, message))
        fun warn(message: String) = findings.add(ImportFinding(ImportFindingSeverity.WARNING, message))

        when (dataset) {
            ImportDataset.IPO -> {
                val ipo = record as Ipo
                if (ipo.lotSize <= 0) error("lot_size must be greater than 0")
                if (ipo.priceMax.signum() <= 0) error("price_max must be greater than 0")
                ipo.priceMin?.takeIf { it.signum() < 0 }?.let { error("price_min cannot be negative") }
                ipo.finalIssuePrice?.takeIf { it.signum() < 0 }?.let { error("final_issue_price cannot be negative") }
                ipo.maxInvestment?.takeIf { it.signum() < 0 }?.let { error("max_investment cannot be negative") }
                ipo.listingPrice?.takeIf { it.signum() < 0 }?.let { error("listing_price cannot be negative") }
                ipo.currentMarketPrice?.takeIf { it.signum() < 0 }?.let { error("current_market_price cannot be negative") }
                if (ipo.priceMin != null && ipo.priceMin > ipo.priceMax) {
                    error("price_min cannot be greater than price_max")
                }
                if (ipo.openDate != null && ipo.closeDate != null && ipo.closeDate.isBefore(ipo.openDate)) {
                    error("close_date cannot be before open_date")
                }
            }

            ImportDataset.APPLICATION -> {
                val app = record as Application
                if (app.lots < 0) error("lots cannot be negative")
                if (app.applicationStage != ApplicationStage.DRAFT && app.lots <= 0) {
                    error("lots must be at least 1 for a non-draft application")
                }
                if (app.priceOverride != null && app.priceOverride.signum() <= 0) {
                    error("price_override must be greater than 0")
                }
                val number = app.applicationNumber?.trim().orEmpty()
                if (number.isNotEmpty()) {
                    val old = existing as? Application
                    val oldNumber = old?.applicationNumber?.trim().orEmpty()
                    val baseline = snapshot.applications.count {
                        it.applicationNumber?.trim() == number && it.code != old?.code
                    }
                    val delta = batch.applicationNumberCounts[number] ?: 0
                    // An update that keeps the same number does not add a second row.
                    val deltaForCount = if (oldNumber == number) delta - 1 else delta
                    if (baseline + deltaForCount + 1 > 1) {
                        error("Duplicate application number: $number")
                    }
                }
            }

            ImportDataset.FUND_TRANSFER -> {
                val transfer = record as FundTransfer
                if (transfer.amount.signum() <= 0) error("amount must be greater than 0")
                if (transfer.transactionTime.isNotEmpty() &&
                    !Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(transfer.transactionTime)
                ) {
                    error("transaction_time must be HH:mm")
                }
                val sender = snapshot.accounts.firstOrNull { it.id == transfer.senderAccountId }
                if (sender != null && sender.ownerType != OwnerType.SELF) {
                    warn("Sender account is not a Self account; row will remain flagged")
                }
            }

            ImportDataset.FUND_ALLOCATION -> {
                val alloc = record as FundAllocation
                if (alloc.amountUsed.signum() <= 0) error("amount_used must be greater than 0")
                val old = existing as? FundAllocation
                val app = snapshot.applications.firstOrNull { it.id == alloc.applicationId }
                if (app != null) {
                    if (app.applicationMethod == ApplicationMethod.SELF) {
                        warn("Allocating friend funds to a Self application requires an override; row will remain flagged")
                    }
                    val appAmount = applicationAmount(snapshot, app)
                    val priorAllocated = snapshot.fundAllocations
                        .filter { it.applicationId == app.id }
                        .fold(Money.ZERO) { acc, a -> acc + a.amountUsed }
                    val delta = batch.allocatedByApp[app.id] ?: Money.ZERO
                    val oldContribution = if (old != null && old.applicationId == app.id) old.amountUsed else Money.ZERO
                    val total = Money.round2(priorAllocated + delta - oldContribution + alloc.amountUsed)
                    if (total > appAmount) {
                        warn(
                            "Allocations to ${app.code} (${Money.formatIndian(total, true)}) exceed the application amount " +
                                "(${Money.formatIndian(appAmount, true)}); row will remain flagged"
                        )
                    }
                }
                if (alloc.transferId == null) {
                    warn("No source transfer linked (unattributed pool allocation); row will remain flagged")
                } else {
                    val transfer = snapshot.fundTransfers.firstOrNull { it.id == alloc.transferId }
                    if (transfer != null) {
                        val prior = snapshot.fundAllocations
                            .filter { it.transferId == transfer.id }
                            .fold(Money.ZERO) { acc, a -> acc + a.amountUsed }
                        val delta = batch.allocatedByTransfer[transfer.id] ?: Money.ZERO
                        val oldContribution =
                            if (old != null && old.transferId == transfer.id) old.amountUsed else Money.ZERO
                        val total = Money.round2(prior + delta - oldContribution + alloc.amountUsed)
                        if (total > transfer.amount) {
                            warn(
                                "Allocations from ${transfer.code} (${Money.formatIndian(total, true)}) exceed the transfer " +
                                    "amount (${Money.formatIndian(transfer.amount, true)}); row will remain flagged"
                            )
                        }
                    }
                }
            }

            ImportDataset.REFUND -> {
                val refund = record as Refund
                if (refund.amountReleased.signum() <= 0) error("amount_released must be greater than 0")
                val app = snapshot.applications.firstOrNull { it.id == refund.applicationId }
                if (app != null) {
                    val old = existing as? Refund
                    val prior = snapshot.refunds
                        .filter { it.applicationId == app.id }
                        .fold(Money.ZERO) { acc, r -> acc + r.amountReleased }
                    val delta = batch.releasedByApp[app.id] ?: Money.ZERO
                    val oldContribution =
                        if (old != null && old.applicationId == app.id) old.amountReleased else Money.ZERO
                    val releasedTotal = Money.round2(prior + delta - oldContribution + refund.amountReleased)
                    val debit = actualDebit(snapshot, app)
                    val committed = moneyCommitted(snapshot, app)
                    if (Money.round2(releasedTotal + debit - committed).signum() > 0) {
                        warn(
                            "Refunds released for ${app.code} exceed the eligible amount; row will remain flagged"
                        )
                    }
                }
            }

            ImportDataset.RETURN -> {
                val ret = record as ReturnRecord
                if (ret.amount.signum() <= 0) error("amount must be greater than 0")
            }

            ImportDataset.ALLOTMENT -> {
                val alt = record as Allotment
                if (alt.allotmentPriceOverride != null && alt.allotmentPriceOverride.signum() <= 0) {
                    error("allotment_price_override must be greater than 0")
                }
                if (alt.debitOverride != null && alt.debitOverride.signum() < 0) {
                    error("debit_override cannot be negative")
                }
                val old = existing as? Allotment
                val movedAwayCode = batch.allotmentMovedFrom[alt.applicationId]
                val conflictExisting = snapshot.allotments.firstOrNull {
                    it.applicationId == alt.applicationId &&
                        it.code != old?.code &&
                        it.code != movedAwayCode
                }
                if (conflictExisting != null) {
                    error("An allotment (${conflictExisting.code}) already exists for application; only one allotment per application is allowed")
                } else if (alt.applicationId in batch.allotmentApps) {
                    error("Duplicate allotment for the same application within this file")
                }
                val app = snapshot.applications.firstOrNull { it.id == alt.applicationId }
                if (app != null) {
                    val applied = sharesApplied(snapshot, app)
                    if (alt.sharesAllotted > applied) {
                        error("shares_allotted (${alt.sharesAllotted}) exceeds shares applied ($applied)")
                    }
                    if (app.applicationStage == ApplicationStage.REJECTED) {
                        warn("Application ${app.code} is Rejected but has an allotment; row will remain flagged")
                    }
                    val sold = snapshot.sales
                        .filter { it.applicationId == app.id }
                        .sumOf { it.sharesSold }
                    if (alt.result == AllotmentResult.NOT_ALLOTTED && sold > 0) {
                        error("Cannot mark Not Allotted while $sold share(s) have already been sold")
                    }
                    if (alt.result == AllotmentResult.ALLOTTED && alt.sharesAllotted < sold) {
                        error("shares_allotted (${alt.sharesAllotted}) cannot be less than already sold shares ($sold)")
                    }
                }
            }

            ImportDataset.SALE -> {
                val sale = record as Sale
                if (sale.sharesSold <= 0) error("shares_sold must be greater than 0")
                if (sale.sellingPrice.signum() <= 0) error("selling_price must be greater than 0")
                if (sale.charges.signum() < 0) error("charges cannot be negative")
                val old = existing as? Sale
                val app = snapshot.applications.firstOrNull { it.id == sale.applicationId }
                if (app != null) {
                    val allotted = snapshot.allotments
                        .filter { it.applicationId == app.id && it.result == AllotmentResult.ALLOTTED }
                        .sumOf { it.sharesAllotted }
                    val hasAllottedResult = snapshot.allotments.any {
                        it.applicationId == app.id && it.result == AllotmentResult.ALLOTTED
                    }
                    if (!hasAllottedResult) {
                        warn("Application ${app.code} has no Allotted allotment; row will remain flagged")
                    } else {
                        val prior = snapshot.sales
                            .filter { it.applicationId == app.id }
                            .sumOf { it.sharesSold }
                        val delta = batch.saleSharesByApp[app.id] ?: 0
                        val oldContribution =
                            if (old != null && old.applicationId == app.id) old.sharesSold else 0
                        val total = prior + delta - oldContribution + sale.sharesSold
                        if (total > allotted) {
                            error("Shares sold exceed shares held ($allotted allotted); overselling is not allowed")
                        }
                    }
                }
                if (old != null) {
                    val credited = snapshot.bankCredits
                        .filter { it.saleId == old.id }
                        .fold(Money.ZERO) { acc, c -> acc + c.amountCredited }
                    if (credited > netSaleAmount(sale)) {
                        warn("Existing bank credits exceed the updated net sale amount; rows will remain flagged")
                    }
                }
            }

            ImportDataset.BANK_CREDIT -> {
                val credit = record as BankCredit
                if (credit.amountCredited.signum() <= 0) error("amount_credited must be greater than 0")
                val sale = snapshot.sales.firstOrNull { it.id == credit.saleId }
                if (sale != null) {
                    val old = existing as? BankCredit
                    val prior = snapshot.bankCredits
                        .filter { it.saleId == sale.id }
                        .fold(Money.ZERO) { acc, c -> acc + c.amountCredited }
                    val delta = batch.creditedBySale[sale.id] ?: Money.ZERO
                    val oldContribution =
                        if (old != null && old.saleId == sale.id) old.amountCredited else Money.ZERO
                    val creditedTotal = Money.round2(prior + delta - oldContribution + credit.amountCredited)
                    val net = netSaleAmount(sale)
                    if (creditedTotal > net) {
                        warn(
                            "Bank credits for ${sale.code} (${Money.formatIndian(creditedTotal, true)}) exceed the net sale " +
                                "amount (${Money.formatIndian(net, true)}); row will remain flagged"
                        )
                    }
                }
            }

            ImportDataset.ACCOUNT -> Unit
        }
        return findings
    }

    private fun ipoPrice(snapshot: LedgerSnapshot, app: Application): BigDecimal? {
        val ipo = snapshot.ipos.firstOrNull { it.id == app.ipoId }
        return app.priceOverride ?: ipo?.let { it.finalIssuePrice ?: it.priceMax }
    }

    private fun sharesApplied(snapshot: LedgerSnapshot, app: Application): Int {
        val ipo = snapshot.ipos.firstOrNull { it.id == app.ipoId }
        return app.lots * (ipo?.lotSize ?: 0)
    }

    private fun applicationAmount(snapshot: LedgerSnapshot, app: Application): BigDecimal {
        val price = ipoPrice(snapshot, app) ?: return Money.ZERO
        return Money.round2(Money.of(sharesApplied(snapshot, app)) * price)
    }

    private fun moneyCommitted(snapshot: LedgerSnapshot, app: Application): BigDecimal =
        if (app.applicationMethod == ApplicationMethod.FRIEND) {
            snapshot.fundAllocations
                .filter { it.applicationId == app.id }
                .fold(Money.ZERO) { acc, a -> acc + a.amountUsed }
        } else if (app.mandateStatus == MandateStatus.APPROVED) {
            applicationAmount(snapshot, app)
        } else {
            Money.ZERO
        }

    private fun actualDebit(snapshot: LedgerSnapshot, app: Application): BigDecimal {
        val price = ipoPrice(snapshot, app)
        return snapshot.allotments
            .filter { it.applicationId == app.id }
            .fold(Money.ZERO) { acc, alt ->
                if (alt.result != AllotmentResult.ALLOTTED) {
                    acc
                } else {
                    val usedPrice = alt.allotmentPriceOverride ?: price ?: Money.ZERO
                    val amount = alt.debitOverride
                        ?: Money.round2(Money.of(alt.sharesAllotted) * usedPrice)
                    Money.round2(acc + amount)
                }
            }
    }

    private fun netSaleAmount(sale: Sale): BigDecimal {
        val gross = Money.round2(Money.of(sale.sharesSold) * sale.sellingPrice)
        return Money.round2(gross - sale.charges)
    }
}
