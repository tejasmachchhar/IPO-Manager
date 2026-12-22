package com.ipomanager.app.domain

import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import java.math.BigDecimal
import java.time.LocalDate

object Fixtures {
    val TODAY: LocalDate = LocalDate.of(2026, 12, 15)

    fun ipo(
        id: Long = 1,
        code: String = "IPO0001",
        name: String = "Atomberg Technologies",
        finalIssuePrice: BigDecimal? = Money.of("127"),
        priceMax: BigDecimal = Money.of("127"),
        lotSize: Int = 118,
        openDate: LocalDate? = LocalDate.of(2026, 12, 11),
        closeDate: LocalDate? = LocalDate.of(2026, 12, 15),
        allotmentDate: LocalDate? = LocalDate.of(2026, 12, 16),
        listingDate: LocalDate? = LocalDate.of(2026, 12, 18),
        cmp: BigDecimal? = null,
        statusOverride: IpoStatus? = null,
        ipoType: IpoType = IpoType.MAINBOARD,
        priceMin: BigDecimal? = Money.of("120"),
    ) = Ipo(
        id = id, code = code, name = name, ipoType = ipoType,
        openDate = openDate, closeDate = closeDate, allotmentDate = allotmentDate,
        listingDate = listingDate, priceMin = priceMin, priceMax = priceMax,
        finalIssuePrice = finalIssuePrice, lotSize = lotSize,
        currentMarketPrice = cmp, statusOverride = statusOverride,
    )

    fun selfAccount(id: Long = 1, code: String = "ACC0001") = Account(
        id = id, code = code, holderName = "Me", ownerType = OwnerType.SELF, nickname = "Self",
    )

    fun friendAccount(id: Long = 2, code: String = "ACC0002") = Account(
        id = id, code = code, holderName = "Friend", ownerType = OwnerType.FRIEND, nickname = "Friend",
    )

    fun otherAccount(id: Long = 3, code: String = "ACC0003") = Account(
        id = id, code = code, holderName = "Other", ownerType = OwnerType.OTHER, nickname = "Other",
    )

    fun app(
        id: Long = 1,
        code: String = "APP0001",
        ipoId: Long = 1,
        accountId: Long = 1,
        method: ApplicationMethod = ApplicationMethod.SELF,
        lots: Int = 1,
        stage: ApplicationStage = ApplicationStage.SUBMITTED,
        mandate: MandateStatus = MandateStatus.PENDING,
        date: LocalDate = LocalDate.of(2026, 12, 12),
        priceOverride: BigDecimal? = null,
        appNo: String? = null,
    ) = Application(
        id = id, code = code, ipoId = ipoId, applicationDate = date, accountId = accountId,
        applicationMethod = method, lots = lots, applicationStage = stage,
        mandateStatus = mandate, priceOverride = priceOverride, applicationNumber = appNo,
    )

    fun transfer(
        id: Long = 1,
        code: String = "TRF0001",
        amount: String,
        date: LocalDate = LocalDate.of(2026, 12, 1),
        senderId: Long = 1,
    ) = FundTransfer(
        id = id, code = code, transactionDate = date, amount = Money.of(amount),
        senderAccountId = senderId, receiver = "Friend",
    )

    fun allocation(
        id: Long = 1,
        code: String = "ALC0001",
        transferId: Long? = 1,
        appId: Long = 1,
        amount: String,
        date: LocalDate = LocalDate.of(2026, 12, 12),
    ) = FundAllocation(
        id = id, code = code, transferId = transferId, applicationId = appId,
        amountUsed = Money.of(amount), utilizationDate = date,
    )

    fun refund(
        id: Long = 1,
        code: String = "RFD0001",
        appId: Long = 1,
        amount: String,
        date: LocalDate = LocalDate.of(2026, 12, 17),
        toAccountId: Long = 1,
    ) = Refund(
        id = id, code = code, applicationId = appId, refundDate = date,
        amountReleased = Money.of(amount), releasedToAccountId = toAccountId,
    )

    fun returnRecord(
        id: Long = 1,
        code: String = "RET0001",
        amount: String,
        status: ReturnStatus = ReturnStatus.REQUESTED,
        requestDate: LocalDate = LocalDate.of(2026, 12, 1),
        receivedDate: LocalDate? = null,
        transferId: Long? = null,
    ) = ReturnRecord(
        id = id, code = code, requestDate = requestDate, amount = Money.of(amount),
        status = status, receivedDate = receivedDate, transferId = transferId,
    )

    fun allotment(
        id: Long = 1,
        code: String = "ALT0001",
        appId: Long = 1,
        result: AllotmentResult = AllotmentResult.ALLOTTED,
        shares: Int = 118,
        date: LocalDate = LocalDate.of(2026, 12, 16),
        priceOverride: BigDecimal? = null,
        debitOverride: BigDecimal? = null,
    ) = Allotment(
        id = id, code = code, applicationId = appId, allotmentDate = date,
        result = result, sharesAllotted = shares,
        allotmentPriceOverride = priceOverride, debitOverride = debitOverride,
    )

    fun sale(
        id: Long = 1,
        code: String = "SAL0001",
        appId: Long = 1,
        shares: Int = 50,
        price: String = "150",
        charges: String = "100",
        date: LocalDate = LocalDate.of(2026, 12, 19),
    ) = Sale(
        id = id, code = code, applicationId = appId, saleDate = date,
        sharesSold = shares, sellingPrice = Money.of(price), charges = Money.of(charges),
    )

    fun credit(
        id: Long = 1,
        code: String = "CRD0001",
        saleId: Long = 1,
        amount: String,
        accountId: Long = 2,
        date: LocalDate = LocalDate.of(2026, 12, 20),
    ) = BankCredit(
        id = id, code = code, saleId = saleId, creditDate = date,
        amountCredited = Money.of(amount), accountId = accountId,
    )
}
