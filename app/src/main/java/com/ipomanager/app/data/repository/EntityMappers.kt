package com.ipomanager.app.data.repository

import com.ipomanager.app.data.local.*
import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import java.math.BigDecimal
import java.time.LocalDate

internal fun money(value: BigDecimal): BigDecimal = Money.round2(value)

// ---- Domain -> Entity ----
internal fun Ipo.toEntity() = IpoEntity(
    id = id, code = code, name = name, companyName = companyName, ipoType = ipoType,
    openDate = openDate, closeDate = closeDate, allotmentDate = allotmentDate,
    listingDate = listingDate, priceMin = priceMin?.let(::money), priceMax = money(priceMax),
    finalIssuePrice = finalIssuePrice?.let(::money), lotSize = lotSize,
    maxInvestment = maxInvestment?.let(::money), listingPrice = listingPrice?.let(::money),
    currentMarketPrice = currentMarketPrice?.let(::money), statusOverride = statusOverride,
    remarks = remarks, createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun IpoEntity.toDomain() = Ipo(
    id = id, code = code, name = name, companyName = companyName, ipoType = ipoType,
    openDate = openDate, closeDate = closeDate, allotmentDate = allotmentDate,
    listingDate = listingDate, priceMin = priceMin, priceMax = priceMax,
    finalIssuePrice = finalIssuePrice, lotSize = lotSize, maxInvestment = maxInvestment,
    listingPrice = listingPrice, currentMarketPrice = currentMarketPrice,
    statusOverride = statusOverride, remarks = remarks, createdAt = createdAt,
    updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun Account.toEntity() = AccountEntity(
    id = id, code = code, holderName = holderName, ownerType = ownerType, bankName = bankName,
    nickname = nickname, dematIdMasked = dematIdMasked, upiId = upiId,
    applicationPlatform = applicationPlatform, status = status, remarks = remarks,
    createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun AccountEntity.toDomain() = Account(
    id = id, code = code, holderName = holderName, ownerType = ownerType, bankName = bankName,
    nickname = nickname, dematIdMasked = dematIdMasked, upiId = upiId,
    applicationPlatform = applicationPlatform, status = status, remarks = remarks,
    createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun Application.toEntity() = ApplicationEntity(
    id = id, code = code, ipoId = ipoId, applicationDate = applicationDate,
    accountId = accountId, applicationMethod = applicationMethod,
    appliedThrough = appliedThrough, applicationNumber = applicationNumber,
    upiPaymentRef = upiPaymentRef, category = category, lots = lots,
    priceOverride = priceOverride?.let(::money), applicationStage = applicationStage,
    mandateStatus = mandateStatus, remarks = remarks, createdAt = createdAt,
    updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun ApplicationEntity.toDomain() = Application(
    id = id, code = code, ipoId = ipoId, applicationDate = applicationDate,
    accountId = accountId, applicationMethod = applicationMethod,
    appliedThrough = appliedThrough, applicationNumber = applicationNumber,
    upiPaymentRef = upiPaymentRef, category = category, lots = lots,
    priceOverride = priceOverride, applicationStage = applicationStage,
    mandateStatus = mandateStatus, remarks = remarks, createdAt = createdAt,
    updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun FundTransfer.toEntity() = FundTransferEntity(
    id = id, code = code, transactionDate = transactionDate, transactionTime = transactionTime,
    amount = money(amount), transferMode = transferMode, senderAccountId = senderAccountId,
    receiver = receiver, utrReference = utrReference, purpose = purpose, remarks = remarks,
    createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun FundTransferEntity.toDomain() = FundTransfer(
    id = id, code = code, transactionDate = transactionDate, transactionTime = transactionTime,
    amount = amount, transferMode = transferMode, senderAccountId = senderAccountId,
    receiver = receiver, utrReference = utrReference, purpose = purpose, remarks = remarks,
    createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun FundAllocation.toEntity() = FundAllocationEntity(
    id = id, code = code, transferId = transferId, applicationId = applicationId,
    amountUsed = money(amountUsed), utilizationDate = utilizationDate, remarks = remarks,
    createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun FundAllocationEntity.toDomain() = FundAllocation(
    id = id, code = code, transferId = transferId, applicationId = applicationId,
    amountUsed = amountUsed, utilizationDate = utilizationDate, remarks = remarks,
    createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun Refund.toEntity() = RefundEntity(
    id = id, code = code, applicationId = applicationId, refundDate = refundDate,
    amountReleased = money(amountReleased), releasedToAccountId = releasedToAccountId,
    reference = reference, remarks = remarks, createdAt = createdAt,
    updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun RefundEntity.toDomain() = Refund(
    id = id, code = code, applicationId = applicationId, refundDate = refundDate,
    amountReleased = amountReleased, releasedToAccountId = releasedToAccountId,
    reference = reference, remarks = remarks, createdAt = createdAt,
    updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun ReturnRecord.toEntity() = ReturnEntity(
    id = id, code = code, requestDate = requestDate, amount = money(amount), status = status,
    receivedDate = receivedDate, transferId = transferId,
    receivedInAccountId = receivedInAccountId, utrReference = utrReference, remarks = remarks,
    createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun ReturnEntity.toDomain() = ReturnRecord(
    id = id, code = code, requestDate = requestDate, amount = amount, status = status,
    receivedDate = receivedDate, transferId = transferId,
    receivedInAccountId = receivedInAccountId, utrReference = utrReference, remarks = remarks,
    createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun Allotment.toEntity() = AllotmentEntity(
    id = id, code = code, applicationId = applicationId, allotmentDate = allotmentDate,
    result = result, sharesAllotted = sharesAllotted,
    allotmentPriceOverride = allotmentPriceOverride?.let(::money),
    debitOverride = debitOverride?.let(::money), remarks = remarks,
    createdAt = createdAt, updatedAt = updatedAt,
)

internal fun AllotmentEntity.toDomain() = Allotment(
    id = id, code = code, applicationId = applicationId, allotmentDate = allotmentDate,
    result = result, sharesAllotted = sharesAllotted,
    allotmentPriceOverride = allotmentPriceOverride, debitOverride = debitOverride,
    remarks = remarks, createdAt = createdAt, updatedAt = updatedAt,
)

internal fun Sale.toEntity() = SaleEntity(
    id = id, code = code, applicationId = applicationId, saleDate = saleDate,
    sharesSold = sharesSold, sellingPrice = money(sellingPrice), charges = money(charges),
    remarks = remarks, createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun SaleEntity.toDomain() = Sale(
    id = id, code = code, applicationId = applicationId, saleDate = saleDate,
    sharesSold = sharesSold, sellingPrice = sellingPrice, charges = charges, remarks = remarks,
    createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun BankCredit.toEntity() = BankCreditEntity(
    id = id, code = code, saleId = saleId, creditDate = creditDate,
    amountCredited = money(amountCredited), accountId = accountId,
    utrReference = utrReference, remarks = remarks, createdAt = createdAt,
    updatedAt = updatedAt, archivedAt = archivedAt,
)

internal fun BankCreditEntity.toDomain() = BankCredit(
    id = id, code = code, saleId = saleId, creditDate = creditDate,
    amountCredited = amountCredited, accountId = accountId, utrReference = utrReference,
    remarks = remarks, createdAt = createdAt, updatedAt = updatedAt, archivedAt = archivedAt,
)

// ---- Audit payloads ----
private fun LocalDate?.iso(): String? = this?.toString()

internal fun Ipo.toAuditMap(): Map<String, Any?> = linkedMapOf(
    "code" to code, "name" to name, "company_name" to companyName, "ipo_type" to ipoType,
    "open_date" to openDate.iso(), "close_date" to closeDate.iso(),
    "allotment_date" to allotmentDate.iso(), "listing_date" to listingDate.iso(),
    "price_min" to priceMin, "price_max" to priceMax, "final_issue_price" to finalIssuePrice,
    "lot_size" to lotSize, "max_investment" to maxInvestment, "listing_price" to listingPrice,
    "current_market_price" to currentMarketPrice, "status_override" to statusOverride,
    "remarks" to remarks, "archived_at" to archivedAt,
)

internal fun Account.toAuditMap(): Map<String, Any?> = linkedMapOf(
    "code" to code, "holder_name" to holderName, "owner_type" to ownerType,
    "bank_name" to bankName, "nickname" to nickname, "demat_id_masked" to dematIdMasked,
    "upi_id" to upiId, "application_platform" to applicationPlatform, "status" to status,
    "remarks" to remarks, "archived_at" to archivedAt,
)

internal fun Application.toAuditMap(): Map<String, Any?> = linkedMapOf(
    "code" to code, "ipo_id" to ipoId, "application_date" to applicationDate.iso(),
    "account_id" to accountId, "application_method" to applicationMethod,
    "applied_through" to appliedThrough, "application_number" to applicationNumber,
    "upi_payment_ref" to upiPaymentRef, "category" to category, "lots" to lots,
    "price_override" to priceOverride, "application_stage" to applicationStage,
    "mandate_status" to mandateStatus, "remarks" to remarks, "archived_at" to archivedAt,
)

internal fun FundTransfer.toAuditMap(): Map<String, Any?> = linkedMapOf(
    "code" to code, "transaction_date" to transactionDate.iso(),
    "transaction_time" to transactionTime, "amount" to amount, "transfer_mode" to transferMode,
    "sender_account_id" to senderAccountId, "receiver" to receiver,
    "utr_reference" to utrReference, "purpose" to purpose, "remarks" to remarks,
    "archived_at" to archivedAt,
)

internal fun FundAllocation.toAuditMap(): Map<String, Any?> = linkedMapOf(
    "code" to code, "transfer_id" to transferId, "application_id" to applicationId,
    "amount_used" to amountUsed, "utilization_date" to utilizationDate.iso(),
    "remarks" to remarks, "archived_at" to archivedAt,
)

internal fun Refund.toAuditMap(): Map<String, Any?> = linkedMapOf(
    "code" to code, "application_id" to applicationId, "refund_date" to refundDate.iso(),
    "amount_released" to amountReleased, "released_to_account_id" to releasedToAccountId,
    "reference" to reference, "remarks" to remarks, "archived_at" to archivedAt,
)

internal fun ReturnRecord.toAuditMap(): Map<String, Any?> = linkedMapOf(
    "code" to code, "request_date" to requestDate.iso(), "amount" to amount,
    "status" to status, "received_date" to receivedDate.iso(), "transfer_id" to transferId,
    "received_in_account_id" to receivedInAccountId, "utr_reference" to utrReference,
    "remarks" to remarks, "archived_at" to archivedAt,
)

internal fun Allotment.toAuditMap(): Map<String, Any?> = linkedMapOf(
    "code" to code, "application_id" to applicationId,
    "allotment_date" to allotmentDate.iso(), "result" to result,
    "shares_allotted" to sharesAllotted, "allotment_price_override" to allotmentPriceOverride,
    "debit_override" to debitOverride, "remarks" to remarks,
)

internal fun Sale.toAuditMap(): Map<String, Any?> = linkedMapOf(
    "code" to code, "application_id" to applicationId, "sale_date" to saleDate.iso(),
    "shares_sold" to sharesSold, "selling_price" to sellingPrice, "charges" to charges,
    "remarks" to remarks, "archived_at" to archivedAt,
)

internal fun BankCredit.toAuditMap(): Map<String, Any?> = linkedMapOf(
    "code" to code, "sale_id" to saleId, "credit_date" to creditDate.iso(),
    "amount_credited" to amountCredited, "account_id" to accountId,
    "utr_reference" to utrReference, "remarks" to remarks, "archived_at" to archivedAt,
)
