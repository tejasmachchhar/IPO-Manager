package com.ipomanager.app.data.csv

import androidx.room.withTransaction
import com.ipomanager.app.data.local.AccountEntity
import com.ipomanager.app.data.local.AllotmentEntity
import com.ipomanager.app.data.local.AppDatabase
import com.ipomanager.app.data.local.ApplicationEntity
import com.ipomanager.app.data.local.BankCreditEntity
import com.ipomanager.app.data.local.FundAllocationEntity
import com.ipomanager.app.data.local.FundTransferEntity
import com.ipomanager.app.data.local.IdSequenceEntity
import com.ipomanager.app.data.local.IpoEntity
import com.ipomanager.app.data.local.RefundEntity
import com.ipomanager.app.data.local.ReturnEntity
import com.ipomanager.app.data.local.SaleEntity
import com.ipomanager.app.data.repository.LedgerRepository
import com.ipomanager.app.data.repository.toAuditMap
import com.ipomanager.app.data.repository.toDomain
import com.ipomanager.app.data.repository.toEntity
import com.ipomanager.app.data.repository.write
import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import java.math.BigDecimal
import java.time.LocalDate

enum class ImportDataset(
    val label: String,
    val prefix: String?,
    val headers: List<String>,
) {
    IPO(
        "IPO", "IPO",
        listOf("code", "name", "company_name", "ipo_type", "open_date", "close_date", "allotment_date", "listing_date",
            "price_min", "price_max", "final_issue_price", "lot_size", "max_investment", "listing_price",
            "current_market_price", "status_override", "remarks"),
    ),
    ACCOUNT(
        "Account", "ACC",
        listOf("code", "holder_name", "owner_type", "bank_name", "nickname", "demat_id_masked", "upi_id",
            "application_platform", "status", "remarks"),
    ),
    APPLICATION(
        "Application", "APP",
        listOf("code", "ipo_code", "application_date", "account_code", "application_method", "applied_through",
            "application_number", "upi_payment_ref", "category", "lots", "price_override", "application_stage",
            "mandate_status", "remarks"),
    ),
    FUND_TRANSFER(
        "Fund Transfer", "TRF",
        listOf("code", "transaction_date", "transaction_time", "amount", "transfer_mode", "sender_account_code",
            "receiver", "utr_reference", "purpose", "remarks"),
    ),
    FUND_ALLOCATION(
        "Fund Allocation", "ALC",
        listOf("code", "transfer_code", "application_code", "amount_used", "utilization_date", "remarks"),
    ),
    REFUND(
        "Refund", "RFD",
        listOf("code", "application_code", "refund_date", "amount_released", "released_to_account_code", "reference", "remarks"),
    ),
    RETURN(
        "Return", "RET",
        listOf("code", "request_date", "amount", "status", "received_date", "transfer_code",
            "received_in_account_code", "utr_reference", "remarks"),
    ),
    ALLOTMENT(
        "Allotment", "ALT",
        listOf("code", "application_code", "allotment_date", "result", "shares_allotted",
            "allotment_price_override", "debit_override", "remarks"),
    ),
    SALE(
        "Sale", "SAL",
        listOf("code", "application_code", "sale_date", "shares_sold", "selling_price", "charges", "remarks"),
    ),
    BANK_CREDIT(
        "Bank Credit", "CRD",
        listOf("code", "sale_code", "credit_date", "amount_credited", "account_code", "utr_reference", "remarks"),
    ),
}

enum class ImportRowStatus { NEW, UPDATE, WARNING, DUPLICATE_SKIP, ERROR }

data class ImportRow(
    val line: Int,
    val code: String,
    val status: ImportRowStatus,
    val messages: List<String>,
    val record: Any?,
)

data class ImportPreview(
    val dataset: ImportDataset,
    val rows: List<ImportRow>,
) {
    val newCount: Int get() = rows.count { it.status == ImportRowStatus.NEW }
    val updateCount: Int get() = rows.count { it.status == ImportRowStatus.UPDATE }
    val warningCount: Int get() = rows.count { it.status == ImportRowStatus.WARNING }
    val skipCount: Int get() = rows.count { it.status == ImportRowStatus.DUPLICATE_SKIP }
    val errorCount: Int get() = rows.count { it.status == ImportRowStatus.ERROR }
}

data class ImportResult(
    val imported: Int,
    val skipped: Int,
    val failed: Int,
    val updateDuplicates: Boolean,
    val fileErrors: List<String> = emptyList(),
)

