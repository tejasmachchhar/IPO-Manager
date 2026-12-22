package com.ipomanager.app.domain.model

import java.math.BigDecimal
import java.time.LocalDate

enum class IpoType { MAINBOARD, SME }

enum class OwnerType { SELF, FRIEND, OTHER }

enum class AccountStatus { ACTIVE, INACTIVE }

enum class ApplicationMethod { SELF, FRIEND }

enum class ApplicationStage {
    DRAFT,
    SUBMITTED,
    PAYMENT_PENDING,
    MANDATE_APPROVED,
    APPLICATION_CONFIRMED,
    REJECTED,
}

enum class MandateStatus { PENDING, APPROVED, REJECTED, NOT_REQUIRED }

enum class IpoStatus {
    UPCOMING,
    OPEN,
    CLOSED,
    ALLOTMENT_PENDING,
    ALLOTTED,
    NOT_ALLOTTED,
    LISTED,
    COMPLETED,
}

enum class ReturnStatus { REQUESTED, RECEIVED, CANCELLED }

enum class AllotmentResult { ALLOTTED, NOT_ALLOTTED }

enum class ApplicationStatus {
    DRAFT,
    SUBMITTED,
    PAYMENT_PENDING,
    MANDATE_APPROVED,
    APPLICATION_CONFIRMED,
    REJECTED,
    ALLOTMENT_PENDING,
    ALLOTTED,
    NOT_ALLOTTED,
    REFUND_PENDING,
    REFUND_RECEIVED,
    COMPLETED,
}

enum class CreditStatus { PENDING, PART_RECEIVED, RECEIVED, MISMATCH }

enum class TransferStatus { PENDING, RECONCILED, MISMATCH }

data class Ipo(
    val id: Long = 0,
    val code: String,
    val name: String,
    val companyName: String = "",
    val ipoType: IpoType,
    val openDate: LocalDate? = null,
    val closeDate: LocalDate? = null,
    val allotmentDate: LocalDate? = null,
    val listingDate: LocalDate? = null,
    val priceMin: BigDecimal? = null,
    val priceMax: BigDecimal,
    val finalIssuePrice: BigDecimal? = null,
    val lotSize: Int,
    val maxInvestment: BigDecimal? = null,
    val listingPrice: BigDecimal? = null,
    val currentMarketPrice: BigDecimal? = null,
    val statusOverride: IpoStatus? = null,
    val remarks: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val archivedAt: Long? = null,
)

data class Account(
    val id: Long = 0,
    val code: String,
    val holderName: String,
    val ownerType: OwnerType,
    val bankName: String = "",
    val nickname: String,
    val dematIdMasked: String = "",
    val upiId: String = "",
    val applicationPlatform: String = "",
    val status: AccountStatus = AccountStatus.ACTIVE,
    val remarks: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val archivedAt: Long? = null,
)

data class Application(
    val id: Long = 0,
    val code: String,
    val ipoId: Long,
    val applicationDate: LocalDate,
    val accountId: Long,
    val applicationMethod: ApplicationMethod,
    val appliedThrough: String = "",
    val applicationNumber: String? = null,
    val upiPaymentRef: String? = null,
    val category: String = "",
    val lots: Int,
    val priceOverride: BigDecimal? = null,
    val applicationStage: ApplicationStage = ApplicationStage.DRAFT,
    val mandateStatus: MandateStatus = MandateStatus.PENDING,
    val remarks: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val archivedAt: Long? = null,
)

data class FundTransfer(
    val id: Long = 0,
    val code: String,
    val transactionDate: LocalDate,
    val transactionTime: String = "",
    val amount: BigDecimal,
    val transferMode: String = "",
    val senderAccountId: Long,
    val receiver: String,
    val utrReference: String? = null,
    val purpose: String = "",
    val remarks: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val archivedAt: Long? = null,
)

data class FundAllocation(
    val id: Long = 0,
    val code: String,
    val transferId: Long? = null,
    val applicationId: Long,
    val amountUsed: BigDecimal,
    val utilizationDate: LocalDate,
    val remarks: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val archivedAt: Long? = null,
)

data class Refund(
    val id: Long = 0,
    val code: String,
    val applicationId: Long,
    val refundDate: LocalDate,
    val amountReleased: BigDecimal,
    val releasedToAccountId: Long,
    val reference: String? = null,
    val remarks: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val archivedAt: Long? = null,
)

data class ReturnRecord(
    val id: Long = 0,
    val code: String,
    val requestDate: LocalDate,
    val amount: BigDecimal,
    val status: ReturnStatus,
    val receivedDate: LocalDate? = null,
    val transferId: Long? = null,
    val receivedInAccountId: Long? = null,
    val utrReference: String? = null,
    val remarks: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val archivedAt: Long? = null,
)

data class Allotment(
    val id: Long = 0,
    val code: String,
    val applicationId: Long,
    val allotmentDate: LocalDate,
    val result: AllotmentResult,
    val sharesAllotted: Int = 0,
    val allotmentPriceOverride: BigDecimal? = null,
    val debitOverride: BigDecimal? = null,
    val remarks: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

data class Sale(
    val id: Long = 0,
    val code: String,
    val applicationId: Long,
    val saleDate: LocalDate,
    val sharesSold: Int,
    val sellingPrice: BigDecimal,
    val charges: BigDecimal = BigDecimal.ZERO,
    val remarks: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val archivedAt: Long? = null,
)

data class BankCredit(
    val id: Long = 0,
    val code: String,
    val saleId: Long,
    val creditDate: LocalDate,
    val amountCredited: BigDecimal,
    val accountId: Long,
    val utrReference: String? = null,
    val remarks: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val archivedAt: Long? = null,
)

/**
 * Whole-ledger snapshot of active (non-archived) facts. The financial engine
 * is a pure function of this snapshot and a supplied "today" date.
 */
data class LedgerSnapshot(
    val ipos: List<Ipo> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val applications: List<Application> = emptyList(),
    val fundTransfers: List<FundTransfer> = emptyList(),
    val fundAllocations: List<FundAllocation> = emptyList(),
    val refunds: List<Refund> = emptyList(),
    val returns: List<ReturnRecord> = emptyList(),
    val allotments: List<Allotment> = emptyList(),
    val sales: List<Sale> = emptyList(),
    val bankCredits: List<BankCredit> = emptyList(),
) {
    fun activeOnly(): LedgerSnapshot = copy(
        ipos = ipos.filter { it.archivedAt == null },
        accounts = accounts.filter { it.archivedAt == null },
        applications = applications.filter { it.archivedAt == null },
        fundTransfers = fundTransfers.filter { it.archivedAt == null },
        fundAllocations = fundAllocations.filter { it.archivedAt == null },
        refunds = refunds.filter { it.archivedAt == null },
        returns = returns.filter { it.archivedAt == null },
        allotments = allotments, // allotments have no archive flag
        sales = sales.filter { it.archivedAt == null },
        bankCredits = bankCredits.filter { it.archivedAt == null },
    )
}
