package com.ipomanager.app.data.repository

import androidx.room.withTransaction
import com.ipomanager.app.data.local.AccountEntity
import com.ipomanager.app.data.local.AllotmentEntity
import com.ipomanager.app.data.local.AppDatabase
import com.ipomanager.app.data.local.AuditLogEntity
import com.ipomanager.app.data.local.IdSequenceEntity
import com.ipomanager.app.data.local.LookupValueEntity
import com.ipomanager.app.data.local.SaleEntity
import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.math.BigDecimal

/**
 * Single write boundary for all ledger facts. Every mutation runs in one Room
 * transaction together with ID allocation and an append-only audit entry.
 * Repositories enforce hard blocks and override rules; all financial figures
 * remain derived by the pure domain engine.
 */
class LedgerRepository(
    private val db: AppDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val master = db.masterDao()
    private val fund = db.fundDao()
    private val trade = db.tradeDao()
    private val audit = db.auditDao()

    // ------------------------------------------------------------------ Flows

    fun observeSnapshot(): Flow<LedgerSnapshot> {
        val masterFlows = combine(
            master.observeActiveIpos(),
            master.observeActiveAccounts(),
            master.observeActiveApplications(),
            fund.observeActiveTransfers(),
            fund.observeActiveAllocations(),
        ) { ipos, accounts, apps, transfers, allocations ->
            MasterPart(
                ipos.map { it.toDomain() },
                accounts.map { it.toDomain() },
                apps.map { it.toDomain() },
                transfers.map { it.toDomain() },
                allocations.map { it.toDomain() },
            )
        }
        val fundTradeFlows = combine(
            fund.observeActiveRefunds(),
            fund.observeActiveReturns(),
            trade.observeAllotments(),
            trade.observeActiveSales(),
            trade.observeActiveCredits(),
        ) { refunds, returns, allotments, sales, credits ->
            FundTradePart(
                refunds.map { it.toDomain() },
                returns.map { it.toDomain() },
                allotments.map { it.toDomain() },
                sales.map { it.toDomain() },
                credits.map { it.toDomain() },
            )
        }
        return combine(masterFlows, fundTradeFlows) { m, f ->
            LedgerSnapshot(
                ipos = m.ipos,
                accounts = m.accounts,
                applications = m.applications,
                fundTransfers = m.transfers,
                fundAllocations = m.allocations,
                refunds = f.refunds,
                returns = f.returns,
                allotments = f.allotments,
                sales = f.sales,
                bankCredits = f.credits,
            )
        }
    }

    /** All records including archived ones (for archived filter / restore UI). */
    fun observeAllSnapshot(): Flow<LedgerSnapshot> = combineSnapshots(all = true)

    /** Archived records only (for the Archived filter / restore UI). */
    fun observeArchivedSnapshot(): Flow<LedgerSnapshot> = combineSnapshots(all = true, archivedOnly = true)

    private fun combineSnapshots(all: Boolean, archivedOnly: Boolean = false): Flow<LedgerSnapshot> {
        if (!archivedOnly && !all) return observeSnapshot()
        val masterFlows = combine(
            if (all) master.observeAllIpos() else master.observeActiveIpos(),
            if (all) master.observeAllAccounts() else master.observeActiveAccounts(),
            if (all) master.observeAllApplications() else master.observeActiveApplications(),
            if (all) fund.observeAllTransfers() else fund.observeActiveTransfers(),
            if (all) fund.observeAllAllocations() else fund.observeActiveAllocations(),
        ) { ipos, accounts, apps, transfers, allocations ->
            MasterPart(
                ipos.map { it.toDomain() }.pick(archivedOnly) { it.archivedAt },
                accounts.map { it.toDomain() }.pick(archivedOnly) { it.archivedAt },
                apps.map { it.toDomain() }.pick(archivedOnly) { it.archivedAt },
                transfers.map { it.toDomain() }.pick(archivedOnly) { it.archivedAt },
                allocations.map { it.toDomain() }.pick(archivedOnly) { it.archivedAt },
            )
        }
        val fundTradeFlows = combine(
            if (all) fund.observeAllRefunds() else fund.observeActiveRefunds(),
            if (all) fund.observeAllReturns() else fund.observeActiveReturns(),
            trade.observeAllotments(),
            if (all) trade.observeAllSales() else trade.observeActiveSales(),
            if (all) trade.observeAllCredits() else trade.observeActiveCredits(),
        ) { refunds, returns, allotments, sales, credits ->
            FundTradePart(
                refunds.map { it.toDomain() }.pick(archivedOnly) { it.archivedAt },
                returns.map { it.toDomain() }.pick(archivedOnly) { it.archivedAt },
                if (archivedOnly) emptyList() else allotments.map { it.toDomain() },
                sales.map { it.toDomain() }.pick(archivedOnly) { it.archivedAt },
                credits.map { it.toDomain() }.pick(archivedOnly) { it.archivedAt },
            )
        }
        return combine(masterFlows, fundTradeFlows) { m, f ->
            LedgerSnapshot(
                ipos = m.ipos,
                accounts = m.accounts,
                applications = m.applications,
                fundTransfers = m.transfers,
                fundAllocations = m.allocations,
                refunds = f.refunds,
                returns = f.returns,
                allotments = f.allotments,
                sales = f.sales,
                bankCredits = f.credits,
            )
        }
    }

    private fun <T> List<T>.pick(archivedOnly: Boolean, archivedAt: (T) -> Long?): List<T> =
        if (archivedOnly) filter { archivedAt(it) != null } else this

    suspend fun readActiveSnapshot(): LedgerSnapshot = observeSnapshot().first()

    suspend fun readAllSnapshot(): LedgerSnapshot = observeAllSnapshot().first()

    /** Export sequences + any raw counts needed by backup metadata. */
    suspend fun activeCounts(): Map<String, Int> {
        val s = readActiveSnapshot()
        return linkedMapOf(
            "ipos" to s.ipos.size,
            "accounts" to s.accounts.size,
            "applications" to s.applications.size,
            "fund_transfers" to s.fundTransfers.size,
            "fund_allocations" to s.fundAllocations.size,
            "refunds" to s.refunds.size,
            "returns" to s.returns.size,
            "allotments" to s.allotments.size,
            "sales" to s.sales.size,
            "bank_credits" to s.bankCredits.size,
        )
    }

    /**
     * Danger zone wipe: removes all ledger/master/lookup rows, resets sequences
     * and keeps the append-only audit trail, recording DATABASE_CLEARED.
     */
    suspend fun wipeAllData() = db.withTransaction {
        val counts = activeCounts()
        val sql = db.openHelper.writableDatabase
        for (table in listOf(
            "bank_credits", "sales", "allotments", "refunds", "returns",
            "fund_allocations", "fund_transfers", "applications", "accounts", "ipos", "lookup_values",
        )) {
            sql.execSQL("DELETE FROM $table")
        }
        sql.execSQL("UPDATE id_sequences SET last_number = 0")
        for ((key, values) in AppDatabase.DEFAULT_LOOKUPS) {
            values.forEachIndexed { index, value ->
                sql.execSQL(
                    "INSERT OR IGNORE INTO lookup_values(list_key, value, sort_order, is_active) VALUES (?, ?, ?, 1)",
                    arrayOf(key, value, index),
                )
            }
        }
        val now = clock()
        audit.write(
            now, "DATABASE_CLEARED", "SYSTEM", "DATABASE",
            null, counts.mapValues { it.value }, "All data wiped by user (audit trail preserved)",
        )
    }
    private data class MasterPart(
        val ipos: List<Ipo>,
        val accounts: List<Account>,
        val applications: List<Application>,
        val transfers: List<FundTransfer>,
        val allocations: List<FundAllocation>,
    )

    private data class FundTradePart(
        val refunds: List<Refund>,
        val returns: List<ReturnRecord>,
        val allotments: List<Allotment>,
        val sales: List<Sale>,
        val credits: List<BankCredit>,
    )

    fun observeAudit(): Flow<List<AuditLogEntity>> = audit.observeAudit()

    suspend fun readAudit(): List<AuditLogEntity> = audit.getAllAudit()

    fun observeLookups(key: String): Flow<List<LookupValueEntity>> = audit.observeLookups(key)

    fun observeAllLookups(): Flow<List<LookupValueEntity>> = audit.observeAllLookups()

    // ------------------------------------------------------------------ Helpers

    private suspend fun nextCode(prefix: String): String {
        audit.ensureSequence(IdSequenceEntity(prefix, 0))
        audit.incrementSequence(prefix)
        val n = audit.getSequence(prefix) ?: 0
        return prefix + n.toString().padStart(4, '0')
    }

    private fun text(value: String): String = value.trim()

    private fun requireText(value: String, field: String): String {
        val cleaned = value.trim()
        if (cleaned.isEmpty()) throw ValidationException("$field is required")
        return cleaned
    }

    private fun moneyField(value: BigDecimal, field: String): BigDecimal {
        if (value.stripTrailingZeros().scale() > 2) {
            throw ValidationException("$field supports at most 2 decimal places")
        }
        return Money.round2(value)
    }

    private fun positiveMoney(value: BigDecimal, field: String): BigDecimal {
        val rounded = moneyField(value, field)
        if (rounded.signum() <= 0) throw ValidationException("$field must be greater than 0")
        return rounded
    }

    private fun nonNegativeMoney(value: BigDecimal, field: String): BigDecimal {
        val rounded = moneyField(value, field)
        if (rounded.signum() < 0) throw ValidationException("$field cannot be negative")
        return rounded
    }

    private fun optionalPositiveMoney(value: BigDecimal?, field: String): BigDecimal? {
        if (value == null) return null
        val rounded = moneyField(value, field)
        if (rounded.signum() <= 0) throw ValidationException("$field must be greater than 0")
        return rounded
    }

    private fun optionalNonNegativeMoney(value: BigDecimal?, field: String): BigDecimal? {
        if (value == null) return null
        val rounded = moneyField(value, field)
        if (rounded.signum() < 0) throw ValidationException("$field cannot be negative")
        return rounded
    }

    private fun effectiveIssuePrice(ipo: Ipo): BigDecimal = ipo.finalIssuePrice ?: ipo.priceMax

    private fun applicationAmount(app: Application, ipo: Ipo): BigDecimal {
        val price = app.priceOverride ?: effectiveIssuePrice(ipo)
        val shares = app.lots.toLong() * ipo.lotSize.toLong()
        return Money.round2(Money.of(shares) * price)
    }

    private fun allotmentDebit(allotment: Allotment, app: Application, ipo: Ipo): BigDecimal {
        if (allotment.result != AllotmentResult.ALLOTTED) return Money.ZERO
        val price = allotment.allotmentPriceOverride
            ?: app.priceOverride
            ?: effectiveIssuePrice(ipo)
        val computed = Money.round2(Money.of(allotment.sharesAllotted.toLong()) * price)
        return Money.round2(allotment.debitOverride ?: computed)
    }

    private suspend fun activeIpo(id: Long): Ipo {
        val entity = master.getIpo(id) ?: throw ValidationException("IPO not found")
        if (entity.archivedAt != null) throw ValidationException("IPO is archived")
        return entity.toDomain()
    }

    private suspend fun activeAccount(id: Long): Account {
        val entity = master.getAccount(id) ?: throw ValidationException("Account not found")
        if (entity.archivedAt != null) throw ValidationException("Account is archived")
        return entity.toDomain()
    }

    private suspend fun activeApplication(id: Long): Application {
        val entity = master.getApplication(id) ?: throw ValidationException("Application not found")
        if (entity.archivedAt != null) throw ValidationException("Application is archived")
        return entity.toDomain()
    }

    private suspend fun activeTransfer(id: Long): FundTransfer {
        val entity = fund.getTransfer(id) ?: throw ValidationException("Fund transfer not found")
        if (entity.archivedAt != null) throw ValidationException("Fund transfer is archived")
        return entity.toDomain()
    }

    private suspend fun activeSale(id: Long): Sale {
        val entity = trade.getSale(id) ?: throw ValidationException("Sale not found")
        if (entity.archivedAt != null) throw ValidationException("Sale is archived")
        return entity.toDomain()
    }

    private fun overlapError(previous: BigDecimal, new: BigDecimal, limit: BigDecimal): Boolean =
        Money.round2(previous + new).compareTo(limit) > 0

    // ------------------------------------------------------------------ IPO

    private fun normalizeIpo(record: Ipo): Ipo = record.copy(
        name = requireText(record.name, "IPO name"),
        companyName = record.companyName.trim(),
        priceMax = nonNegativeMoney(record.priceMax, "Price max"),
        priceMin = optionalNonNegativeMoney(record.priceMin, "Price min"),
        finalIssuePrice = optionalPositiveMoney(record.finalIssuePrice, "Final issue price"),
        lotSize = record.lotSize.also {
            if (it <= 0) throw ValidationException("Lot size must be greater than 0")
        },
        maxInvestment = optionalNonNegativeMoney(record.maxInvestment, "Max investment"),
        listingPrice = optionalNonNegativeMoney(record.listingPrice, "Listing price"),
        currentMarketPrice = optionalNonNegativeMoney(record.currentMarketPrice, "Current market price"),
        remarks = record.remarks.trim(),
    )

    suspend fun createIpo(draft: Ipo): Ipo = db.withTransaction {
        val now = clock()
        val normalized = normalizeIpo(draft)
        val code = nextCode("IPO")
        val candidate = normalized.copy(
            id = 0, code = code, createdAt = now, updatedAt = now, archivedAt = null,
        )
        val id = master.insertIpo(candidate.toEntity())
        val saved = candidate.copy(id = id)
        audit.write(now, "CREATED", "IPO", code, null, saved.toAuditMap())
        saved
    }

    suspend fun updateIpo(record: Ipo): Ipo = db.withTransaction {
        val now = clock()
        val existing = master.getIpo(record.id) ?: throw NotFoundException("IPO not found")
        if (existing.archivedAt != null) throw ValidationException("Cannot update an archived IPO")
        val normalized = normalizeIpo(record)
        val updated = normalized.copy(
            code = existing.code, createdAt = existing.createdAt, updatedAt = now, archivedAt = null,
        )
        master.updateIpo(updated.toEntity())
        audit.write(
            now, "UPDATED", "IPO", updated.code,
            existing.toDomain().toAuditMap(), updated.toAuditMap(),
        )
        updated
    }

    suspend fun archiveIpo(id: Long) = db.withTransaction {
        val now = clock()
        val existing = master.getIpo(id)?.takeIf { it.archivedAt == null }
            ?: throw NotFoundException("Active IPO not found")
        val dependants = master.countActiveApplicationsForIpo(id)
        if (dependants > 0) {
            throw DependencyBlockedException("IPO", listOf("$dependants active application(s)"))
        }
        master.archiveIpo(id, now)
        val previous = existing.toDomain()
        val archived = previous.copy(archivedAt = now, updatedAt = now)
        audit.write(now, "ARCHIVED", "IPO", previous.code, previous.toAuditMap(), archived.toAuditMap())
    }

    suspend fun restoreIpo(id: Long) = db.withTransaction {
        val now = clock()
        val existing = master.getIpo(id)?.takeIf { it.archivedAt != null }
            ?: throw NotFoundException("Archived IPO not found")
        master.restoreIpo(id, now)
        val previous = existing.toDomain()
        val restored = previous.copy(archivedAt = null, updatedAt = now)
        audit.write(now, "RESTORED", "IPO", previous.code, previous.toAuditMap(), restored.toAuditMap())
    }

    // ------------------------------------------------------------------ Account

    private fun normalizeAccount(record: Account): Account = record.copy(
        holderName = requireText(record.holderName, "Holder name"),
        nickname = requireText(record.nickname, "Nickname"),
        bankName = record.bankName.trim(),
        dematIdMasked = record.dematIdMasked.trim(),
        upiId = record.upiId.trim(),
        applicationPlatform = record.applicationPlatform.trim(),
        remarks = record.remarks.trim(),
    )

    suspend fun createAccount(draft: Account): Account = db.withTransaction {
        val now = clock()
        val normalized = normalizeAccount(draft)
        val code = nextCode("ACC")
        val candidate = normalized.copy(
            id = 0, code = code, createdAt = now, updatedAt = now, archivedAt = null,
        )
        val id = master.insertAccount(candidate.toEntity())
        val saved = candidate.copy(id = id)
        audit.write(now, "CREATED", "ACCOUNT", code, null, saved.toAuditMap())
        saved
    }

    suspend fun updateAccount(record: Account): Account = db.withTransaction {
        val now = clock()
        val existing = master.getAccount(record.id) ?: throw NotFoundException("Account not found")
        if (existing.archivedAt != null) throw ValidationException("Cannot update an archived account")
        val normalized = normalizeAccount(record)
        val updated = normalized.copy(
            code = existing.code, createdAt = existing.createdAt, updatedAt = now, archivedAt = null,
        )
        master.updateAccount(updated.toEntity())
        audit.write(
            now, "UPDATED", "ACCOUNT", updated.code,
            existing.toDomain().toAuditMap(), updated.toAuditMap(),
        )
        updated
    }

    suspend fun archiveAccount(id: Long) = db.withTransaction {
        val now = clock()
        val existing = master.getAccount(id)?.takeIf { it.archivedAt == null }
            ?: throw NotFoundException("Active account not found")
        val blockers = mutableListOf<String>()
        master.countActiveApplicationsForAccount(id).takeIf { it > 0 }?.let {
            blockers += "$it active application(s)"
        }
        master.countActiveTransfersForAccount(id).takeIf { it > 0 }?.let {
            blockers += "$it active fund transfer(s)"
        }
        master.countActiveRefundsForAccount(id).takeIf { it > 0 }?.let {
            blockers += "$it active refund(s)"
        }
        master.countActiveReturnsForAccount(id).takeIf { it > 0 }?.let {
            blockers += "$it active return(s)"
        }
        master.countActiveCreditsForAccount(id).takeIf { it > 0 }?.let {
            blockers += "$it active bank credit(s)"
        }
        if (blockers.isNotEmpty()) throw DependencyBlockedException("Account", blockers)
        master.archiveAccount(id, now)
        val previous = existing.toDomain()
        val archived = previous.copy(archivedAt = now, updatedAt = now)
        audit.write(now, "ARCHIVED", "ACCOUNT", previous.code, previous.toAuditMap(), archived.toAuditMap())
    }

    suspend fun restoreAccount(id: Long) = db.withTransaction {
        val now = clock()
        val existing = master.getAccount(id)?.takeIf { it.archivedAt != null }
            ?: throw NotFoundException("Archived account not found")
        master.restoreAccount(id, now)
        val previous = existing.toDomain()
        val restored = previous.copy(archivedAt = null, updatedAt = now)
        audit.write(now, "RESTORED", "ACCOUNT", previous.code, previous.toAuditMap(), restored.toAuditMap())
    }

    // ------------------------------------------------------------------ Application

    private suspend fun normalizeApplication(record: Application): Application {
        activeIpo(record.ipoId)
        activeAccount(record.accountId)
        if (record.lots < 0) throw ValidationException("Number of lots cannot be negative")
        if (record.applicationStage != ApplicationStage.DRAFT && record.lots <= 0) {
            throw ValidationException("Number of lots must be at least 1 for a non-draft application")
        }
        val number = record.applicationNumber?.trim()?.takeIf { it.isNotEmpty() }
        if (number != null) {
            val duplicate = master.countDuplicateApplicationNumber(number, record.id)
            if (duplicate > 0) throw ValidationException("Duplicate application number: $number")
        }
        return record.copy(
            appliedThrough = record.appliedThrough.trim(),
            applicationNumber = number,
            upiPaymentRef = record.upiPaymentRef?.trim()?.takeIf { it.isNotEmpty() },
            category = record.category.trim(),
            priceOverride = optionalPositiveMoney(record.priceOverride, "Price override"),
            remarks = record.remarks.trim(),
        )
    }

    suspend fun createApplication(draft: Application): Application = db.withTransaction {
        val now = clock()
        val normalized = normalizeApplication(draft)
        val code = nextCode("APP")
        val candidate = normalized.copy(
            id = 0, code = code, createdAt = now, updatedAt = now, archivedAt = null,
        )
        val id = master.insertApplication(candidate.toEntity())
        val saved = candidate.copy(id = id)
        audit.write(now, "CREATED", "APPLICATION", code, null, saved.toAuditMap())
        saved
    }

    suspend fun updateApplication(record: Application): Application = db.withTransaction {
        val now = clock()
        val existing = master.getApplication(record.id) ?: throw NotFoundException("Application not found")
        if (existing.archivedAt != null) throw ValidationException("Cannot update an archived application")
        val normalized = normalizeApplication(record)
        val updated = normalized.copy(
            code = existing.code, createdAt = existing.createdAt, updatedAt = now, archivedAt = null,
        )
        master.updateApplication(updated.toEntity())
        audit.write(
            now, "UPDATED", "APPLICATION", updated.code,
            existing.toDomain().toAuditMap(), updated.toAuditMap(),
        )
        updated
    }

    suspend fun archiveApplication(id: Long) = db.withTransaction {
        val now = clock()
        val existing = master.getApplication(id)?.takeIf { it.archivedAt == null }
            ?: throw NotFoundException("Active application not found")
        val blockers = mutableListOf<String>()
        fund.countActiveAllocationsForApplication(id).takeIf { it > 0 }?.let {
            blockers += "$it active fund allocation(s)"
        }
        fund.countActiveRefundsForApplication(id).takeIf { it > 0 }?.let {
            blockers += "$it active refund(s)"
        }
        master.countAllotmentsForApplication(id).takeIf { it > 0 }?.let {
            blockers += "$it allotment record(s)"
        }
        trade.countActiveSalesForApplication(id).takeIf { it > 0 }?.let {
            blockers += "$it active sale(s)"
        }
        if (blockers.isNotEmpty()) throw DependencyBlockedException("Application", blockers)
        master.archiveApplication(id, now)
        val previous = existing.toDomain()
        val archived = previous.copy(archivedAt = now, updatedAt = now)
        audit.write(now, "ARCHIVED", "APPLICATION", previous.code, previous.toAuditMap(), archived.toAuditMap())
    }

    suspend fun restoreApplication(id: Long) = db.withTransaction {
        val now = clock()
        val existing = master.getApplication(id)?.takeIf { it.archivedAt != null }
            ?: throw NotFoundException("Archived application not found")
        master.restoreApplication(id, now)
        val previous = existing.toDomain()
        val restored = previous.copy(archivedAt = null, updatedAt = now)
        audit.write(now, "RESTORED", "APPLICATION", previous.code, previous.toAuditMap(), restored.toAuditMap())
    }

    // ------------------------------------------------------------------ Fund transfer

    private fun normalizeTransfer(record: FundTransfer): FundTransfer {
        val time = record.transactionTime.trim()
        if (time.isNotEmpty() && !Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(time)) {
            throw ValidationException("Transaction time must be HH:mm")
        }
        return record.copy(
            amount = positiveMoney(record.amount, "Amount"),
            transactionTime = time,
            transferMode = record.transferMode.trim(),
            receiver = requireText(record.receiver, "Receiver"),
            utrReference = record.utrReference?.trim()?.takeIf { it.isNotEmpty() },
            purpose = record.purpose.trim(),
            remarks = record.remarks.trim(),
        )
    }

    suspend fun createTransfer(draft: FundTransfer): FundTransfer = db.withTransaction {
        val now = clock()
        activeAccount(draft.senderAccountId)
        val normalized = normalizeTransfer(draft)
        val code = nextCode("TRF")
        val candidate = normalized.copy(
            id = 0, code = code, createdAt = now, updatedAt = now, archivedAt = null,
        )
        val id = fund.insertTransfer(candidate.toEntity())
        val saved = candidate.copy(id = id)
        audit.write(now, "CREATED", "FUND_TRANSFER", code, null, saved.toAuditMap())
        saved
    }

    suspend fun updateTransfer(record: FundTransfer): FundTransfer = db.withTransaction {
        val now = clock()
        val existing = fund.getTransfer(record.id) ?: throw NotFoundException("Fund transfer not found")
        if (existing.archivedAt != null) throw ValidationException("Cannot update an archived fund transfer")
        activeAccount(record.senderAccountId)
        val normalized = normalizeTransfer(record)
        val updated = normalized.copy(
            code = existing.code, createdAt = existing.createdAt, updatedAt = now, archivedAt = null,
        )
        fund.updateTransfer(updated.toEntity())
        audit.write(
            now, "UPDATED", "FUND_TRANSFER", updated.code,
            existing.toDomain().toAuditMap(), updated.toAuditMap(),
        )
        updated
    }

    suspend fun archiveTransfer(id: Long) = db.withTransaction {
        val now = clock()
        val existing = fund.getTransfer(id)?.takeIf { it.archivedAt == null }
            ?: throw NotFoundException("Active fund transfer not found")
        val blockers = mutableListOf<String>()
        fund.countActiveAllocationsForTransfer(id).takeIf { it > 0 }?.let {
            blockers += "$it active fund allocation(s)"
        }
        fund.countActiveReceivedReturnsForTransfer(id).takeIf { it > 0 }?.let {
            blockers += "$it active received return(s)"
        }
        if (blockers.isNotEmpty()) throw DependencyBlockedException("Fund transfer", blockers)
        fund.archiveTransfer(id, now)
        val previous = existing.toDomain()
        val archived = previous.copy(archivedAt = now, updatedAt = now)
        audit.write(now, "ARCHIVED", "FUND_TRANSFER", previous.code, previous.toAuditMap(), archived.toAuditMap())
    }

    suspend fun restoreTransfer(id: Long) = db.withTransaction {
        val now = clock()
        val existing = fund.getTransfer(id)?.takeIf { it.archivedAt != null }
            ?: throw NotFoundException("Archived fund transfer not found")
        fund.restoreTransfer(id, now)
        val previous = existing.toDomain()
        val restored = previous.copy(archivedAt = null, updatedAt = now)
        audit.write(now, "RESTORED", "FUND_TRANSFER", previous.code, previous.toAuditMap(), restored.toAuditMap())
    }

    // ------------------------------------------------------------------ Fund allocation

    private suspend fun allocationOverrideReasons(
        app: Application,
        ipo: Ipo,
        transferId: Long?,
        amount: BigDecimal,
        excludeAllocationId: Long,
    ): List<String> {
        val reasons = mutableListOf<String>()
        if (app.applicationMethod == ApplicationMethod.SELF) {
            reasons += "funds allocated to a Self application"
        }
        val alreadyLinked = fund.getActiveAllocationsForApplication(app.id)
            .filter { it.id != excludeAllocationId }
            .fold(Money.ZERO) { acc, entity -> acc + entity.amountUsed }
        if (overlapError(alreadyLinked, amount, applicationAmount(app, ipo))) {
            reasons += "linked funds would exceed the application amount"
        }
        if (transferId != null) {
            val transfer = activeTransfer(transferId)
            val alreadyUsed = fund.getActiveAllocationsForTransfer(transferId)
                .filter { it.id != excludeAllocationId }
                .fold(Money.ZERO) { acc, entity -> acc + entity.amountUsed }
            if (overlapError(alreadyUsed, amount, transfer.amount)) {
                reasons += "allocations would exceed the source transfer amount"
            }
        }
        return reasons
    }

    private suspend fun saveAllocation(
        draft: FundAllocation,
        existingEntity: com.ipomanager.app.data.local.FundAllocationEntity?,
        overrideReason: String?,
    ): FundAllocation {
        val app = activeApplication(draft.applicationId)
        val ipo = activeIpo(app.ipoId)
        draft.transferId?.let { activeTransfer(it) }
        val normalized = draft.copy(
            amountUsed = positiveMoney(draft.amountUsed, "Amount used"),
            remarks = draft.remarks.trim(),
        )
        val excludeId = existingEntity?.id ?: 0L
        val reasons = allocationOverrideReasons(app, ipo, normalized.transferId, normalized.amountUsed, excludeId)
        val reason = overrideReason?.trim()?.takeIf { it.isNotEmpty() }
        if (reasons.isNotEmpty() && reason == null) {
            throw OverrideRequiredException(
                "Override required: " + reasons.joinToString("; ") + ". Provide a reason to continue."
            )
        }
        val now = clock()
        val saved: FundAllocation
        if (existingEntity == null) {
            val code = nextCode("ALC")
            val candidate = normalized.copy(
                id = 0, code = code, createdAt = now, updatedAt = now, archivedAt = null,
            )
            val id = fund.insertAllocation(candidate.toEntity())
            saved = candidate.copy(id = id)
        } else {
            saved = normalized.copy(
                id = existingEntity.id,
                code = existingEntity.code,
                createdAt = existingEntity.createdAt,
                updatedAt = now,
                archivedAt = null,
            )
            fund.updateAllocation(saved.toEntity())
        }
        val newMap = saved.toAuditMap().toMutableMap()
        reason?.let { newMap["override_reason"] = it }
        when {
            existingEntity == null && reasons.isNotEmpty() ->
                audit.write(now, "OVERRIDE", "FUND_ALLOCATION", saved.code, null, newMap, reason)
            existingEntity == null ->
                audit.write(now, "CREATED", "FUND_ALLOCATION", saved.code, null, newMap, reason)
            reasons.isNotEmpty() ->
                audit.write(
                    now, "OVERRIDE", "FUND_ALLOCATION", saved.code,
                    existingEntity.toDomain().toAuditMap(), newMap, reason,
                )
            else ->
                audit.write(
                    now, "UPDATED", "FUND_ALLOCATION", saved.code,
                    existingEntity.toDomain().toAuditMap(), newMap, reason,
                )
        }
        return saved
    }

    suspend fun createAllocation(
        draft: FundAllocation,
        overrideReason: String? = null,
    ): FundAllocation = db.withTransaction {
        saveAllocation(draft, null, overrideReason)
    }

    suspend fun updateAllocation(
        record: FundAllocation,
        overrideReason: String? = null,
    ): FundAllocation = db.withTransaction {
        val existing = fund.getAllocation(record.id) ?: throw NotFoundException("Fund allocation not found")
        if (existing.archivedAt != null) throw ValidationException("Cannot update an archived fund allocation")
        saveAllocation(record, existing, overrideReason)
    }

    suspend fun archiveAllocation(id: Long) = db.withTransaction {
        val now = clock()
        val existing = fund.getAllocation(id)?.takeIf { it.archivedAt == null }
            ?: throw NotFoundException("Active fund allocation not found")
        fund.archiveAllocation(id, now)
        val previous = existing.toDomain()
        val archived = previous.copy(archivedAt = now, updatedAt = now)
        audit.write(now, "ARCHIVED", "FUND_ALLOCATION", previous.code, previous.toAuditMap(), archived.toAuditMap())
    }

    suspend fun restoreAllocation(id: Long) = db.withTransaction {
        val now = clock()
        val existing = fund.getAllocation(id)?.takeIf { it.archivedAt != null }
            ?: throw NotFoundException("Archived fund allocation not found")
        fund.restoreAllocation(id, now)
        val previous = existing.toDomain()
        val restored = previous.copy(archivedAt = null, updatedAt = now)
        audit.write(now, "RESTORED", "FUND_ALLOCATION", previous.code, previous.toAuditMap(), restored.toAuditMap())
    }

    // ------------------------------------------------------------------ Refund

    private suspend fun refundOverrideReasons(
        applicationId: Long,
        amount: BigDecimal,
        excludeRefundId: Long,
    ): List<String> {
        val app = activeApplication(applicationId)
        val ipo = activeIpo(app.ipoId)
        val linked = fund.getActiveAllocationsForApplication(app.id)
            .fold(Money.ZERO) { acc, entity -> acc + entity.amountUsed }
        val committed = when {
            app.applicationMethod == ApplicationMethod.FRIEND -> Money.round2(linked)
            app.mandateStatus == MandateStatus.APPROVED -> applicationAmount(app, ipo)
            else -> Money.ZERO
        }
        val allotment = trade.getAllotmentByApplication(app.id)?.toDomain()
        val debit = allotment?.let { allotmentDebit(it, app, ipo) } ?: Money.ZERO
        val alreadyReleased = fund.getActiveRefundsForApplication(app.id)
            .filter { it.id != excludeRefundId }
            .fold(Money.ZERO) { acc, entity -> acc + entity.amountReleased }
        val eligible = Money.max0(Money.round2(committed - debit - alreadyReleased))
        return if (amount > eligible) {
            listOf("refund exceeds eligible amount ${Money.formatIndian(eligible, true)}")
        } else emptyList()
    }

    private suspend fun saveRefund(
        draft: Refund,
        existingEntity: com.ipomanager.app.data.local.RefundEntity?,
        overrideReason: String?,
    ): Refund {
        activeApplication(draft.applicationId)
        activeAccount(draft.releasedToAccountId)
        val normalized = draft.copy(
            amountReleased = positiveMoney(draft.amountReleased, "Amount released"),
            reference = draft.reference?.trim()?.takeIf { it.isNotEmpty() },
            remarks = draft.remarks.trim(),
        )
        val reasons = refundOverrideReasons(
            normalized.applicationId, normalized.amountReleased, existingEntity?.id ?: 0L,
        )
        val reason = overrideReason?.trim()?.takeIf { it.isNotEmpty() }
        if (reasons.isNotEmpty() && reason == null) {
            throw OverrideRequiredException(
                "Override required: " + reasons.joinToString("; ") + ". Provide a reason to continue."
            )
        }
        val now = clock()
        val saved: Refund
        if (existingEntity == null) {
            val code = nextCode("RFD")
            val candidate = normalized.copy(
                id = 0, code = code, createdAt = now, updatedAt = now, archivedAt = null,
            )
            val id = fund.insertRefund(candidate.toEntity())
            saved = candidate.copy(id = id)
        } else {
            saved = normalized.copy(
                id = existingEntity.id,
                code = existingEntity.code,
                createdAt = existingEntity.createdAt,
                updatedAt = now,
                archivedAt = null,
            )
            fund.updateRefund(saved.toEntity())
        }
        val newMap = saved.toAuditMap().toMutableMap()
        reason?.let { newMap["override_reason"] = it }
        when {
            existingEntity == null && reasons.isNotEmpty() ->
                audit.write(now, "OVERRIDE", "REFUND", saved.code, null, newMap, reason)
            existingEntity == null ->
                audit.write(now, "CREATED", "REFUND", saved.code, null, newMap, reason)
            reasons.isNotEmpty() ->
                audit.write(
                    now, "OVERRIDE", "REFUND", saved.code,
                    existingEntity.toDomain().toAuditMap(), newMap, reason,
                )
            else ->
                audit.write(
                    now, "UPDATED", "REFUND", saved.code,
                    existingEntity.toDomain().toAuditMap(), newMap, reason,
                )
        }
        return saved
    }

    suspend fun createRefund(
        draft: Refund,
        overrideReason: String? = null,
    ): Refund = db.withTransaction {
        saveRefund(draft, null, overrideReason)
    }

    suspend fun updateRefund(
        record: Refund,
        overrideReason: String? = null,
    ): Refund = db.withTransaction {
        val existing = fund.getRefund(record.id) ?: throw NotFoundException("Refund not found")
        if (existing.archivedAt != null) throw ValidationException("Cannot update an archived refund")
        saveRefund(record, existing, overrideReason)
    }

    suspend fun archiveRefund(id: Long) = db.withTransaction {
        val now = clock()
        val existing = fund.getRefund(id)?.takeIf { it.archivedAt == null }
            ?: throw NotFoundException("Active refund not found")
        fund.archiveRefund(id, now)
        val previous = existing.toDomain()
        val archived = previous.copy(archivedAt = now, updatedAt = now)
        audit.write(now, "ARCHIVED", "REFUND", previous.code, previous.toAuditMap(), archived.toAuditMap())
    }

    suspend fun restoreRefund(id: Long) = db.withTransaction {
        val now = clock()
        val existing = fund.getRefund(id)?.takeIf { it.archivedAt != null }
            ?: throw NotFoundException("Archived refund not found")
        fund.restoreRefund(id, now)
        val previous = existing.toDomain()
        val restored = previous.copy(archivedAt = null, updatedAt = now)
        audit.write(now, "RESTORED", "REFUND", previous.code, previous.toAuditMap(), restored.toAuditMap())
    }

    // ------------------------------------------------------------------ Return

    private suspend fun normalizeReturn(record: ReturnRecord): ReturnRecord {
        val normalized = record.copy(
            amount = positiveMoney(record.amount, "Amount"),
            utrReference = record.utrReference?.trim()?.takeIf { it.isNotEmpty() },
            remarks = record.remarks.trim(),
        )
        if (normalized.status == ReturnStatus.RECEIVED && normalized.receivedDate == null) {
            throw ValidationException("Received date is required when status is Received")
        }
        normalized.transferId?.let { activeTransfer(it) }
        normalized.receivedInAccountId?.let { activeAccount(it) }
        return normalized
    }

    suspend fun createReturn(draft: ReturnRecord): ReturnRecord = db.withTransaction {
        val now = clock()
        val normalized = normalizeReturn(draft)
        val code = nextCode("RET")
        val candidate = normalized.copy(
            id = 0, code = code, createdAt = now, updatedAt = now, archivedAt = null,
        )
        val id = fund.insertReturn(candidate.toEntity())
        val saved = candidate.copy(id = id)
        audit.write(now, "CREATED", "RETURN", code, null, saved.toAuditMap())
        saved
    }

    suspend fun updateReturn(record: ReturnRecord): ReturnRecord = db.withTransaction {
        val now = clock()
        val existing = fund.getReturn(record.id) ?: throw NotFoundException("Return not found")
        if (existing.archivedAt != null) throw ValidationException("Cannot update an archived return")
        val normalized = normalizeReturn(record)
        val updated = normalized.copy(
            code = existing.code, createdAt = existing.createdAt, updatedAt = now, archivedAt = null,
        )
        fund.updateReturn(updated.toEntity())
        audit.write(
            now, "UPDATED", "RETURN", updated.code,
            existing.toDomain().toAuditMap(), updated.toAuditMap(),
        )
        updated
    }

    suspend fun archiveReturn(id: Long) = db.withTransaction {
        val now = clock()
        val existing = fund.getReturn(id)?.takeIf { it.archivedAt == null }
            ?: throw NotFoundException("Active return not found")
        fund.archiveReturn(id, now)
        val previous = existing.toDomain()
        val archived = previous.copy(archivedAt = now, updatedAt = now)
        audit.write(now, "ARCHIVED", "RETURN", previous.code, previous.toAuditMap(), archived.toAuditMap())
    }

    suspend fun restoreReturn(id: Long) = db.withTransaction {
        val now = clock()
        val existing = fund.getReturn(id)?.takeIf { it.archivedAt != null }
            ?: throw NotFoundException("Archived return not found")
        fund.restoreReturn(id, now)
        val previous = existing.toDomain()
        val restored = previous.copy(archivedAt = null, updatedAt = now)
        audit.write(now, "RESTORED", "RETURN", previous.code, previous.toAuditMap(), restored.toAuditMap())
    }

    // ------------------------------------------------------------------ Allotment

    private suspend fun normalizeAllotment(
        record: Allotment,
        existing: AllotmentEntity?,
    ): Allotment {
        val app = activeApplication(record.applicationId)
        val ipo = activeIpo(app.ipoId)
        if (existing != null) {
            if (existing.applicationId != record.applicationId) {
                throw ValidationException("Application cannot be changed on an existing allotment")
            }
            val sold = trade.getActiveSalesForApplication(app.id).sumOf { it.sharesSold }
            if (record.result != AllotmentResult.ALLOTTED && sold > 0) {
                throw ValidationException("Cannot switch to Not Allotted while shares have been sold")
            }
            if (record.result == AllotmentResult.ALLOTTED && record.sharesAllotted < sold) {
                throw ValidationException("Allotted shares cannot be less than already sold shares ($sold)")
            }
        } else if (trade.getAllotmentByApplication(record.applicationId) != null) {
            throw ValidationException("An allotment record already exists for this application")
        }
        val shares = when (record.result) {
            AllotmentResult.NOT_ALLOTTED -> 0
            AllotmentResult.ALLOTTED -> {
                if (record.sharesAllotted <= 0) {
                    throw ValidationException("Shares allotted must be greater than 0")
                }
                val applied = app.lots.toLong() * ipo.lotSize.toLong()
                if (record.sharesAllotted.toLong() > applied) {
                    throw ValidationException("Shares allotted cannot exceed shares applied ($applied)")
                }
                record.sharesAllotted
            }
        }
        return record.copy(
            sharesAllotted = shares,
            allotmentPriceOverride = optionalPositiveMoney(
                record.allotmentPriceOverride, "Allotment price override",
            ),
            debitOverride = optionalNonNegativeMoney(record.debitOverride, "Debit override"),
            remarks = record.remarks.trim(),
        )
    }

    suspend fun createAllotment(draft: Allotment): Allotment = db.withTransaction {
        val now = clock()
        val normalized = normalizeAllotment(draft, null)
        val code = nextCode("ALT")
        val candidate = normalized.copy(
            id = 0, code = code, createdAt = now, updatedAt = now,
        )
        val id = trade.insertAllotment(candidate.toEntity())
        val saved = candidate.copy(id = id)
        audit.write(now, "CREATED", "ALLOTMENT", code, null, saved.toAuditMap())
        saved
    }

    suspend fun updateAllotment(record: Allotment): Allotment = db.withTransaction {
        val now = clock()
        val existing = trade.getAllotment(record.id) ?: throw NotFoundException("Allotment not found")
        val normalized = normalizeAllotment(record, existing)
        val updated = normalized.copy(
            code = existing.code, createdAt = existing.createdAt, updatedAt = now,
        )
        trade.updateAllotment(updated.toEntity())
        audit.write(
            now, "UPDATED", "ALLOTMENT", updated.code,
            existing.toDomain().toAuditMap(), updated.toAuditMap(),
        )
        updated
    }

    suspend fun deleteAllotment(id: Long) = db.withTransaction {
        val now = clock()
        val existing = trade.getAllotment(id) ?: throw NotFoundException("Allotment not found")
        val sales = trade.countActiveSalesForApplication(existing.applicationId)
        if (sales > 0) {
            throw DependencyBlockedException("Allotment", listOf("$sales active sale(s)"))
        }
        trade.deleteAllotment(id)
        audit.write(now, "DELETED", "ALLOTMENT", existing.code, existing.toDomain().toAuditMap(), null)
    }

    // ------------------------------------------------------------------ Sale

    private suspend fun normalizeSale(
        record: Sale,
        existing: SaleEntity?,
    ): Sale {
        val app = activeApplication(record.applicationId)
        if (existing != null && existing.applicationId != record.applicationId) {
            throw ValidationException("Application cannot be changed on an existing sale")
        }
        val allotment = trade.getAllotmentByApplication(app.id)?.toDomain()
            ?: throw ValidationException("No allotment recorded for this application")
        if (allotment.result != AllotmentResult.ALLOTTED) {
            throw ValidationException("Shares can only be sold from an Allotted application")
        }
        if (record.sharesSold <= 0) throw ValidationException("Shares sold must be greater than 0")
        val alreadySold = trade.getActiveSalesForApplication(app.id)
            .filter { it.id != record.id }
            .sumOf { it.sharesSold }
        val held = allotment.sharesAllotted - alreadySold
        if (record.sharesSold > held) {
            throw ValidationException("Shares sold exceed shares held ($held)")
        }
        return record.copy(
            sellingPrice = positiveMoney(record.sellingPrice, "Selling price"),
            charges = nonNegativeMoney(record.charges, "Charges"),
            remarks = record.remarks.trim(),
        )
    }

    suspend fun createSale(draft: Sale): Sale = db.withTransaction {
        val now = clock()
        val normalized = normalizeSale(draft, null)
        val code = nextCode("SAL")
        val candidate = normalized.copy(
            id = 0, code = code, createdAt = now, updatedAt = now, archivedAt = null,
        )
        val id = trade.insertSale(candidate.toEntity())
        val saved = candidate.copy(id = id)
        audit.write(now, "CREATED", "SALE", code, null, saved.toAuditMap())
        saved
    }

    suspend fun updateSale(record: Sale): Sale = db.withTransaction {
        val now = clock()
        val existing = trade.getSale(record.id) ?: throw NotFoundException("Sale not found")
        if (existing.archivedAt != null) throw ValidationException("Cannot update an archived sale")
        val normalized = normalizeSale(record, existing)
        val updated = normalized.copy(
            code = existing.code, createdAt = existing.createdAt, updatedAt = now, archivedAt = null,
        )
        trade.updateSale(updated.toEntity())
        audit.write(
            now, "UPDATED", "SALE", updated.code,
            existing.toDomain().toAuditMap(), updated.toAuditMap(),
        )
        updated
    }

    suspend fun archiveSale(id: Long) = db.withTransaction {
        val now = clock()
        val existing = trade.getSale(id)?.takeIf { it.archivedAt == null }
            ?: throw NotFoundException("Active sale not found")
        val credits = trade.countActiveCreditsForSale(id)
        if (credits > 0) {
            throw DependencyBlockedException("Sale", listOf("$credits active bank credit(s)"))
        }
        trade.archiveSale(id, now)
        val previous = existing.toDomain()
        val archived = previous.copy(archivedAt = now, updatedAt = now)
        audit.write(now, "ARCHIVED", "SALE", previous.code, previous.toAuditMap(), archived.toAuditMap())
    }

    suspend fun restoreSale(id: Long) = db.withTransaction {
        val now = clock()
        val existing = trade.getSale(id)?.takeIf { it.archivedAt != null }
            ?: throw NotFoundException("Archived sale not found")
        trade.restoreSale(id, now)
        val previous = existing.toDomain()
        val restored = previous.copy(archivedAt = null, updatedAt = now)
        audit.write(now, "RESTORED", "SALE", previous.code, previous.toAuditMap(), restored.toAuditMap())
    }

    // ------------------------------------------------------------------ Bank credit

    private suspend fun normalizeCredit(
        record: BankCredit,
        existing: com.ipomanager.app.data.local.BankCreditEntity?,
    ): BankCredit {
        val sale = activeSale(record.saleId)
        if (existing != null && existing.saleId != record.saleId) {
            throw ValidationException("Sale cannot be changed on an existing bank credit")
        }
        activeAccount(record.accountId)
        val amount = positiveMoney(record.amountCredited, "Amount credited")
        val gross = Money.round2(Money.of(sale.sharesSold.toLong()) * sale.sellingPrice)
        val netSale = Money.round2(gross - sale.charges)
        val alreadyCredited = trade.getActiveCreditsForSale(sale.id)
            .filter { it.id != record.id }
            .fold(Money.ZERO) { acc, entity -> acc + entity.amountCredited }
        if (overlapError(alreadyCredited, amount, netSale)) {
            throw ValidationException(
                "Bank credits cannot exceed net sale amount ${Money.formatIndian(netSale, true)}"
            )
        }
        return record.copy(
            amountCredited = amount,
            utrReference = record.utrReference?.trim()?.takeIf { it.isNotEmpty() },
            remarks = record.remarks.trim(),
        )
    }

    suspend fun createBankCredit(draft: BankCredit): BankCredit = db.withTransaction {
        val now = clock()
        val normalized = normalizeCredit(draft, null)
        val code = nextCode("CRD")
        val candidate = normalized.copy(
            id = 0, code = code, createdAt = now, updatedAt = now, archivedAt = null,
        )
        val id = trade.insertCredit(candidate.toEntity())
        val saved = candidate.copy(id = id)
        audit.write(now, "CREATED", "BANK_CREDIT", code, null, saved.toAuditMap())
        saved
    }

    suspend fun updateBankCredit(record: BankCredit): BankCredit = db.withTransaction {
        val now = clock()
        val existing = trade.getCredit(record.id) ?: throw NotFoundException("Bank credit not found")
        if (existing.archivedAt != null) throw ValidationException("Cannot update an archived bank credit")
        val normalized = normalizeCredit(record, existing)
        val updated = normalized.copy(
            code = existing.code, createdAt = existing.createdAt, updatedAt = now, archivedAt = null,
        )
        trade.updateCredit(updated.toEntity())
        audit.write(
            now, "UPDATED", "BANK_CREDIT", updated.code,
            existing.toDomain().toAuditMap(), updated.toAuditMap(),
        )
        updated
    }

    suspend fun archiveBankCredit(id: Long) = db.withTransaction {
        val now = clock()
        val existing = trade.getCredit(id)?.takeIf { it.archivedAt == null }
            ?: throw NotFoundException("Active bank credit not found")
        trade.archiveCredit(id, now)
        val previous = existing.toDomain()
        val archived = previous.copy(archivedAt = now, updatedAt = now)
        audit.write(now, "ARCHIVED", "BANK_CREDIT", previous.code, previous.toAuditMap(), archived.toAuditMap())
    }

    suspend fun restoreBankCredit(id: Long) = db.withTransaction {
        val now = clock()
        val existing = trade.getCredit(id)?.takeIf { it.archivedAt != null }
            ?: throw NotFoundException("Archived bank credit not found")
        trade.restoreCredit(id, now)
        val previous = existing.toDomain()
        val restored = previous.copy(archivedAt = null, updatedAt = now)
        audit.write(now, "RESTORED", "BANK_CREDIT", previous.code, previous.toAuditMap(), restored.toAuditMap())
    }

    // ------------------------------------------------------------------ Lookups & system audit

    suspend fun activeLookupValues(key: String): List<LookupValueEntity> = audit.getActiveLookups(key)

    suspend fun addLookupValue(key: String, value: String, sortOrder: Int? = null): LookupValueEntity =
        db.withTransaction {
            val listKey = requireText(key, "Lookup list")
            val cleaned = requireText(value, "Lookup value")
            val existing = audit.getLookups(listKey)
            val order = sortOrder ?: ((existing.maxOfOrNull { it.sortOrder } ?: -1) + 1)
            val entity = LookupValueEntity(listKey = listKey, value = cleaned, sortOrder = order)
            val id = audit.insertLookup(entity)
            if (id == -1L) throw ValidationException("'$cleaned' already exists in $listKey")
            entity.copy(id = id)
        }

    suspend fun setLookupActive(id: Long, active: Boolean) = db.withTransaction {
        if (audit.setLookupActive(id, active) == 0) throw NotFoundException("Lookup value not found")
    }

    suspend fun setLookupOrder(id: Long, order: Int) = db.withTransaction {
        if (audit.setLookupOrder(id, order) == 0) throw NotFoundException("Lookup value not found")
    }

    /** Append-only system/batch audit (backup, restore, import, clear). */
    suspend fun logSystemEvent(
        action: String,
        entityType: String,
        recordCode: String,
        newValues: Map<String, Any?>? = null,
        reason: String? = null,
    ) = db.withTransaction {
        val now = clock()
        audit.write(now, action, entityType, recordCode, null, newValues, reason)
    }

    /** Advance an ID sequence to at least [number] (used by import/restore). */
    suspend fun advanceSequence(prefix: String, number: Int) = db.withTransaction {
        if (number < 0) throw ValidationException("Sequence value cannot be negative")
        audit.ensureSequence(IdSequenceEntity(prefix, 0))
        audit.advanceSequence(prefix, number)
    }

    suspend fun sequenceSnapshot(): List<IdSequenceEntity> = audit.getAllSequences()

    /** Advance sequences to at least the highest numeric suffix of every code. */
    suspend fun syncSequencesToData() = db.withTransaction {
        val s = readAllSnapshot()
        suspend fun advance(prefix: String, codes: List<String>) {
            val regex = Regex("^${Regex.escape(prefix)}(\\d+)$")
            val max = codes.mapNotNull { regex.find(it)?.groupValues?.get(1)?.toIntOrNull() }.maxOrNull() ?: return
            audit.ensureSequence(IdSequenceEntity(prefix, 0))
            audit.advanceSequence(prefix, max)
        }
        advance("IPO", s.ipos.map { it.code })
        advance("ACC", s.accounts.map { it.code })
        advance("APP", s.applications.map { it.code })
        advance("TRF", s.fundTransfers.map { it.code })
        advance("ALC", s.fundAllocations.map { it.code })
        advance("RFD", s.refunds.map { it.code })
        advance("RET", s.returns.map { it.code })
        advance("ALT", s.allotments.map { it.code })
        advance("SAL", s.sales.map { it.code })
        advance("CRD", s.bankCredits.map { it.code })
    }
}
