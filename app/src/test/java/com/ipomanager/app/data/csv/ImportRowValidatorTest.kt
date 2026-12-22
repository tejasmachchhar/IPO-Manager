package com.ipomanager.app.data.csv

import com.ipomanager.app.domain.Fixtures
import com.ipomanager.app.domain.model.AllotmentResult
import com.ipomanager.app.domain.model.ApplicationMethod
import com.ipomanager.app.domain.model.ApplicationStage
import com.ipomanager.app.domain.model.Ipo
import com.ipomanager.app.domain.model.LedgerSnapshot
import com.ipomanager.app.domain.model.Refund
import com.ipomanager.app.domain.model.Sale
import com.ipomanager.app.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class ImportRowValidatorTest {

    private fun findings(
        dataset: ImportDataset,
        record: Any,
        snapshot: LedgerSnapshot,
        batch: ImportBatchState = ImportBatchState(),
        existing: Any? = null,
    ): List<ImportFinding> = ImportRowValidator.validate(dataset, record, snapshot, batch, existing)

    private fun errors(
        dataset: ImportDataset,
        record: Any,
        snapshot: LedgerSnapshot,
        batch: ImportBatchState = ImportBatchState(),
        existing: Any? = null,
    ): List<String> = findings(dataset, record, snapshot, batch, existing)
        .filter { it.severity == ImportFindingSeverity.ERROR }.map { it.message }

    private fun warnings(
        dataset: ImportDataset,
        record: Any,
        snapshot: LedgerSnapshot,
        batch: ImportBatchState = ImportBatchState(),
        existing: Any? = null,
    ): List<String> = findings(dataset, record, snapshot, batch, existing)
        .filter { it.severity == ImportFindingSeverity.WARNING }.map { it.message }

    private fun saleSnapshot(
        allotmentResult: AllotmentResult = AllotmentResult.ALLOTTED,
        sharesAllotted: Int = 118,
        sales: List<Sale> = emptyList(),
    ) = LedgerSnapshot(
        ipos = listOf(Fixtures.ipo()),
        accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
        applications = listOf(Fixtures.app()),
        allotments = listOf(Fixtures.allotment(result = allotmentResult, shares = sharesAllotted)),
        sales = sales,
    )

    @Test
    fun saleOversellingIsErrorButExactHoldingIsAllowed() {
        val snap = saleSnapshot(sales = listOf(Fixtures.sale(id = 1, appId = 1, shares = 100)))
        val ok = Fixtures.sale(id = 0, code = "", appId = 1, shares = 18, price = "150", charges = "0")
        val over = Fixtures.sale(id = 0, code = "", appId = 1, shares = 19, price = "150", charges = "0")
        assertTrue(errors(ImportDataset.SALE, ok, snap).isEmpty())
        assertTrue(errors(ImportDataset.SALE, over, snap).single().contains("exceed shares held"))
    }

    @Test
    fun originalSaleRecordIsExcludedWhenUpdating() {
        val existingSale = Fixtures.sale(id = 5, code = "SAL0005", appId = 1, shares = 100)
        val snap = saleSnapshot(sales = listOf(existingSale))
        val updated = existingSale.copy(id = 0, sharesSold = 118)
        assertTrue(errors(ImportDataset.SALE, updated, snap, existing = existingSale).isEmpty())
        val tooMany = existingSale.copy(id = 0, sharesSold = 119)
        assertTrue(errors(ImportDataset.SALE, tooMany, snap, existing = existingSale).isNotEmpty())
    }

    @Test
    fun cumulativeSalesInOnePreviewCannotOversell() {
        val snap = saleSnapshot()
        val batch = ImportBatchState()
        val first = Fixtures.sale(id = 0, code = "", appId = 1, shares = 80, price = "150", charges = "0")
        val second = Fixtures.sale(id = 0, code = "", appId = 1, shares = 40, price = "150", charges = "0")
        assertTrue(errors(ImportDataset.SALE, first, snap, batch).isEmpty())
        batch.recordAccepted(ImportDataset.SALE, first, null)
        assertTrue(errors(ImportDataset.SALE, second, snap, batch).single().contains("overselling"))
    }

    @Test
    fun saleOnApplicationWithoutAllotmentIsWarningNotError() {
        val snap = saleSnapshot(allotmentResult = AllotmentResult.NOT_ALLOTTED, sharesAllotted = 0)
        val sale = Fixtures.sale(id = 0, code = "", appId = 1, shares = 10, price = "150", charges = "0")
        assertTrue(errors(ImportDataset.SALE, sale, snap).isEmpty())
        assertTrue(warnings(ImportDataset.SALE, sale, snap).single().contains("no Allotted allotment"))
    }

    @Test
    fun saleRejectsNonPositiveSharesPriceAndNegativeCharges() {
        val snap = saleSnapshot()
        val bad = Fixtures.sale(id = 0, code = "", appId = 1, shares = 0, price = "0", charges = "-1")
        val messages = errors(ImportDataset.SALE, bad, snap)
        assertEquals(3, messages.size)
        assertTrue(messages.any { it.contains("shares_sold") })
        assertTrue(messages.any { it.contains("selling_price") })
        assertTrue(messages.any { it.contains("charges") })
    }

    @Test
    fun bankCreditAboveNetSaleIsWarningAtBoundaryAndCumulative() {
        // 50 * 150 - 100 = 7400 net
        val sale = Fixtures.sale(id = 10, code = "SAL0010", appId = 1, shares = 50, price = "150", charges = "100")
        val snap = saleSnapshot(sales = listOf(sale))
        val exact = Fixtures.credit(id = 0, code = "", saleId = 10, amount = "7400.00")
        val over = Fixtures.credit(id = 0, code = "", saleId = 10, amount = "7400.01")
        assertTrue(warnings(ImportDataset.BANK_CREDIT, exact, snap).isEmpty())
        assertTrue(warnings(ImportDataset.BANK_CREDIT, over, snap).single().contains("exceed the net sale amount"))
        assertTrue(errors(ImportDataset.BANK_CREDIT, over, snap).isEmpty())

        val batch = ImportBatchState()
        batch.recordAccepted(ImportDataset.BANK_CREDIT, exact.copy(amountCredited = Money.of("5000")), null)
        val second = Fixtures.credit(id = 0, code = "", saleId = 10, amount = "2500")
        assertTrue(warnings(ImportDataset.BANK_CREDIT, second, snap, batch).isNotEmpty())
    }

    @Test
    fun bankCreditRequiresPositiveAmount() {
        val sale = Fixtures.sale(id = 10, code = "SAL0010", shares = 50)
        val snap = saleSnapshot(sales = listOf(sale))
        val bad = Fixtures.credit(id = 0, code = "", saleId = 10, amount = "0")
        assertTrue(errors(ImportDataset.BANK_CREDIT, bad, snap).single().contains("amount_credited"))
    }

    @Test
    fun allocationOverApplicationOrTransferIsWarningAndSelfIsWarning() {
        val app = Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2)
        val transfer = Fixtures.transfer(id = 1, code = "TRF0001", amount = "20000")
        val history = Fixtures.allocation(id = 1, code = "ALC0001", transferId = 1, appId = 1, amount = "10000")
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(app),
            fundTransfers = listOf(transfer),
            fundAllocations = listOf(history),
        )
        // Application amount is 118 * 127 = 14986; transfer has 20000 total.
        val exactApp = Fixtures.allocation(id = 0, code = "", transferId = 1, appId = 1, amount = "4986")
        assertTrue(warnings(ImportDataset.FUND_ALLOCATION, exactApp, snap).isEmpty())

        val overApp = Fixtures.allocation(id = 0, code = "", transferId = 1, appId = 1, amount = "4987")
        val warnMessages = warnings(ImportDataset.FUND_ALLOCATION, overApp, snap)
        assertTrue(warnMessages.any { it.contains("exceed the application amount") })
        assertTrue(warnMessages.none { it.contains("exceed the transfer amount") })
        assertTrue(errors(ImportDataset.FUND_ALLOCATION, overApp, snap).isEmpty())

        val smallTransfer = Fixtures.transfer(id = 1, code = "TRF0001", amount = "12000")
        val snapTransfer = snap.copy(fundTransfers = listOf(smallTransfer))
        val overTransfer = Fixtures.allocation(id = 0, code = "", transferId = 1, appId = 1, amount = "2001")
        val transferWarnings = warnings(ImportDataset.FUND_ALLOCATION, overTransfer, snapTransfer)
        assertTrue(transferWarnings.any { it.contains("exceed the transfer amount") })

        val selfApp = app.copy(applicationMethod = ApplicationMethod.SELF, accountId = 1)
        val snapSelf = snap.copy(applications = listOf(selfApp))
        val alloc = Fixtures.allocation(id = 0, code = "", transferId = 1, appId = 1, amount = "100")
        assertTrue(warnings(ImportDataset.FUND_ALLOCATION, alloc, snapSelf).any { it.contains("Self application") })
    }

    @Test
    fun allocationRequiresPositiveAmountAndWarnsWhenUnattributed() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2)),
        )
        val zero = Fixtures.allocation(id = 0, code = "", transferId = null, appId = 1, amount = "0")
        assertTrue(errors(ImportDataset.FUND_ALLOCATION, zero, snap).single().contains("amount_used"))
        val unattributed = Fixtures.allocation(id = 0, code = "", transferId = null, appId = 1, amount = "100")
        assertTrue(warnings(ImportDataset.FUND_ALLOCATION, unattributed, snap).single().contains("unattributed"))
    }

    @Test
    fun refundAboveEligibleIsWarning() {
        val app = Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2)
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(app),
            fundTransfers = listOf(Fixtures.transfer(id = 1, code = "TRF0001", amount = "10000")),
            fundAllocations = listOf(Fixtures.allocation(id = 1, code = "ALC0001", amount = "10000")),
            allotments = listOf(Fixtures.allotment(shares = 118, debitOverride = Money.of("6000"))),
            refunds = listOf(Fixtures.refund(id = 1, code = "RFD0001", amount = "3000")),
        )
        // Committed 10000 - debit 6000 = 4000 eligible; 3000 already released.
        val exact = Fixtures.refund(id = 0, code = "", amount = "1000")
        val over = Fixtures.refund(id = 0, code = "", amount = "1001")
        assertTrue(warnings(ImportDataset.REFUND, exact, snap).isEmpty())
        assertTrue(warnings(ImportDataset.REFUND, over, snap).single().contains("exceed the eligible amount"))
        assertTrue(errors(ImportDataset.REFUND, over, snap).isEmpty())
        val negative = Fixtures.refund(id = 0, code = "", amount = "-5")
        assertTrue(errors(ImportDataset.REFUND, negative, snap).single().contains("amount_released"))
    }

    @Test
    fun duplicateApplicationNumberIsErrorButSameRecordUpdateIsAllowed() {
        val existing = Fixtures.app(id = 4, code = "APP0004", appNo = "A123")
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(existing),
        )
        val conflict = existing.copy(id = 0, code = "APP0005")
        assertTrue(errors(ImportDataset.APPLICATION, conflict, snap).single().contains("Duplicate application number"))

        val sameUpdate = existing.copy(id = 0, lots = 2)
        assertTrue(errors(ImportDataset.APPLICATION, sameUpdate, snap, existing = existing).isEmpty())

        val renamed = existing.copy(id = 0, applicationNumber = "A999")
        assertTrue(errors(ImportDataset.APPLICATION, renamed, snap, existing = existing).isEmpty())
    }

    @Test
    fun duplicateApplicationNumbersAcrossPreviewRowsAreErrors() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
        )
        val batch = ImportBatchState()
        val first = Fixtures.app(id = 0, code = "", appNo = "A555", stage = ApplicationStage.DRAFT)
        val second = Fixtures.app(id = 0, code = "", appNo = "A555", stage = ApplicationStage.DRAFT)
        assertTrue(errors(ImportDataset.APPLICATION, first, snap, batch).isEmpty())
        batch.recordAccepted(ImportDataset.APPLICATION, first, null)
        assertTrue(errors(ImportDataset.APPLICATION, second, snap, batch).single().contains("Duplicate application number"))
    }

    @Test
    fun applicationLotsAndPriceRules() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
        )
        val badPrice = Fixtures.app(id = 0, code = "", priceOverride = Money.of("0"))
        assertTrue(errors(ImportDataset.APPLICATION, badPrice, snap).single().contains("price_override"))

        val draftZeroLots = Fixtures.app(id = 0, code = "", lots = 0, stage = ApplicationStage.DRAFT)
        assertTrue(errors(ImportDataset.APPLICATION, draftZeroLots, snap).isEmpty())

        val submittedZeroLots = Fixtures.app(id = 0, code = "", lots = 0, stage = ApplicationStage.SUBMITTED)
        assertTrue(errors(ImportDataset.APPLICATION, submittedZeroLots, snap).single().contains("lots"))
    }

    @Test
    fun allotmentOversharesAndNotAllottedAfterSaleAreErrors() {
        val snap = saleSnapshot(sales = listOf(Fixtures.sale(appId = 1, shares = 20)))
        val existing = snap.allotments.single()
        val tooMany = Fixtures.allotment(appId = 1, result = AllotmentResult.ALLOTTED, shares = 119)
        assertTrue(errors(ImportDataset.ALLOTMENT, tooMany, snap, existing = existing).single().contains("exceeds shares applied"))

        val notAllotted = Fixtures.allotment(appId = 1, result = AllotmentResult.NOT_ALLOTTED, shares = 0)
        assertTrue(errors(ImportDataset.ALLOTMENT, notAllotted, snap, existing = existing).single().contains("already been sold"))

        val lessThanSold = Fixtures.allotment(appId = 1, result = AllotmentResult.ALLOTTED, shares = 19)
        assertTrue(errors(ImportDataset.ALLOTMENT, lessThanSold, snap, existing = existing).single().contains("already sold"))
    }

    @Test
    fun allotmentOnRejectedApplicationIsWarning() {
        val app = Fixtures.app(stage = ApplicationStage.REJECTED)
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(app),
        )
        val alt = Fixtures.allotment(appId = 1, shares = 10)
        assertTrue(errors(ImportDataset.ALLOTMENT, alt, snap).isEmpty())
        assertTrue(warnings(ImportDataset.ALLOTMENT, alt, snap).single().contains("Rejected"))
    }

    @Test
    fun transferTimeAmountAndSenderRules() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.otherAccount()),
        )
        val bad = Fixtures.transfer(id = 0, code = "", amount = "0", senderId = 1).copy(transactionTime = "25:99")
        val messages = errors(ImportDataset.FUND_TRANSFER, bad, snap)
        assertTrue(messages.any { it.contains("amount") })
        assertTrue(messages.any { it.contains("transaction_time") })

        val nonSelf = Fixtures.transfer(id = 0, code = "", amount = "1000", senderId = 3)
            .copy(transactionTime = "09:30")
        assertTrue(errors(ImportDataset.FUND_TRANSFER, nonSelf, snap).isEmpty())
        assertTrue(warnings(ImportDataset.FUND_TRANSFER, nonSelf, snap).single().contains("not a Self account"))
    }

    @Test
    fun ipoValidationRules() {
        val snap = LedgerSnapshot()
        val ok = Fixtures.ipo(id = 0, code = "")
        assertTrue(errors(ImportDataset.IPO, ok, snap).isEmpty())

        val bad = ok.copy(
            lotSize = 0,
            priceMin = Money.of("200"),
            priceMax = Money.of("100"),
            openDate = LocalDate.of(2026, 12, 20),
            closeDate = LocalDate.of(2026, 12, 10),
        )
        val messages = errors(ImportDataset.IPO, bad, snap)
        assertTrue(messages.any { it.contains("lot_size") })
        assertTrue(messages.any { it.contains("price_min cannot be greater") })
        assertTrue(messages.any { it.contains("close_date cannot be before open_date") })
    }

    @Test
    fun allotmentUpdateAllowsSameApplicationAndRejectsDuplicateApplication() {
        val app1 = Fixtures.app(id = 1, code = "APP0001", appNo = "A1")
        val app2 = Fixtures.app(id = 2, code = "APP0002", appNo = "A2")
        val existing = Fixtures.allotment(id = 1, code = "ALT0001", appId = 1)
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(app1, app2),
            allotments = listOf(existing),
        )
        // Updating the existing allotment by its code is allowed.
        val same = existing.copy(id = 0)
        assertTrue(errors(ImportDataset.ALLOTMENT, same, snap, existing = existing).isEmpty())
        // A different code cannot add a second allotment to the same application.
        val duplicateNew = existing.copy(id = 0, code = "ALT0002")
        assertTrue(errors(ImportDataset.ALLOTMENT, duplicateNew, snap).single().contains("already exists"))
        // Moving the existing allotment to another application is allowed when free.
        val moved = existing.copy(id = 0, applicationId = 2)
        assertTrue(errors(ImportDataset.ALLOTMENT, moved, snap, existing = existing).isEmpty())
    }

    @Test
    fun allotmentBatchTracksMovesAndNewRowsPerApplication() {
        val app1 = Fixtures.app(id = 1, code = "APP0001", appNo = "A1")
        val app2 = Fixtures.app(id = 2, code = "APP0002", appNo = "A2")
        val existing = Fixtures.allotment(id = 1, code = "ALT0001", appId = 1, shares = 10)
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(app1, app2),
            allotments = listOf(existing),
        )
        val batch = ImportBatchState()
        val moved = existing.copy(id = 0, applicationId = 2)
        batch.recordAccepted(ImportDataset.ALLOTMENT, moved, existing)
        // App 1 is now free in this batch; app 2 is claimed by the moved row.
        val newApp1 = Fixtures.allotment(id = 0, code = "", appId = 1, shares = 10)
        assertTrue(errors(ImportDataset.ALLOTMENT, newApp1, snap, batch).isEmpty())
        val newApp2 = Fixtures.allotment(id = 0, code = "", appId = 2, shares = 10)
        assertTrue(errors(ImportDataset.ALLOTMENT, newApp2, snap, batch).any { it.contains("Duplicate allotment") })
        batch.recordAccepted(ImportDataset.ALLOTMENT, newApp1, null)
        val anotherApp1 = Fixtures.allotment(id = 0, code = "", appId = 1, shares = 10)
        assertTrue(errors(ImportDataset.ALLOTMENT, anotherApp1, snap, batch).any { it.contains("Duplicate allotment") })
    }

    @Test
    fun existingRecordLookupResolvesByBusinessCode() {
        val ipo = Fixtures.ipo(id = 7, code = "IPO0007")
        val snap = LedgerSnapshot(ipos = listOf(ipo))
        val found = ImportRowValidator.existingRecord(ImportDataset.IPO, snap, "IPO0007")
        // Record equality includes id, so compare by reference/fields via cast.
        assertEquals(7L, (found as Ipo).id)
        assertNull(ImportRowValidator.existingRecord(ImportDataset.IPO, snap, "IPO0999"))
        assertNull(ImportRowValidator.existingRecord(ImportDataset.IPO, snap, ""))
    }
}
