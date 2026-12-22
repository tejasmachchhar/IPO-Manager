package com.ipomanager.app.domain

import com.ipomanager.app.domain.calc.*
import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class FinancialEngineTest {

    private fun engine(snapshot: LedgerSnapshot, today: LocalDate = Fixtures.TODAY) =
        FinancialEngine(snapshot, today)

    private fun assertMoney(expected: String, actual: BigDecimal, msg: String = "") {
        assertEquals(msg, Money.of(expected), actual)
    }

    @Test
    fun vectorA_applicationAmount() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(Fixtures.app()),
        )
        val app = engine(snap).applications.single()
        assertEquals(118, app.sharesApplied)
        assertMoney("14986.00", app.applicationAmount)
        assertMoney("127.00", app.ipoPrice!!)
        assertMoney("14986.00", engine(snap).ipos.single().minimumInvestment)
    }

    @Test
    fun vectorB_selfApprovedMandate() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
        )
        val app = engine(snap).applications.single()
        assertMoney("14986.00", app.applicationAmount)
        assertMoney("14986.00", app.mandateAmount)
        assertMoney("14986.00", app.moneyCommitted)
        assertMoney("0.00", app.actualDebit)
        assertMoney("14986.00", app.outstanding)
        assertMoney("14986.00", app.stillBlocked)
        assertMoney("0.00", app.refundPending)
        assertMoney("0.00", app.friendFundsInvested)
        assertEquals(ApplicationStatus.APPLICATION_CONFIRMED, app.status)
    }

    @Test
    fun vectorC_multipleTransfersAllocatedToFriendApp() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2, stage = ApplicationStage.APPLICATION_CONFIRMED)
            ),
            fundTransfers = listOf(
                Fixtures.transfer(1, "TRF0001", "10000"),
                Fixtures.transfer(2, "TRF0002", "10000"),
            ),
            fundAllocations = listOf(
                Fixtures.allocation(1, "ALC0001", 1, 1, "10000"),
                Fixtures.allocation(2, "ALC0002", 2, 1, "4986"),
            ),
        )
        val e = engine(snap)
        val app = e.applications.single()
        assertMoney("14986.00", app.friendFundsLinked)
        assertMoney("14986.00", app.moneyCommitted)
        assertMoney("14986.00", app.stillBlocked)
        val t1 = e.transfers.first { it.transfer.code == "TRF0001" }
        val t2 = e.transfers.first { it.transfer.code == "TRF0002" }
        assertMoney("0.00", t1.unusedFromTransfer)
        assertEquals(TransferStatus.RECONCILED, t1.status)
        assertMoney("5014.00", t2.unusedFromTransfer)
        assertEquals(TransferStatus.PENDING, t2.status)
        assertMoney("5014.00", e.reconciliation().availableForNewIpo)
        assertMoney("0.00", e.reconciliation().unexplainedDifference)
    }

    @Test
    fun vectorD_notAllottedFriendAppRefunded() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2, stage = ApplicationStage.APPLICATION_CONFIRMED)
            ),
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "14986")),
            fundAllocations = listOf(Fixtures.allocation(1, "ALC0001", 1, 1, "14986")),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.NOT_ALLOTTED, 0)),
            refunds = listOf(Fixtures.refund(1, "RFD0001", 1, "14986")),
        )
        val e = engine(snap)
        val app = e.applications.single()
        assertMoney("0.00", app.actualDebit)
        assertMoney("14986.00", app.released)
        assertMoney("0.00", app.outstanding)
        assertMoney("0.00", app.refundPending)
        assertMoney("0.00", app.stillBlocked)
        assertEquals(ApplicationStatus.REFUND_RECEIVED, app.status)
        assertMoney("14986.00", e.reconciliation().availableForNewIpo)
        assertMoney("0.00", e.reconciliation().unexplainedDifference)
        assertEquals(1, snap.fundTransfers.size) // refund never creates a transfer
        assertMoney("14986.00", e.allocations.single().releasedShare)
    }

    @Test
    fun vectorE_proportionalReleaseAcrossAllocations() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo(finalIssuePrice = Money.of("100"), priceMax = Money.of("100"), lotSize = 1)),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2, lots = 150, stage = ApplicationStage.APPLICATION_CONFIRMED)
            ),
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "20000")),
            fundAllocations = listOf(
                Fixtures.allocation(1, "ALC0001", 1, 1, "10000"),
                Fixtures.allocation(2, "ALC0002", 1, 1, "5000"),
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.NOT_ALLOTTED, 0)),
            refunds = listOf(Fixtures.refund(1, "RFD0001", 1, "6000")),
        )
        val e = engine(snap)
        val a1 = e.allocations.first { it.allocation.code == "ALC0001" }
        val a2 = e.allocations.first { it.allocation.code == "ALC0002" }
        assertMoney("4000.00", a1.releasedShare)
        assertMoney("2000.00", a2.releasedShare)
        assertMoney("6000.00", a1.netStillUsed)
        assertMoney("3000.00", a2.netStillUsed)
        assertMoney("11000.00", e.reconciliation().availableForNewIpo)
        assertMoney("9000.00", e.applications.single().refundPending)
        assertMoney("0.00", e.reconciliation().unexplainedDifference)
    }

    @Test
    fun releaseRoundingUsesLargestRemainderAndCodeTieBreak() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo(finalIssuePrice = Money.of("10"), priceMax = Money.of("10"), lotSize = 1)),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2, lots = 3, stage = ApplicationStage.APPLICATION_CONFIRMED)
            ),
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "30")),
            fundAllocations = listOf(
                Fixtures.allocation(1, "ALC0001", 1, 1, "10"),
                Fixtures.allocation(2, "ALC0002", 1, 1, "10"),
                Fixtures.allocation(3, "ALC0003", 1, 1, "10"),
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.NOT_ALLOTTED, 0)),
            refunds = listOf(Fixtures.refund(1, "RFD0001", 1, "1")),
        )
        val e = engine(snap)
        val shares = e.allocations.map { it.allocation.code to it.releasedShare }.toMap()
        assertMoney("0.34", shares.getValue("ALC0001"))
        assertMoney("0.33", shares.getValue("ALC0002"))
        assertMoney("0.33", shares.getValue("ALC0003"))
        assertMoney("1.00", e.allocations.fold(Money.ZERO) { acc, a -> acc + a.releasedShare })
        assertMoney("1.00", e.reconciliation().availableForNewIpo)
    }

    @Test
    fun vectorF_saleCostAndProfit() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo(cmp = Money.of("160"))),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.ALLOTTED, 118)),
            sales = listOf(Fixtures.sale(1, "SAL0001", 1, shares = 50, price = "150", charges = "100")),
        )
        val e = engine(snap, LocalDate.of(2026, 12, 20))
        val app = e.applications.single()
        assertMoney("14986.00", app.actualDebit)
        val sale = e.sales.single()
        assertMoney("7500.00", sale.grossSaleValue)
        assertMoney("7400.00", sale.netSaleAmount)
        assertMoney("6350.00", sale.costOfSharesSold)
        assertMoney("1150.00", sale.grossPnl)
        assertMoney("1050.00", sale.netRealisedPnl)
        assertEquals(68, app.sharesHeld)
        assertMoney("8636.00", app.costOfSharesHeld)
        assertMoney("2244.00", e.ipos.single().unrealisedPnl!!)
        // Formula: Completed requires all allotted shares sold (sharesHeld <= 0)
        assertEquals(ApplicationStatus.ALLOTTED, app.status)

        val noCmp = engine(snap.copy(ipos = listOf(Fixtures.ipo(cmp = null))), LocalDate.of(2026, 12, 20))
        assertNull(noCmp.ipos.single().unrealisedPnl)
    }

    @Test
    fun vectorG_partialBankCredit() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.ALLOTTED, 118)),
            sales = listOf(Fixtures.sale(1, "SAL0001", 1, shares = 50, price = "150", charges = "100")),
            bankCredits = listOf(Fixtures.credit(1, "CRD0001", 1, "4000", accountId = 1)),
        )
        val e = engine(snap, LocalDate.of(2026, 12, 21))
        val sale = e.sales.single()
        assertMoney("4000.00", sale.actuallyCredited)
        assertMoney("3400.00", sale.creditPending)
        assertEquals(CreditStatus.PART_RECEIVED, sale.creditStatus)
        val app = e.applications.single()
        assertMoney("3400.00", app.saleCreditPending)
        // not fully credited: still Allotted (cannot be Completed until credit pending = 0)
        assertEquals(ApplicationStatus.ALLOTTED, app.status)
    }

    @Test
    fun vectorH_returnsRequestedVersusReceived() {
        val base = LedgerSnapshot(
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "20000")),
        )
        val requested = base.copy(returns = listOf(Fixtures.returnRecord(1, "RET0001", "5000", ReturnStatus.REQUESTED)))
        val e1 = engine(requested)
        assertMoney("20000.00", e1.reconciliation().availableForNewIpo)
        assertMoney("5000.00", e1.reconciliation().returnRequestedNotReceived)

        val received = base.copy(
            returns = listOf(
                Fixtures.returnRecord(
                    1, "RET0001", "5000", ReturnStatus.RECEIVED,
                    receivedDate = LocalDate.of(2026, 12, 19),
                )
            )
        )
        val e2 = engine(received)
        assertMoney("15000.00", e2.reconciliation().availableForNewIpo)
        assertMoney("0.00", e2.reconciliation().returnRequestedNotReceived)
        assertMoney("0.00", e2.reconciliation().unexplainedDifference)
    }

    @Test
    fun vectorI_bankCreditToFriendAccountIncreasesFreeBalance() {
        val base = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo(finalIssuePrice = Money.of("100"), priceMax = Money.of("100"), lotSize = 10)),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount(), Fixtures.otherAccount()),
            applications = listOf(
                Fixtures.app(lots = 10, stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.ALLOTTED, 10)),
            sales = listOf(Fixtures.sale(1, "SAL0001", 1, shares = 5, price = "1000", charges = "0")),
        )
        val toFriend = engine(base.copy(bankCredits = listOf(Fixtures.credit(1, "CRD0001", 1, "5000", accountId = 2))))
        assertMoney("5000.00", toFriend.reconciliation().availableForNewIpo)
        assertMoney("5000.00", toFriend.bankCredits.single().creditedToFriend)
        assertMoney("0.00", toFriend.bankCredits.single().creditedToMyOrOther)
        assertMoney("0.00", toFriend.reconciliation().unexplainedDifference)

        val toSelf = engine(base.copy(bankCredits = listOf(Fixtures.credit(1, "CRD0001", 1, "5000", accountId = 1))))
        assertMoney("0.00", toSelf.reconciliation().availableForNewIpo)
        assertMoney("0.00", toSelf.bankCredits.single().creditedToFriend)
        assertMoney("5000.00", toSelf.bankCredits.single().creditedToMyOrOther)

        val toOther = engine(base.copy(bankCredits = listOf(Fixtures.credit(1, "CRD0001", 1, "5000", accountId = 3))))
        assertMoney("0.00", toOther.reconciliation().availableForNewIpo)
        assertMoney("5000.00", toOther.bankCredits.single().creditedToMyOrOther)
    }

    @Test
    fun vectorJ_oversellIsFlaggedByEngineAndValidation() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.ALLOTTED, 118)),
            sales = listOf(
                Fixtures.sale(1, "SAL0001", 1, shares = 100, price = "150", charges = "0", date = LocalDate.of(2026, 12, 19)),
                Fixtures.sale(2, "SAL0002", 1, shares = 25, price = "150", charges = "0", date = LocalDate.of(2026, 12, 20)),
            ),
        )
        val e = engine(snap, LocalDate.of(2026, 12, 21))
        val app = e.applications.single()
        assertEquals(-7, app.sharesHeld)
        assertEquals(-7, e.sales.last().remainingAfter)
        assertEquals(CheckSeverity.MISMATCH, app.rowCheck.severity)
        val issues = ValidationEngine.validate(e)
        assertTrue(issues.any { it.code == "APP_SOLD_EXCEEDS_ALLOTTED" })
        assertTrue(issues.any { it.code == "SAL_EXCEEDS_HELD" })
    }

    @Test
    fun vectorK_fullChainReconcilesToZero() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo(finalIssuePrice = Money.of("100"), priceMax = Money.of("100"), lotSize = 10, listingDate = null)),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(1, "APP0001", 1, 2, ApplicationMethod.FRIEND, 20, ApplicationStage.APPLICATION_CONFIRMED, MandateStatus.APPROVED),
                Fixtures.app(2, "APP0002", 1, 2, ApplicationMethod.FRIEND, 15, ApplicationStage.APPLICATION_CONFIRMED, MandateStatus.APPROVED),
                Fixtures.app(3, "APP0003", 1, 2, ApplicationMethod.FRIEND, 10, ApplicationStage.APPLICATION_CONFIRMED, MandateStatus.APPROVED),
                Fixtures.app(4, "APP0004", 1, 1, ApplicationMethod.SELF, 1, ApplicationStage.APPLICATION_CONFIRMED, MandateStatus.APPROVED),
            ),
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "50000")),
            fundAllocations = listOf(
                Fixtures.allocation(1, "ALC0001", 1, 1, "20000"),
                Fixtures.allocation(2, "ALC0002", 1, 2, "15000"),
                Fixtures.allocation(3, "ALC0003", 1, 3, "10000"),
            ),
            allotments = listOf(
                Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.NOT_ALLOTTED, 0),
                Fixtures.allotment(2, "ALT0002", 2, AllotmentResult.ALLOTTED, 10),
                Fixtures.allotment(3, "ALT0003", 3, AllotmentResult.ALLOTTED, 5),
                Fixtures.allotment(4, "ALT0004", 4, AllotmentResult.ALLOTTED, 10),
            ),
            refunds = listOf(
                Fixtures.refund(1, "RFD0001", 1, "20000", date = LocalDate.of(2026, 12, 17)),
                Fixtures.refund(2, "RFD0002", 2, "5000", date = LocalDate.of(2026, 12, 17)),
                Fixtures.refund(3, "RFD0003", 3, "5000", date = LocalDate.of(2026, 12, 17)),
            ),
            sales = listOf(
                Fixtures.sale(1, "SAL0001", 2, shares = 10, price = "150", charges = "0", date = LocalDate.of(2026, 12, 18)),
                Fixtures.sale(2, "SAL0002", 4, shares = 10, price = "150", charges = "0", date = LocalDate.of(2026, 12, 18)),
            ),
            bankCredits = listOf(
                Fixtures.credit(1, "CRD0001", 1, "1500", accountId = 2, date = LocalDate.of(2026, 12, 19)),
                Fixtures.credit(2, "CRD0002", 2, "1500", accountId = 1, date = LocalDate.of(2026, 12, 19)),
            ),
            returns = listOf(
                Fixtures.returnRecord(
                    1, "RET0001", "3000", ReturnStatus.RECEIVED,
                    receivedDate = LocalDate.of(2026, 12, 20), transferId = 1,
                )
            ),
        )
        val e = engine(snap, LocalDate.of(2026, 12, 21))
        val rec = e.reconciliation()
        assertMoney("50000.00", rec.transferredByMe)
        assertMoney("1500.00", rec.saleProceedsInFriendAccounts)
        assertMoney("51500.00", rec.totalReachedFriend)
        assertMoney("3000.00", rec.returnedToMeActuallyReceived)
        assertMoney("1500.00", rec.investedInAllottedShares)
        assertMoney("0.00", rec.blockedInActiveIpos)
        assertMoney("13500.00", rec.pendingRefundNotReleased)
        assertMoney("33500.00", rec.availableForNewIpo)
        assertMoney("51500.00", rec.totalAccountedFor)
        assertMoney("0.00", rec.unexplainedDifference)
        assertEquals("Reconciled", rec.status)

        val t = e.transfers.single()
        assertMoney("45000.00", t.linkedToApplications)
        assertMoney("30000.00", t.releasedBack)
        assertMoney("3000.00", t.returnedLinked)
        assertMoney("32000.00", t.unusedFromTransfer)
        assertEquals(TransferStatus.PENDING, t.status)

        assertEquals(ApplicationStatus.REFUND_RECEIVED, e.applicationsById[1L]!!.status)
        // Partial refunds leave outstanding balance => Refund Pending
        assertEquals(ApplicationStatus.REFUND_PENDING, e.applicationsById[2L]!!.status)
        assertEquals(ApplicationStatus.REFUND_PENDING, e.applicationsById[3L]!!.status)
        // Self sale fully credited, all shares sold => Completed
        assertEquals(ApplicationStatus.COMPLETED, e.applicationsById[4L]!!.status)
        assertTrue(ValidationEngine.validate(e).none { it.severity == CheckSeverity.MISMATCH })
    }

    @Test
    fun selfRefundDoesNotTouchFriendPool() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.NOT_ALLOTTED, 0)),
            refunds = listOf(Fixtures.refund(1, "RFD0001", 1, "14986")),
        )
        val e = engine(snap)
        assertMoney("0.00", e.reconciliation().availableForNewIpo)
        assertMoney("14986.00", e.applications.single().released)
        assertMoney("0.00", e.applications.single().friendFundsInvested)
    }

    @Test
    fun overridesAndAllotmentDerivedValues() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(
                    stage = ApplicationStage.APPLICATION_CONFIRMED,
                    mandate = MandateStatus.APPROVED,
                    priceOverride = Money.of("120"),
                )
            ),
            allotments = listOf(
                Fixtures.allotment(
                    1, "ALT0001", 1, AllotmentResult.ALLOTTED, 118,
                    priceOverride = Money.of("125"), debitOverride = Money.of("14000"),
                )
            ),
        )
        val e = engine(snap)
        val app = e.applications.single()
        assertMoney("14160.00", app.applicationAmount)
        assertMoney("14000.00", app.actualDebit)
        val alt = e.allotments.single()
        assertMoney("125.00", alt.allotmentPrice)
        assertMoney("14750.00", alt.allotmentAmount)
        assertMoney("14000.00", alt.amountDebited)
        assertMoney("160.00", alt.shouldBeUnblocked)
        assertMoney("160.00", alt.refundStillPending)
        assertMoney("160.00", app.refundPending)
        assertMoney("0.00", app.stillBlocked)
    }

    @Test
    fun applicationStatusPriorityAndIpoStatus() {
        val todayBeforeAllot = LocalDate.of(2026, 12, 15)
        val todayAfterAllot = LocalDate.of(2026, 12, 17)
        val baseIpo = Fixtures.ipo()
        val self = Fixtures.selfAccount()
        // Rejected without any committed money -> Rejected (no refund)
        val rejected = engine(
            LedgerSnapshot(ipos = listOf(baseIpo), accounts = listOf(self), applications = listOf(
                Fixtures.app(stage = ApplicationStage.REJECTED, mandate = MandateStatus.REJECTED)
            )),
            todayAfterAllot,
        ).applications.single()
        assertEquals(ApplicationStatus.REJECTED, rejected.status)
        // Rejected with partial refund -> Refund Pending
        val rejectedRefund = engine(
            LedgerSnapshot(
                ipos = listOf(baseIpo), accounts = listOf(self),
                applications = listOf(Fixtures.app(stage = ApplicationStage.REJECTED, mandate = MandateStatus.APPROVED)),
                refunds = listOf(Fixtures.refund(1, "RFD0001", 1, "1000")),
            ),
            todayAfterAllot,
        ).applications.single()
        assertEquals(ApplicationStatus.REFUND_PENDING, rejectedRefund.status)
        assertMoney("13986.00", rejectedRefund.refundPending)
        // Approved, no result, before allotment date -> stage; after -> Allotment Pending
        val pendingSnap = LedgerSnapshot(
            ipos = listOf(baseIpo), accounts = listOf(self),
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
        )
        assertEquals(ApplicationStatus.APPLICATION_CONFIRMED, engine(pendingSnap, todayBeforeAllot).applications.single().status)
        assertEquals(ApplicationStatus.ALLOTMENT_PENDING, engine(pendingSnap, todayAfterAllot).applications.single().status)
        // Draft stays Draft
        val draft = engine(
            LedgerSnapshot(ipos = listOf(baseIpo), accounts = listOf(self), applications = listOf(Fixtures.app(stage = ApplicationStage.DRAFT))),
            todayAfterAllot,
        ).applications.single()
        assertEquals(ApplicationStatus.DRAFT, draft.status)
        // IPO statuses
        assertEquals(IpoStatus.UPCOMING, engine(LedgerSnapshot(ipos = listOf(baseIpo)), LocalDate.of(2026, 12, 1)).ipos.single().currentStatus)
        assertEquals(IpoStatus.OPEN, engine(LedgerSnapshot(ipos = listOf(baseIpo)), LocalDate.of(2026, 12, 15)).ipos.single().currentStatus)
        assertEquals(IpoStatus.ALLOTMENT_PENDING, engine(pendingSnap.copy(applications = listOf(
            Fixtures.app(stage = ApplicationStage.SUBMITTED)
        )), todayAfterAllot).ipos.single().currentStatus)
        // status override always wins
        val overridden = engine(
            LedgerSnapshot(ipos = listOf(baseIpo.copy(statusOverride = IpoStatus.COMPLETED))),
            LocalDate.of(2026, 12, 1),
        ).ipos.single()
        assertEquals(IpoStatus.COMPLETED, overridden.currentStatus)
    }

    @Test
    fun ipoStatusCompletedWhenSoldAndCredited() {
        val ipo = Fixtures.ipo(
            finalIssuePrice = Money.of("100"), priceMax = Money.of("100"), lotSize = 10,
            openDate = LocalDate.of(2026, 12, 1), closeDate = LocalDate.of(2026, 12, 5),
            allotmentDate = LocalDate.of(2026, 12, 6), listingDate = LocalDate.of(2026, 12, 10),
        )
        val snap = LedgerSnapshot(
            ipos = listOf(ipo),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(lots = 1, date = LocalDate.of(2026, 12, 2), stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.ALLOTTED, 10, date = LocalDate.of(2026, 12, 6))),
            sales = listOf(Fixtures.sale(1, "SAL0001", 1, shares = 10, price = "150", charges = "0", date = LocalDate.of(2026, 12, 11))),
            bankCredits = listOf(Fixtures.credit(1, "CRD0001", 1, "1500", accountId = 1, date = LocalDate.of(2026, 12, 12))),
        )
        val e = engine(snap, LocalDate.of(2026, 12, 15))
        assertEquals(IpoStatus.COMPLETED, e.ipos.single().currentStatus)
        assertEquals(ApplicationStatus.COMPLETED, e.applications.single().status)
        val sale = e.sales.single()
        assertMoney("500.00", sale.netRealisedPnl) // 1500 - cost 1000
    }

    @Test
    fun financialYearBoundaries() {
        assertEquals("FY 2025-26", FinancialCalendar.financialYear(LocalDate.of(2026, 3, 31)))
        assertEquals("FY 2026-27", FinancialCalendar.financialYear(LocalDate.of(2026, 4, 1)))
        assertEquals("FY 2026-27", FinancialCalendar.financialYear(LocalDate.of(2026, 12, 20)))
        assertEquals("Jan", FinancialCalendar.monthLabel(LocalDate.of(2026, 1, 5)))
        assertEquals("Apr", FinancialCalendar.monthLabel(LocalDate.of(2026, 4, 1)))
    }

    @Test
    fun dashboardAndReports() {
        val snap = LedgerSnapshot(
            ipos = listOf(
                Fixtures.ipo(id = 1, code = "IPO0001", name = "Alpha", finalIssuePrice = Money.of("100"), priceMax = Money.of("100"), lotSize = 1, listingDate = null),
                Fixtures.ipo(id = 2, code = "IPO0002", name = "Beta", finalIssuePrice = Money.of("200"), priceMax = Money.of("200"), lotSize = 5, listingDate = null, ipoType = IpoType.SME),
            ),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(1, "APP0001", 1, 1, ApplicationMethod.SELF, 10, ApplicationStage.APPLICATION_CONFIRMED, MandateStatus.APPROVED, date = LocalDate.of(2026, 5, 10)),
                Fixtures.app(2, "APP0002", 1, 2, ApplicationMethod.FRIEND, 10, ApplicationStage.APPLICATION_CONFIRMED, MandateStatus.APPROVED, date = LocalDate.of(2026, 5, 11)),
                Fixtures.app(3, "APP0003", 2, 1, ApplicationMethod.SELF, 2, ApplicationStage.DRAFT, MandateStatus.PENDING, date = LocalDate.of(2026, 6, 1)),
            ),
            allotments = listOf(
                Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.ALLOTTED, 10),
                Fixtures.allotment(2, "ALT0002", 2, AllotmentResult.ALLOTTED, 10),
            ),
        )
        val e = engine(snap, LocalDate.of(2026, 6, 2))
        val all = e.dashboard()
        assertEquals(2, all.totalIposTracked)
        assertEquals(2, all.totalApplications) // excludes draft
        assertEquals(0, all.activeApplications) // both have results
        assertEquals(1, all.iposAllotted) // distinct IPO with an allotted app
        // Workbook E8 sums Application Amount of all filtered apps (drafts included unless filtered out)
        assertMoney("4000.00", all.totalIpoInvestment)
        val may = e.dashboard(DashboardFilter(financialYear = "FY 2026-27", month = "May"))
        assertEquals(2, may.totalApplications)
        assertMoney("2000.00", may.totalIpoInvestment)
        val onlyAlpha = e.dashboard(DashboardFilter(ipoCode = "IPO0001"))
        assertEquals(2, onlyAlpha.totalApplications)
        val friendOnly = e.dashboard(DashboardFilter(method = ApplicationMethod.FRIEND))
        assertEquals(1, friendOnly.totalApplications)
        assertMoney("1000.00", friendOnly.totalIpoInvestment)
        // reports
        val ipoReports = e.ipos
        assertEquals(2, ipoReports.size)
        val alpha = ipoReports.first { it.ipo.code == "IPO0001" }
        assertEquals(2, alpha.applications)
        assertEquals(2, alpha.successfulApps)
        assertMoney("2000.00", alpha.allotmentInvestment)
        assertMoney("100.00", alpha.minimumInvestment)
        val accountRows = e.accountReports()
        assertEquals(2, accountRows.size)
        val selfRow = accountRows.first { it.account.ownerType == OwnerType.SELF }
        assertEquals(1, selfRow.applications)
        assertMoney("1000.00", selfRow.investment)
        assertMoney("1000.00", selfRow.actualDebit)
        val history = e.history(HistoryFilter(financialYear = "FY 2026-27"))
        assertEquals(3, history.size)
    }

    @Test
    fun monthlyPnlUsesAllotmentAndSaleDates() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo(finalIssuePrice = Money.of("100"), priceMax = Money.of("100"), lotSize = 10, listingDate = null)),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(lots = 10, stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.ALLOTTED, 10, date = LocalDate.of(2026, 5, 10))),
            sales = listOf(Fixtures.sale(1, "SAL0001", 1, shares = 5, price = "150", charges = "0", date = LocalDate.of(2026, 6, 5))),
            bankCredits = listOf(Fixtures.credit(1, "CRD0001", 1, "750", accountId = 1, date = LocalDate.of(2026, 6, 6))),
        )
        val e = engine(snap, LocalDate.of(2026, 6, 7))
        val pnl = e.profitAndLoss(2026)
        assertEquals("FY 2026-27", pnl.fyLabel)
        assertEquals(12, pnl.rows.size)
        val may = pnl.rows.first { it.monthLabel == "May" }
        assertMoney("1000.00", may.investment)
        assertMoney("0.00", may.netSaleValue)
        val june = pnl.rows.first { it.monthLabel == "Jun" }
        assertMoney("0.00", june.investment)
        assertMoney("750.00", june.netSaleValue)
        assertMoney("500.00", june.costOfSharesSold)
        assertMoney("250.00", june.netRealisedPnl)
        assertMoney("750.00", june.bankCredits)
        assertMoney("1000.00", pnl.totalInvestment)
        val all = e.allTimeSummary()
        assertEquals(5, all.sharesStillHeld)
        assertMoney("750.00", all.netSaleProceedsExpected)
        assertMoney("500.00", all.costOfSharesStillHeld)
        assertMoney("250.00", all.netRealisedPnl)
    }

    @Test
    fun freeBalanceThatDayRespectsDates() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo(finalIssuePrice = Money.of("100"), priceMax = Money.of("100"), lotSize = 1)),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2, lots = 10, date = LocalDate.of(2026, 12, 5), stage = ApplicationStage.APPLICATION_CONFIRMED)
            ),
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "20000", date = LocalDate.of(2026, 12, 1))),
            fundAllocations = listOf(
                Fixtures.allocation(1, "ALC0001", 1, 1, "6000", date = LocalDate.of(2026, 12, 2)),
                Fixtures.allocation(2, "ALC0002", 1, 1, "6000", date = LocalDate.of(2026, 12, 10)),
            ),
        )
        val e = engine(snap)
        val a1 = e.allocations.first { it.allocation.code == "ALC0001" }
        val a2 = e.allocations.first { it.allocation.code == "ALC0002" }
        assertMoney("14000.00", a1.freeBalanceThatDay)
        assertMoney("8000.00", a2.freeBalanceThatDay)
    }

    @Test
    fun transferWithReleaseAndLinkedReturnReconciles() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2, stage = ApplicationStage.APPLICATION_CONFIRMED)
            ),
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "14986")),
            fundAllocations = listOf(Fixtures.allocation(1, "ALC0001", 1, 1, "14986")),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.NOT_ALLOTTED, 0)),
            refunds = listOf(Fixtures.refund(1, "RFD0001", 1, "14986")),
            returns = listOf(
                Fixtures.returnRecord(1, "RET0001", "14986", ReturnStatus.RECEIVED, receivedDate = LocalDate.of(2026, 12, 18), transferId = 1)
            ),
        )
        val e = engine(snap, LocalDate.of(2026, 12, 19))
        val t = e.transfers.single()
        assertMoney("0.00", t.unusedFromTransfer)
        assertEquals(TransferStatus.RECONCILED, t.status)
        assertMoney("0.00", e.reconciliation().availableForNewIpo)
        assertMoney("0.00", e.reconciliation().unexplainedDifference)
        assertEquals("Reconciled", e.reconciliation().status)
    }

    @Test
    fun historyAwaitedAndResultFilters() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(1, "APP0001", stage = ApplicationStage.SUBMITTED),
                Fixtures.app(2, "APP0002", stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED),
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 2, AllotmentResult.NOT_ALLOTTED, 0)),
        )
        val e = engine(snap)
        assertEquals(1, e.history(HistoryFilter(result = "Awaited")).size)
        assertEquals(1, e.history(HistoryFilter(result = "Not Allotted")).size)
        assertEquals(0, e.history(HistoryFilter(result = "Allotted")).size)
    }
}
