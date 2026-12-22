package com.ipomanager.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ipomanager.app.domain.model.AccountStatus
import com.ipomanager.app.domain.model.AllotmentResult
import com.ipomanager.app.domain.model.ApplicationMethod
import com.ipomanager.app.domain.model.ApplicationStage
import com.ipomanager.app.domain.model.IpoStatus
import com.ipomanager.app.domain.model.IpoType
import com.ipomanager.app.domain.model.MandateStatus
import com.ipomanager.app.domain.model.OwnerType
import com.ipomanager.app.domain.model.ReturnStatus
import java.math.BigDecimal
import java.time.LocalDate

@Entity(
    tableName = "ipos",
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["name"]),
    ],
)
data class IpoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val name: String,
    @ColumnInfo(name = "company_name") val companyName: String,
    @ColumnInfo(name = "ipo_type") val ipoType: IpoType,
    @ColumnInfo(name = "open_date") val openDate: LocalDate?,
    @ColumnInfo(name = "close_date") val closeDate: LocalDate?,
    @ColumnInfo(name = "allotment_date") val allotmentDate: LocalDate?,
    @ColumnInfo(name = "listing_date") val listingDate: LocalDate?,
    @ColumnInfo(name = "price_min") val priceMin: BigDecimal?,
    @ColumnInfo(name = "price_max") val priceMax: BigDecimal,
    @ColumnInfo(name = "final_issue_price") val finalIssuePrice: BigDecimal?,
    @ColumnInfo(name = "lot_size") val lotSize: Int,
    @ColumnInfo(name = "max_investment") val maxInvestment: BigDecimal?,
    @ColumnInfo(name = "listing_price") val listingPrice: BigDecimal?,
    @ColumnInfo(name = "current_market_price") val currentMarketPrice: BigDecimal?,
    @ColumnInfo(name = "status_override") val statusOverride: IpoStatus?,
    val remarks: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)

@Entity(
    tableName = "accounts",
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["owner_type"]),
        Index(value = ["holder_name"]),
        Index(value = ["nickname"]),
    ],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "holder_name") val holderName: String,
    @ColumnInfo(name = "owner_type") val ownerType: OwnerType,
    @ColumnInfo(name = "bank_name") val bankName: String,
    val nickname: String,
    @ColumnInfo(name = "demat_id_masked") val dematIdMasked: String,
    @ColumnInfo(name = "upi_id") val upiId: String,
    @ColumnInfo(name = "application_platform") val applicationPlatform: String,
    val status: AccountStatus,
    val remarks: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)

@Entity(
    tableName = "applications",
    foreignKeys = [
        ForeignKey(
            entity = IpoEntity::class,
            parentColumns = ["id"],
            childColumns = ["ipo_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["ipo_id"]),
        Index(value = ["account_id"]),
        Index(value = ["application_date"]),
        Index(value = ["application_number"]),
        Index(value = ["application_method"]),
        Index(value = ["application_stage"]),
    ],
)
data class ApplicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "ipo_id") val ipoId: Long,
    @ColumnInfo(name = "application_date") val applicationDate: LocalDate,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "application_method") val applicationMethod: ApplicationMethod,
    @ColumnInfo(name = "applied_through") val appliedThrough: String,
    @ColumnInfo(name = "application_number") val applicationNumber: String?,
    @ColumnInfo(name = "upi_payment_ref") val upiPaymentRef: String?,
    val category: String,
    val lots: Int,
    @ColumnInfo(name = "price_override") val priceOverride: BigDecimal?,
    @ColumnInfo(name = "application_stage") val applicationStage: ApplicationStage,
    @ColumnInfo(name = "mandate_status") val mandateStatus: MandateStatus,
    val remarks: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)

@Entity(
    tableName = "fund_transfers",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["sender_account_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["transaction_date"]),
        Index(value = ["sender_account_id"]),
        Index(value = ["utr_reference"]),
    ],
)
data class FundTransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "transaction_date") val transactionDate: LocalDate,
    @ColumnInfo(name = "transaction_time") val transactionTime: String,
    val amount: BigDecimal,
    @ColumnInfo(name = "transfer_mode") val transferMode: String,
    @ColumnInfo(name = "sender_account_id") val senderAccountId: Long,
    val receiver: String,
    @ColumnInfo(name = "utr_reference") val utrReference: String?,
    val purpose: String,
    val remarks: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)

