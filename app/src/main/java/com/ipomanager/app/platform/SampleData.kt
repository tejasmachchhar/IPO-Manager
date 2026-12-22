package com.ipomanager.app.platform

import com.ipomanager.app.data.repository.LedgerRepository
import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import java.time.LocalDate

/** Explicit user-triggered sample dataset (clearly labelled in remarks). */
object SampleData {
    suspend fun load(repo: LedgerRepository, today: LocalDate = LocalDate.now()) {
        val self = repo.createAccount(
            Account(
                code = "", holderName = "Sample — Self", ownerType = OwnerType.SELF,
                bankName = "Sample Bank", nickname = "Sample Self", remarks = "Sample data",
            )
        )
        val friend = repo.createAccount(
            Account(
                code = "", holderName = "Sample — Friend", ownerType = OwnerType.FRIEND,
                bankName = "Sample Bank", nickname = "Sample Friend", remarks = "Sample data",
            )
        )
        val ipo1 = repo.createIpo(
            Ipo(
                code = "", name = "Sample Techno IPO", companyName = "Sample Techno Ltd",
                ipoType = IpoType.MAINBOARD, openDate = today.minusDays(8), closeDate = today.minusDays(4),
                allotmentDate = today.minusDays(2), listingDate = today.plusDays(1),
                priceMin = Money.of("240"), priceMax = Money.of("252"), finalIssuePrice = Money.of("252"),
                lotSize = 40, currentMarketPrice = Money.of("310"), remarks = "Sample data",
            )
        )
        val ipo2 = repo.createIpo(
            Ipo(
                code = "", name = "Sample SME IPO", companyName = "Sample SME Ltd",
                ipoType = IpoType.SME, openDate = today.plusDays(2), closeDate = today.plusDays(6),
                allotmentDate = today.plusDays(8), listingDate = today.plusDays(10),
                priceMin = Money.of("95"), priceMax = Money.of("100"), lotSize = 120, remarks = "Sample data",
            )
        )
        val app1 = repo.createApplication(
            Application(
                code = "", ipoId = ipo1.id, applicationDate = today.minusDays(5), accountId = self.id,
                applicationMethod = ApplicationMethod.SELF, appliedThrough = "IPO App", category = "Retail",
                lots = 2, applicationStage = ApplicationStage.MANDATE_APPROVED, mandateStatus = MandateStatus.APPROVED,
                applicationNumber = "SAMPLE-APP-001", remarks = "Sample data",
            )
        )
        val app2 = repo.createApplication(
            Application(
                code = "", ipoId = ipo1.id, applicationDate = today.minusDays(5), accountId = friend.id,
                applicationMethod = ApplicationMethod.FRIEND, appliedThrough = "IPO App", category = "Retail",
                lots = 2, applicationStage = ApplicationStage.MANDATE_APPROVED, mandateStatus = MandateStatus.APPROVED,
                applicationNumber = "SAMPLE-APP-002", remarks = "Sample data",
            )
        )
        val app3 = repo.createApplication(
            Application(
                code = "", ipoId = ipo2.id, applicationDate = today, accountId = self.id,
                applicationMethod = ApplicationMethod.SELF, appliedThrough = "IPO App", category = "Retail",
                lots = 1, applicationStage = ApplicationStage.DRAFT, mandateStatus = MandateStatus.PENDING,
                remarks = "Sample data",
            )
        )
        val transfer = repo.createTransfer(
            FundTransfer(
                code = "", transactionDate = today.minusDays(6), transactionTime = "10:30",
                amount = Money.of("25000"), transferMode = "UPI", senderAccountId = self.id,
                receiver = "Sample Friend", utrReference = "SAMPLEUTR001", purpose = "IPO funding",
                remarks = "Sample data",
            )
        )
        repo.createAllocation(
            FundAllocation(
                code = "", transferId = transfer.id, applicationId = app2.id,
                amountUsed = Money.of("20160"), utilizationDate = today.minusDays(6),
                remarks = "Sample data",
            )
        )
        val alt1 = repo.createAllotment(
            Allotment(
                code = "", applicationId = app1.id, allotmentDate = today.minusDays(2),
                result = AllotmentResult.ALLOTTED, sharesAllotted = 40, remarks = "Sample data",
            )
        )
        repo.createAllotment(
            Allotment(
                code = "", applicationId = app2.id, allotmentDate = today.minusDays(2),
                result = AllotmentResult.NOT_ALLOTTED, sharesAllotted = 0, remarks = "Sample data",
            )
        )
        val sale = repo.createSale(
            Sale(
                code = "", applicationId = app1.id, saleDate = today.minusDays(1), sharesSold = 40,
                sellingPrice = Money.of("305"), charges = Money.of("45"), remarks = "Sample data",
            )
        )
        repo.createBankCredit(
            BankCredit(
                code = "", saleId = sale.id, creditDate = today, amountCredited = Money.of("12155"),
                accountId = self.id, utrReference = "SAMPLECRD001", remarks = "Sample data",
            )
        )
        repo.createRefund(
            Refund(
                code = "", applicationId = app2.id, refundDate = today, amountReleased = Money.of("20160"),
                releasedToAccountId = self.id, reference = "Sample refund", remarks = "Sample data",
            )
        )
        @Suppress("UNUSED_VARIABLE") val unused = alt1.id + app3.id
    }
}