class ImportService(
    private val db: AppDatabase,
    private val repository: LedgerRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class ParseError(message: String) : Exception(message)

    private fun req(m: Map<String, String>, key: String): String {
        val v = m[key].orEmpty().trim()
        if (v.isEmpty()) throw ParseError("$key is required")
        return v
    }

    private fun opt(m: Map<String, String>, key: String): String? =
        m[key]?.trim()?.takeIf { it.isNotEmpty() }

    private fun int(m: Map<String, String>, key: String, required: Boolean = true): Int {
        val raw = if (required) req(m, key) else (opt(m, key) ?: return 0)
        return raw.toIntOrNull() ?: throw ParseError("$key must be a whole number")
    }

    private fun decimal(m: Map<String, String>, key: String, required: Boolean = true): BigDecimal? {
        val raw = if (required) req(m, key) else opt(m, key)
        if (raw == null) return null
        val value = raw.replace(",", "").toBigDecimalOrNull() ?: throw ParseError("$key must be a number")
        if (value.stripTrailingZeros().scale() > 2) throw ParseError("$key supports at most 2 decimals")
        return Money.round2(value)
    }

    private fun date(m: Map<String, String>, key: String, required: Boolean = true): LocalDate? {
        val raw = if (required) req(m, key) else opt(m, key)
        if (raw == null) return null
        return try {
            LocalDate.parse(raw)
        } catch (e: Exception) {
            throw ParseError("$key must be YYYY-MM-DD")
        }
    }

    private inline fun <reified E : Enum<E>> enum(m: Map<String, String>, key: String, default: E? = null): E {
        val raw = opt(m, key)
        if (raw == null) {
            if (default != null) return default
            throw ParseError("$key is required")
        }
        return enumValues<E>().firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: throw ParseError("$key has unknown value '$raw'")
    }

    private fun ipoMap(s: LedgerSnapshot): Map<String, Long> = s.ipos.associate { it.code to it.id }
    private fun accountMap(s: LedgerSnapshot): Map<String, Long> = s.accounts.associate { it.code to it.id }
    private fun appMap(s: LedgerSnapshot): Map<String, Long> = s.applications.associate { it.code to it.id }
    private fun transferMap(s: LedgerSnapshot): Map<String, Long> = s.fundTransfers.associate { it.code to it.id }
    private fun saleMap(s: LedgerSnapshot): Map<String, Long> = s.sales.associate { it.code to it.id }

    private fun ref(map: Map<String, Long>, code: String?, label: String): Long? {
        if (code == null) return null
        return map[code] ?: throw ParseError("Unknown $label code '$code'")
    }

    private fun parseRow(
        dataset: ImportDataset,
        m: Map<String, String>,
        snapshot: LedgerSnapshot,
    ): Any = when (dataset) {
        ImportDataset.IPO -> Ipo(
            code = opt(m, "code").orEmpty(),
            name = req(m, "name"),
            companyName = m["company_name"].orEmpty().trim(),
            ipoType = enum(m, "ipo_type"),
            openDate = date(m, "open_date", false),
            closeDate = date(m, "close_date", false),
            allotmentDate = date(m, "allotment_date", false),
            listingDate = date(m, "listing_date", false),
            priceMin = decimal(m, "price_min", false),
            priceMax = decimal(m, "price_max")!!,
            finalIssuePrice = decimal(m, "final_issue_price", false),
            lotSize = int(m, "lot_size"),
            maxInvestment = decimal(m, "max_investment", false),
            listingPrice = decimal(m, "listing_price", false),
            currentMarketPrice = decimal(m, "current_market_price", false),
            statusOverride = opt(m, "status_override")?.let { v ->
                IpoStatus.entries.firstOrNull { it.name.equals(v, true) }
                    ?: throw ParseError("status_override has unknown value '$v'")
            },
            remarks = m["remarks"].orEmpty().trim(),
        )
        ImportDataset.ACCOUNT -> Account(
            code = opt(m, "code").orEmpty(),
            holderName = req(m, "holder_name"),
            ownerType = enum(m, "owner_type"),
            bankName = m["bank_name"].orEmpty().trim(),
            nickname = req(m, "nickname"),
            dematIdMasked = m["demat_id_masked"].orEmpty().trim(),
            upiId = m["upi_id"].orEmpty().trim(),
            applicationPlatform = m["application_platform"].orEmpty().trim(),
            status = enum(m, "status", AccountStatus.ACTIVE),
            remarks = m["remarks"].orEmpty().trim(),
        )
        ImportDataset.APPLICATION -> {
            val ipoId = ref(ipoMap(snapshot), req(m, "ipo_code"), "IPO")
                ?: throw ParseError("Unknown IPO code")
            val accountId = ref(accountMap(snapshot), req(m, "account_code"), "account")
                ?: throw ParseError("Unknown account code")
            Application(
                code = opt(m, "code").orEmpty(),
                ipoId = ipoId,
                applicationDate = date(m, "application_date")!!,
                accountId = accountId,
                applicationMethod = enum(m, "application_method"),
                appliedThrough = m["applied_through"].orEmpty().trim(),
                applicationNumber = opt(m, "application_number"),
                upiPaymentRef = opt(m, "upi_payment_ref"),
                category = m["category"].orEmpty().trim(),
                lots = int(m, "lots"),
                priceOverride = decimal(m, "price_override", false),
                applicationStage = enum(m, "application_stage", ApplicationStage.DRAFT),
                mandateStatus = enum(m, "mandate_status", MandateStatus.PENDING),
                remarks = m["remarks"].orEmpty().trim(),
            )
        }
        ImportDataset.FUND_TRANSFER -> FundTransfer(
            code = opt(m, "code").orEmpty(),
            transactionDate = date(m, "transaction_date")!!,
            transactionTime = m["transaction_time"].orEmpty().trim(),
            amount = decimal(m, "amount")!!,
            transferMode = m["transfer_mode"].orEmpty().trim(),
            senderAccountId = ref(accountMap(snapshot), req(m, "sender_account_code"), "account")
                ?: throw ParseError("Unknown sender account code"),
            receiver = req(m, "receiver"),
            utrReference = opt(m, "utr_reference"),
            purpose = m["purpose"].orEmpty().trim(),
            remarks = m["remarks"].orEmpty().trim(),
        )
        ImportDataset.FUND_ALLOCATION -> FundAllocation(
            code = opt(m, "code").orEmpty(),
            transferId = ref(transferMap(snapshot), opt(m, "transfer_code"), "transfer"),
            applicationId = ref(appMap(snapshot), req(m, "application_code"), "application")
                ?: throw ParseError("Unknown application code"),
            amountUsed = decimal(m, "amount_used")!!,
            utilizationDate = date(m, "utilization_date")!!,
            remarks = m["remarks"].orEmpty().trim(),
        )
        ImportDataset.REFUND -> Refund(
            code = opt(m, "code").orEmpty(),
            applicationId = ref(appMap(snapshot), req(m, "application_code"), "application")
                ?: throw ParseError("Unknown application code"),
            refundDate = date(m, "refund_date")!!,
            amountReleased = decimal(m, "amount_released")!!,
            releasedToAccountId = ref(accountMap(snapshot), req(m, "released_to_account_code"), "account")
                ?: throw ParseError("Unknown account code"),
            reference = opt(m, "reference"),
            remarks = m["remarks"].orEmpty().trim(),
        )
        ImportDataset.RETURN -> {
            val status = enum<ReturnStatus>(m, "status")
            val received = date(m, "received_date", false)
            if (status == ReturnStatus.RECEIVED && received == null) {
                throw ParseError("received_date is required when status is RECEIVED")
            }
            ReturnRecord(
                code = opt(m, "code").orEmpty(),
                requestDate = date(m, "request_date")!!,
                amount = decimal(m, "amount")!!,
                status = status,
                receivedDate = received,
                transferId = ref(transferMap(snapshot), opt(m, "transfer_code"), "transfer"),
                receivedInAccountId = ref(accountMap(snapshot), opt(m, "received_in_account_code"), "account"),
                utrReference = opt(m, "utr_reference"),
                remarks = m["remarks"].orEmpty().trim(),
            )
        }
        ImportDataset.ALLOTMENT -> {
            val appId = ref(appMap(snapshot), req(m, "application_code"), "application")
                ?: throw ParseError("Unknown application code")
            val result = enum<AllotmentResult>(m, "result")
            val shares = int(m, "shares_allotted", required = result == AllotmentResult.ALLOTTED)
            if (result == AllotmentResult.ALLOTTED && shares <= 0) {
                throw ParseError("shares_allotted must be > 0 for ALLOTTED")
            }
            Allotment(
                code = opt(m, "code").orEmpty(),
                applicationId = appId,
                allotmentDate = date(m, "allotment_date")!!,
                result = result,
                sharesAllotted = if (result == AllotmentResult.NOT_ALLOTTED) 0 else shares,
                allotmentPriceOverride = decimal(m, "allotment_price_override", false),
                debitOverride = decimal(m, "debit_override", false),
                remarks = m["remarks"].orEmpty().trim(),
            )
        }
        ImportDataset.SALE -> Sale(
            code = opt(m, "code").orEmpty(),
            applicationId = ref(appMap(snapshot), req(m, "application_code"), "application")
                ?: throw ParseError("Unknown application code"),
            saleDate = date(m, "sale_date")!!,
            sharesSold = int(m, "shares_sold"),
            sellingPrice = decimal(m, "selling_price")!!,
            charges = decimal(m, "charges", false) ?: Money.ZERO,
            remarks = m["remarks"].orEmpty().trim(),
        )
        ImportDataset.BANK_CREDIT -> BankCredit(
            code = opt(m, "code").orEmpty(),
            saleId = ref(saleMap(snapshot), req(m, "sale_code"), "sale")
                ?: throw ParseError("Unknown sale code"),
            creditDate = date(m, "credit_date")!!,
            amountCredited = decimal(m, "amount_credited")!!,
            accountId = ref(accountMap(snapshot), req(m, "account_code"), "account")
                ?: throw ParseError("Unknown account code"),
            utrReference = opt(m, "utr_reference"),
            remarks = m["remarks"].orEmpty().trim(),
        )
    }

    private fun codeOf(record: Any): String = when (record) {
        is Ipo -> record.code
        is Account -> record.code
        is Application -> record.code
        is FundTransfer -> record.code
        is FundAllocation -> record.code
        is Refund -> record.code
        is ReturnRecord -> record.code
        is Allotment -> record.code
        is Sale -> record.code
        is BankCredit -> record.code
        else -> ""
    }

    private fun existingCodes(snapshot: LedgerSnapshot, dataset: ImportDataset): Set<String> = when (dataset) {
        ImportDataset.IPO -> snapshot.ipos.map { it.code }
        ImportDataset.ACCOUNT -> snapshot.accounts.map { it.code }
        ImportDataset.APPLICATION -> snapshot.applications.map { it.code }
        ImportDataset.FUND_TRANSFER -> snapshot.fundTransfers.map { it.code }
        ImportDataset.FUND_ALLOCATION -> snapshot.fundAllocations.map { it.code }
        ImportDataset.REFUND -> snapshot.refunds.map { it.code }
        ImportDataset.RETURN -> snapshot.returns.map { it.code }
        ImportDataset.ALLOTMENT -> snapshot.allotments.map { it.code }
        ImportDataset.SALE -> snapshot.sales.map { it.code }
        ImportDataset.BANK_CREDIT -> snapshot.bankCredits.map { it.code }
    }.toSet()

    suspend fun preview(
        dataset: ImportDataset,
        csvText: String,
        updateDuplicates: Boolean,
    ): ImportPreview {
        val snapshot = repository.readAllSnapshot()
        val parsed = Csv.parse(csvText)
        if (parsed.isEmpty()) {
            return ImportPreview(dataset, listOf(ImportRow(0, "", ImportRowStatus.ERROR, listOf("File is empty"), null)))
        }
        val header = parsed.first().map { it.trim().lowercase() }
        val missing = dataset.headers.filter { it !in header }
        if (missing.isNotEmpty()) {
            return ImportPreview(
                dataset,
                listOf(ImportRow(1, "", ImportRowStatus.ERROR, listOf("Missing column(s): ${missing.joinToString()}"), null)),
            )
        }
        val existing = existingCodes(snapshot, dataset)
        val seenCodes = mutableSetOf<String>()
        val batch = ImportBatchState()
        val rows = mutableListOf<ImportRow>()
        for ((index, raw) in parsed.drop(1).withIndex()) {
            val line = index + 2
            val map = Csv.headerMap(header, raw)
            val declaredCode = map["code"].orEmpty().trim()
            try {
                val record = parseRow(dataset, map, snapshot)
                val code = codeOf(record)
                if (code.isNotEmpty() && !seenCodes.add(code)) {
                    rows += ImportRow(line, code, ImportRowStatus.ERROR, listOf("Duplicate code within file"), null)
                    continue
                }
                val baseStatus = when {
                    code.isEmpty() -> ImportRowStatus.NEW
                    code in existing -> if (updateDuplicates) ImportRowStatus.UPDATE else ImportRowStatus.DUPLICATE_SKIP
                    else -> ImportRowStatus.NEW
                }
                if (baseStatus == ImportRowStatus.DUPLICATE_SKIP) {
                    rows += ImportRow(
                        line, code, baseStatus, listOf("Duplicate code - will be skipped"), null,
                    )
                    continue
                }
                val previous = ImportRowValidator.existingRecord(dataset, snapshot, code)
                val findings = ImportRowValidator.validate(dataset, record, snapshot, batch, previous)
                val errors = findings.filter { it.severity == ImportFindingSeverity.ERROR }.map { it.message }
                if (errors.isNotEmpty()) {
                    rows += ImportRow(line, code, ImportRowStatus.ERROR, errors, null)
                    continue
                }
                val warnings = findings.filter { it.severity == ImportFindingSeverity.WARNING }.map { it.message }
                val status = if (warnings.isNotEmpty()) ImportRowStatus.WARNING else baseStatus
                val messages = when {
                    warnings.isNotEmpty() -> warnings
                    baseStatus == ImportRowStatus.UPDATE -> listOf("Existing code will be updated")
                    else -> emptyList()
                }
                batch.recordAccepted(dataset, record, previous)
                rows += ImportRow(line, code, status, messages, record)
            } catch (e: ParseError) {
                rows += ImportRow(line, declaredCode, ImportRowStatus.ERROR, listOf(e.message.orEmpty()), null)
            } catch (e: Exception) {
                rows += ImportRow(line, declaredCode, ImportRowStatus.ERROR, listOf(e.message ?: "Invalid row"), null)
            }
        }
        return ImportPreview(dataset, rows)
    }

    private suspend fun nextCode(prefix: String): String {
        val audit = db.auditDao()
        audit.ensureSequence(IdSequenceEntity(prefix, 0))
        audit.incrementSequence(prefix)
        val n = audit.getSequence(prefix) ?: 0
        return prefix + n.toString().padStart(4, '0')
    }

    private suspend fun advanceFor(prefix: String?, code: String) {
        if (prefix == null) return
        val match = Regex("^${Regex.escape(prefix)}(\\d+)$").find(code) ?: return
        val number = match.groupValues[1].toIntOrNull() ?: return
        val audit = db.auditDao()
        audit.ensureSequence(IdSequenceEntity(prefix, 0))
        audit.advanceSequence(prefix, number)
    }

    suspend fun apply(
        preview: ImportPreview,
        updateDuplicates: Boolean,
        onValidated: (suspend () -> Unit)? = null,
    ): ImportResult {
        val dataset = preview.dataset
        val snapshot = repository.readAllSnapshot()
        val existingByCode = when (dataset) {
            ImportDataset.IPO -> snapshot.ipos.associateBy { it.code }
            ImportDataset.ACCOUNT -> snapshot.accounts.associateBy { it.code }
            ImportDataset.APPLICATION -> snapshot.applications.associateBy { it.code }
            ImportDataset.FUND_TRANSFER -> snapshot.fundTransfers.associateBy { it.code }
            ImportDataset.FUND_ALLOCATION -> snapshot.fundAllocations.associateBy { it.code }
            ImportDataset.REFUND -> snapshot.refunds.associateBy { it.code }
            ImportDataset.RETURN -> snapshot.returns.associateBy { it.code }
            ImportDataset.ALLOTMENT -> snapshot.allotments.associateBy { it.code }
            ImportDataset.SALE -> snapshot.sales.associateBy { it.code }
            ImportDataset.BANK_CREDIT -> snapshot.bankCredits.associateBy { it.code }
        }
        var imported = 0
        var skipped = 0
        var failed = 0
        db.withTransaction {
            val now = clock()
            val audit = db.auditDao()
            for (row in preview.rows) {
                if (row.status == ImportRowStatus.ERROR) {
                    failed++
                    continue
                }
                if (row.status == ImportRowStatus.DUPLICATE_SKIP) {
                    skipped++
                    continue
                }
                val record = row.record
                if (record == null) {
                    failed++
                    continue
                }
                try {
                    val existing = if (existingByCode[row.code] != null) row.code else null
                    if (existing != null && !updateDuplicates) {
                        skipped++
                        continue
                    }
                    applyRow(dataset, record, existing, now, audit)
                    imported++
                } catch (e: Exception) {
                    // The surrounding transaction is rolled back by the caller on failure.
                    throw e
                }
            }
            audit.write(
                now, "IMPORT", "CSV_IMPORT", "${dataset.label}:${now}",
                null,
                mapOf(
                    "dataset" to dataset.name,
                    "rows" to preview.rows.size,
                    "imported" to imported,
                    "skipped" to skipped,
                    "failed" to failed,
                    "update_duplicates" to updateDuplicates,
                    "warning_rows" to preview.rows.count { it.status == ImportRowStatus.WARNING },
                ),
                "CSV import ${dataset.label}",
            )
        }
        return ImportResult(imported, skipped, failed, updateDuplicates)
    }

    private suspend fun applyRow(
        dataset: ImportDataset,
        record: Any,
        existingCode: String?,
        now: Long,
        audit: com.ipomanager.app.data.local.AuditDao,
    ) {
        val master = db.masterDao()
        val fund = db.fundDao()
        val trade = db.tradeDao()
        when (dataset) {
            ImportDataset.IPO -> {
                val r = record as Ipo
                val old = existingCode?.let { master.getIpoByCode(it) }?.toDomain()
                val code = old?.code ?: r.code.ifBlank { nextCode("IPO") }
                val saved = r.copy(
                    id = old?.id ?: 0, code = code,
                    createdAt = old?.createdAt ?: now, updatedAt = now,
                    archivedAt = old?.archivedAt,
                )
                val id = if (old == null) master.insertIpo(saved.toEntity()) else {
                    master.updateIpo(saved.toEntity()); saved.id
                }
                advanceFor("IPO", code)
                audit.write(now, if (old == null) "CREATED" else "UPDATED", "IPO", code, old?.toAuditMap(), saved.copy(id = id).toAuditMap())
            }
            ImportDataset.ACCOUNT -> {
                val r = record as Account
                val old = existingCode?.let { master.getAccountByCode(it) }?.toDomain()
                val code = old?.code ?: r.code.ifBlank { nextCode("ACC") }
                val saved = r.copy(
                    id = old?.id ?: 0, code = code,
                    createdAt = old?.createdAt ?: now, updatedAt = now, archivedAt = old?.archivedAt,
                )
                val id = if (old == null) master.insertAccount(saved.toEntity()) else {
                    master.updateAccount(saved.toEntity()); saved.id
                }
                advanceFor("ACC", code)
                audit.write(now, if (old == null) "CREATED" else "UPDATED", "ACCOUNT", code, old?.toAuditMap(), saved.copy(id = id).toAuditMap())
            }
            ImportDataset.APPLICATION -> {
                val r = record as Application
                val old = existingCode?.let { master.getApplicationByCode(it) }?.toDomain()
                val code = old?.code ?: r.code.ifBlank { nextCode("APP") }
                val saved = r.copy(
                    id = old?.id ?: 0, code = code,
                    createdAt = old?.createdAt ?: now, updatedAt = now, archivedAt = old?.archivedAt,
                )
                val id = if (old == null) master.insertApplication(saved.toEntity()) else {
                    master.updateApplication(saved.toEntity()); saved.id
                }
                advanceFor("APP", code)
                audit.write(now, if (old == null) "CREATED" else "UPDATED", "APPLICATION", code, old?.toAuditMap(), saved.copy(id = id).toAuditMap())
            }
            ImportDataset.FUND_TRANSFER -> {
                val r = record as FundTransfer
                val old = existingCode?.let { fund.getTransferByCode(it) }?.toDomain()
                val code = old?.code ?: r.code.ifBlank { nextCode("TRF") }
                val saved = r.copy(
                    id = old?.id ?: 0, code = code,
                    createdAt = old?.createdAt ?: now, updatedAt = now, archivedAt = old?.archivedAt,
                )
                val id = if (old == null) fund.insertTransfer(saved.toEntity()) else {
                    fund.updateTransfer(saved.toEntity()); saved.id
                }
                advanceFor("TRF", code)
                audit.write(now, if (old == null) "CREATED" else "UPDATED", "FUND_TRANSFER", code, old?.toAuditMap(), saved.copy(id = id).toAuditMap())
            }
            ImportDataset.FUND_ALLOCATION -> {
                val r = record as FundAllocation
                val old = existingCode?.let { fund.getAllocationByCode(it) }?.toDomain()
                val code = old?.code ?: r.code.ifBlank { nextCode("ALC") }
                val saved = r.copy(
                    id = old?.id ?: 0, code = code,
                    createdAt = old?.createdAt ?: now, updatedAt = now, archivedAt = old?.archivedAt,
                )
                val id = if (old == null) fund.insertAllocation(saved.toEntity()) else {
                    fund.updateAllocation(saved.toEntity()); saved.id
                }
                advanceFor("ALC", code)
                audit.write(now, if (old == null) "CREATED" else "UPDATED", "FUND_ALLOCATION", code, old?.toAuditMap(), saved.copy(id = id).toAuditMap())
            }
            ImportDataset.REFUND -> {
                val r = record as Refund
                val old = existingCode?.let { fund.getRefundByCode(it) }?.toDomain()
                val code = old?.code ?: r.code.ifBlank { nextCode("RFD") }
                val saved = r.copy(
                    id = old?.id ?: 0, code = code,
                    createdAt = old?.createdAt ?: now, updatedAt = now, archivedAt = old?.archivedAt,
                )
                val id = if (old == null) fund.insertRefund(saved.toEntity()) else {
                    fund.updateRefund(saved.toEntity()); saved.id
                }
                advanceFor("RFD", code)
                audit.write(now, if (old == null) "CREATED" else "UPDATED", "REFUND", code, old?.toAuditMap(), saved.copy(id = id).toAuditMap())
            }
            ImportDataset.RETURN -> {
                val r = record as ReturnRecord
                val old = existingCode?.let { fund.getReturnByCode(it) }?.toDomain()
                val code = old?.code ?: r.code.ifBlank { nextCode("RET") }
                val saved = r.copy(
                    id = old?.id ?: 0, code = code,
                    createdAt = old?.createdAt ?: now, updatedAt = now, archivedAt = old?.archivedAt,
                )
                val id = if (old == null) fund.insertReturn(saved.toEntity()) else {
                    fund.updateReturn(saved.toEntity()); saved.id
                }
                advanceFor("RET", code)
                audit.write(now, if (old == null) "CREATED" else "UPDATED", "RETURN", code, old?.toAuditMap(), saved.copy(id = id).toAuditMap())
            }
            ImportDataset.ALLOTMENT -> {
                val r = record as Allotment
                val old = existingCode?.let { trade.getAllotmentByCode(it) }?.toDomain()
                val code = old?.code ?: r.code.ifBlank { nextCode("ALT") }
                val saved = r.copy(
                    id = old?.id ?: 0, code = code,
                    createdAt = old?.createdAt ?: now, updatedAt = now,
                )
                val id = if (old == null) trade.insertAllotment(saved.toEntity()) else {
                    trade.updateAllotment(saved.toEntity()); saved.id
                }
                advanceFor("ALT", code)
                audit.write(now, if (old == null) "CREATED" else "UPDATED", "ALLOTMENT", code, old?.toAuditMap(), saved.copy(id = id).toAuditMap())
            }
            ImportDataset.SALE -> {
                val r = record as Sale
                val old = existingCode?.let { trade.getSaleByCode(it) }?.toDomain()
                val code = old?.code ?: r.code.ifBlank { nextCode("SAL") }
                val saved = r.copy(
                    id = old?.id ?: 0, code = code,
                    createdAt = old?.createdAt ?: now, updatedAt = now, archivedAt = old?.archivedAt,
                )
                val id = if (old == null) trade.insertSale(saved.toEntity()) else {
                    trade.updateSale(saved.toEntity()); saved.id
                }
                advanceFor("SAL", code)
                audit.write(now, if (old == null) "CREATED" else "UPDATED", "SALE", code, old?.toAuditMap(), saved.copy(id = id).toAuditMap())
            }
            ImportDataset.BANK_CREDIT -> {
                val r = record as BankCredit
                val old = existingCode?.let { trade.getCreditByCode(it) }?.toDomain()
                val code = old?.code ?: r.code.ifBlank { nextCode("CRD") }
                val saved = r.copy(
                    id = old?.id ?: 0, code = code,
                    createdAt = old?.createdAt ?: now, updatedAt = now, archivedAt = old?.archivedAt,
                )
                val id = if (old == null) trade.insertCredit(saved.toEntity()) else {
                    trade.updateCredit(saved.toEntity()); saved.id
                }
                advanceFor("CRD", code)
                audit.write(now, if (old == null) "CREATED" else "UPDATED", "BANK_CREDIT", code, old?.toAuditMap(), saved.copy(id = id).toAuditMap())
            }
        }
    }

    /** Serialise all rows of a dataset (including archived) to CSV. */
    suspend fun exportCsv(dataset: ImportDataset): String {
        val s = repository.readAllSnapshot()
        val master = db.masterDao()
        val rows: List<List<String?>> = when (dataset) {
            ImportDataset.IPO -> s.ipos.map {
                listOf(it.code, it.name, it.companyName, it.ipoType.name, it.openDate?.toString(), it.closeDate?.toString(),
                    it.allotmentDate?.toString(), it.listingDate?.toString(), it.priceMin?.toPlainString(),
                    it.priceMax.toPlainString(), it.finalIssuePrice?.toPlainString(), it.lotSize.toString(),
                    it.maxInvestment?.toPlainString(), it.listingPrice?.toPlainString(),
                    it.currentMarketPrice?.toPlainString(), it.statusOverride?.name, it.remarks)
            }
            ImportDataset.ACCOUNT -> s.accounts.map {
                listOf(it.code, it.holderName, it.ownerType.name, it.bankName, it.nickname, it.dematIdMasked,
                    it.upiId, it.applicationPlatform, it.status.name, it.remarks)
            }
            ImportDataset.APPLICATION -> s.applications.map { a ->
                listOf(a.code, s.ipos.firstOrNull { it.id == a.ipoId }?.code, a.applicationDate.toString(),
                    s.accounts.firstOrNull { it.id == a.accountId }?.code, a.applicationMethod.name,
                    a.appliedThrough, a.applicationNumber, a.upiPaymentRef, a.category, a.lots.toString(),
                    a.priceOverride?.toPlainString(), a.applicationStage.name, a.mandateStatus.name, a.remarks)
            }
            ImportDataset.FUND_TRANSFER -> s.fundTransfers.map { t ->
                listOf(t.code, t.transactionDate.toString(), t.transactionTime, t.amount.toPlainString(),
                    t.transferMode, s.accounts.firstOrNull { it.id == t.senderAccountId }?.code,
                    t.receiver, t.utrReference, t.purpose, t.remarks)
            }
            ImportDataset.FUND_ALLOCATION -> s.fundAllocations.map { a ->
                listOf(a.code, s.fundTransfers.firstOrNull { it.id == a.transferId }?.code,
                    s.applications.firstOrNull { it.id == a.applicationId }?.code,
                    a.amountUsed.toPlainString(), a.utilizationDate.toString(), a.remarks)
            }
            ImportDataset.REFUND -> s.refunds.map { r ->
                listOf(r.code, s.applications.firstOrNull { it.id == r.applicationId }?.code,
                    r.refundDate.toString(), r.amountReleased.toPlainString(),
                    s.accounts.firstOrNull { it.id == r.releasedToAccountId }?.code, r.reference, r.remarks)
            }
            ImportDataset.RETURN -> s.returns.map { r ->
                listOf(r.code, r.requestDate.toString(), r.amount.toPlainString(), r.status.name,
                    r.receivedDate?.toString(), s.fundTransfers.firstOrNull { it.id == r.transferId }?.code,
                    s.accounts.firstOrNull { it.id == r.receivedInAccountId }?.code, r.utrReference, r.remarks)
            }
            ImportDataset.ALLOTMENT -> s.allotments.map { a ->
                listOf(a.code, s.applications.firstOrNull { it.id == a.applicationId }?.code,
                    a.allotmentDate.toString(), a.result.name, a.sharesAllotted.toString(),
                    a.allotmentPriceOverride?.toPlainString(), a.debitOverride?.toPlainString(), a.remarks)
            }
            ImportDataset.SALE -> s.sales.map { a ->
                listOf(a.code, s.applications.firstOrNull { it.id == a.applicationId }?.code,
                    a.saleDate.toString(), a.sharesSold.toString(), a.sellingPrice.toPlainString(),
                    a.charges.toPlainString(), a.remarks)
            }
            ImportDataset.BANK_CREDIT -> s.bankCredits.map { c ->
                listOf(c.code, s.sales.firstOrNull { it.id == c.saleId }?.code, c.creditDate.toString(),
                    c.amountCredited.toPlainString(), s.accounts.firstOrNull { it.id == c.accountId }?.code,
                    c.utrReference, c.remarks)
            }
        }
        return Csv.serialize(dataset.headers, rows)
    }
}