@Entity(
    tableName = "fund_allocations",
    foreignKeys = [
        ForeignKey(
            entity = FundTransferEntity::class,
            parentColumns = ["id"],
            childColumns = ["transfer_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
        ForeignKey(
            entity = ApplicationEntity::class,
            parentColumns = ["id"],
            childColumns = ["application_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["transfer_id"]),
        Index(value = ["application_id"]),
        Index(value = ["utilization_date"]),
    ],
)
data class FundAllocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "transfer_id") val transferId: Long?,
    @ColumnInfo(name = "application_id") val applicationId: Long,
    @ColumnInfo(name = "amount_used") val amountUsed: BigDecimal,
    @ColumnInfo(name = "utilization_date") val utilizationDate: LocalDate,
    val remarks: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)

@Entity(
    tableName = "refunds",
    foreignKeys = [
        ForeignKey(
            entity = ApplicationEntity::class,
            parentColumns = ["id"],
            childColumns = ["application_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["released_to_account_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["application_id"]),
        Index(value = ["refund_date"]),
        Index(value = ["released_to_account_id"]),
    ],
)
data class RefundEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "application_id") val applicationId: Long,
    @ColumnInfo(name = "refund_date") val refundDate: LocalDate,
    @ColumnInfo(name = "amount_released") val amountReleased: BigDecimal,
    @ColumnInfo(name = "released_to_account_id") val releasedToAccountId: Long,
    val reference: String?,
    val remarks: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)

@Entity(
    tableName = "returns",
    foreignKeys = [
        ForeignKey(
            entity = FundTransferEntity::class,
            parentColumns = ["id"],
            childColumns = ["transfer_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["received_in_account_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["request_date"]),
        Index(value = ["status"]),
        Index(value = ["transfer_id"]),
        Index(value = ["received_in_account_id"]),
    ],
)
data class ReturnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "request_date") val requestDate: LocalDate,
    val amount: BigDecimal,
    val status: ReturnStatus,
    @ColumnInfo(name = "received_date") val receivedDate: LocalDate?,
    @ColumnInfo(name = "transfer_id") val transferId: Long?,
    @ColumnInfo(name = "received_in_account_id") val receivedInAccountId: Long?,
    @ColumnInfo(name = "utr_reference") val utrReference: String?,
    val remarks: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)

@Entity(
    tableName = "allotments",
    foreignKeys = [
        ForeignKey(
            entity = ApplicationEntity::class,
            parentColumns = ["id"],
            childColumns = ["application_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["application_id"], unique = true),
    ],
)
data class AllotmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "application_id") val applicationId: Long,
    @ColumnInfo(name = "allotment_date") val allotmentDate: LocalDate,
    val result: AllotmentResult,
    @ColumnInfo(name = "shares_allotted") val sharesAllotted: Int,
    @ColumnInfo(name = "allotment_price_override") val allotmentPriceOverride: BigDecimal?,
    @ColumnInfo(name = "debit_override") val debitOverride: BigDecimal?,
    val remarks: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "sales",
    foreignKeys = [
        ForeignKey(
            entity = ApplicationEntity::class,
            parentColumns = ["id"],
            childColumns = ["application_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["application_id"]),
        Index(value = ["sale_date"]),
    ],
)
data class SaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "application_id") val applicationId: Long,
    @ColumnInfo(name = "sale_date") val saleDate: LocalDate,
    @ColumnInfo(name = "shares_sold") val sharesSold: Int,
    @ColumnInfo(name = "selling_price") val sellingPrice: BigDecimal,
    val charges: BigDecimal,
    val remarks: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)

@Entity(
    tableName = "bank_credits",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["sale_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["sale_id"]),
        Index(value = ["account_id"]),
        Index(value = ["credit_date"]),
    ],
)
data class BankCreditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    @ColumnInfo(name = "sale_id") val saleId: Long,
    @ColumnInfo(name = "credit_date") val creditDate: LocalDate,
    @ColumnInfo(name = "amount_credited") val amountCredited: BigDecimal,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "utr_reference") val utrReference: String?,
    val remarks: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)

@Entity(
    tableName = "audit_logs",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["entity_type", "record_code"]),
    ],
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val action: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "record_code") val recordCode: String,
    @ColumnInfo(name = "previous_values") val previousValues: String?,
    @ColumnInfo(name = "new_values") val newValues: String?,
    val reason: String?,
)

@Entity(tableName = "id_sequences")
data class IdSequenceEntity(
    @PrimaryKey val prefix: String,
    @ColumnInfo(name = "last_number") val lastNumber: Int,
)

@Entity(
    tableName = "lookup_values",
    indices = [Index(value = ["list_key", "value"], unique = true)],
)
data class LookupValueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "list_key") val listKey: String,
    val value: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
)
