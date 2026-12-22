package com.ipomanager.app.domain

import com.ipomanager.app.domain.calc.CheckSeverity
import com.ipomanager.app.domain.calc.FinancialEngine
import com.ipomanager.app.domain.calc.ValidationEngine
import com.ipomanager.app.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ValidationEngineTest {

    private fun issues(snapshot: LedgerSnapshot, today: LocalDate = LocalDate.of(2026, 12, 20)) =
        ValidationEngine.validate(FinancialEngine(snapshot, today))

    private fun base() = LedgerSnapshot(
        ipos = listOf(Fixtures.ipo()),
        accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
        applications = listOf(Fixtures.app()),
    )

    @Test
    fun cleanLedgerHasNoIssues() {
        val clean = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.ALLOTTED, 118)),
        )
        assertTrue(issues(clean, LocalDate.of(2026, 12, 17)).none {
            it.severity == CheckSeverity.MISMATCH || it.severity == CheckSeverity.ACTION_REQUIRED
        })
    }

    @Test
    fun duplicateApplicationNumberFlagged() {
        val snap = base().copy(
            applications = listOf(
                Fixtures.app(1, "APP0001", appNo = "12345"),
                Fixtures.app(2, "APP0002", appNo = "12345"),
            )
        )
        assertTrue(issues(snap).any { it.code == "APP_DUPLICATE_NUMBER" && it.severity == CheckSeverity.MISMATCH })
    }

    @Test
    fun selfApplicationWithLinkedFriendFundsFlagged() {
        val snap = base().copy(
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "1000")),
            fundAllocations = listOf(Fixtures.allocation(1, "ALC0001", 1, 1, "1000")),
        )
        val found = issues(snap)
        assertTrue(found.any { it.code == "APP_FRIEND_FUNDS_ON_SELF" })
        assertTrue(found.any { it.code == "ALC_SELF_APPLICATION" })
    }

    @Test
    fun friendApprovedWithoutLinkedFundsNeedsAction() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2, mandate = MandateStatus.APPROVED)
            ),
        )
        val found = issues(snap)
        assertTrue(found.any { it.code == "APP_FRIEND_INSUFFICIENT_FUNDS" && it.severity == CheckSeverity.ACTION_REQUIRED })
    }

    @Test
    fun allocationAboveApplicationAndBalanceFlagged() {
        val snap = base().copy(
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "10000")),
            fundAllocations = listOf(Fixtures.allocation(1, "ALC0001", 1, 1, "20000")),
        )
        val found = issues(snap)
        assertTrue(found.any { it.code == "ALC_EXCEEDS_APPLICATION" })
        assertTrue(found.any { it.code == "ALC_NEGATIVE_FRIEND_BALANCE" })
        assertTrue(found.any { it.code == "POOL_NEGATIVE" })
    }

    @Test
    fun missingSourceTransferIsPending() {
        val snap = base().copy(
            applications = listOf(
                Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2, stage = ApplicationStage.APPLICATION_CONFIRMED)
            ),
            fundAllocations = listOf(Fixtures.allocation(1, "ALC0001", null, 1, "1000")),
        )
        val found = issues(snap)
        assertTrue(found.any { it.code == "ALC_MISSING_SOURCE_TRANSFER" && it.severity == CheckSeverity.PENDING })
    }

    @Test
    fun transferUnusedAndOverAllocated() {
        val snap = base().copy(
            applications = listOf(
                Fixtures.app(method = ApplicationMethod.FRIEND, accountId = 2, stage = ApplicationStage.APPLICATION_CONFIRMED)
            ),
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "10000")),
            fundAllocations = listOf(Fixtures.allocation(1, "ALC0001", 1, 1, "6000")),
        )
        val found = issues(snap)
        assertTrue(found.any { it.code == "TRF_UNUSED_PENDING" })
        val over = snap.copy(
            fundAllocations = listOf(Fixtures.allocation(1, "ALC0001", 1, 1, "12000")),
        )
        assertTrue(issues(over).any { it.code == "TRF_UNUSED_NEGATIVE" && it.severity == CheckSeverity.MISMATCH })
    }

    @Test
    fun transferSenderNotSelfFlagged() {
        val snap = LedgerSnapshot(
            accounts = listOf(Fixtures.friendAccount()),
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "1000", senderId = 2)),
        )
        assertTrue(issues(snap).any { it.code == "TRF_SENDER_NOT_SELF" })
    }

    @Test
    fun allotmentValidationRules() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.ALLOTTED, 0, debitOverride = com.ipomanager.app.domain.money.Money.ZERO)),
        )
        val found = issues(snap, LocalDate.of(2026, 12, 17))
        assertTrue(found.any { it.code == "ALT_MISSING_SHARES" })
        assertTrue(found.any { it.code == "ALT_MISSING_INVESTMENT" })
        val noted = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount()),
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.NOT_ALLOTTED, 5)),
        )
        assertTrue(issues(noted, LocalDate.of(2026, 12, 17)).any { it.code == "ALT_NOT_ALLOTTED_WITH_SHARES" })
    }

    @Test
    fun saleAndCreditValidation() {
        val snap = LedgerSnapshot(
            ipos = listOf(Fixtures.ipo()),
            accounts = listOf(Fixtures.selfAccount(), Fixtures.friendAccount()),
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            allotments = listOf(Fixtures.allotment(1, "ALT0001", 1, AllotmentResult.ALLOTTED, 118)),
            sales = listOf(Fixtures.sale(1, "SAL0001", 1, shares = 50, price = "150", charges = "100")),
            bankCredits = listOf(Fixtures.credit(1, "CRD0001", 1, "8000", accountId = 2)),
        )
        val found = issues(snap, LocalDate.of(2026, 12, 21))
        assertTrue(found.any { it.code == "SAL_CREDITS_EXCEED_NET" && it.severity == CheckSeverity.MISMATCH })
        val partial = snap.copy(bankCredits = listOf(Fixtures.credit(1, "CRD0001", 1, "4000", accountId = 2)))
        val foundPartial = issues(partial, LocalDate.of(2026, 12, 21))
        assertTrue(foundPartial.any { it.code == "SAL_CREDIT_PENDING" && it.severity == CheckSeverity.PENDING })
        assertFalse(foundPartial.any { it.code == "SAL_CREDITS_EXCEED_NET" })
    }

    @Test
    fun returnValidation() {
        val snap = LedgerSnapshot(
            accounts = listOf(Fixtures.selfAccount()),
            fundTransfers = listOf(Fixtures.transfer(1, "TRF0001", "10000")),
            returns = listOf(
                Fixtures.returnRecord(1, "RET0001", "5000", ReturnStatus.RECEIVED, receivedDate = null)
            ),
        )
        val found = issues(snap)
        assertTrue(found.any { it.code == "RET_RECEIVED_WITHOUT_DATE" && it.severity == CheckSeverity.ACTION_REQUIRED })
        val requested = snap.copy(
            returns = listOf(Fixtures.returnRecord(1, "RET0001", "5000", ReturnStatus.REQUESTED))
        )
        assertTrue(issues(requested).any { it.code == "RET_REQUESTED_PENDING" && it.severity == CheckSeverity.PENDING })
    }

    @Test
    fun refundExceedingEligibleIsMismatch() {
        val snap = base().copy(
            applications = listOf(
                Fixtures.app(stage = ApplicationStage.APPLICATION_CONFIRMED, mandate = MandateStatus.APPROVED)
            ),
            refunds = listOf(Fixtures.refund(1, "RFD0001", 1, "20000")),
        )
        val found = issues(snap)
        assertTrue(found.any { it.code == "RFD_EXCEEDS_ELIGIBLE" && it.severity == CheckSeverity.MISMATCH })
        assertTrue(found.any { it.code == "APP_RELEASE_DEBIT_EXCEEDS_COMMITTED" })
    }

    @Test
    fun unknownReferencesFlagged() {
        val snap = LedgerSnapshot(
            applications = listOf(Fixtures.app(ipoId = 99, accountId = 88)),
        )
        val found = issues(snap)
        assertTrue(found.any { it.code == "APP_MISSING_IPO" })
        assertTrue(found.any { it.code == "APP_MISSING_ACCOUNT" })
        assertEquals(CheckSeverity.MISMATCH, found.first { it.code == "APP_MISSING_IPO" }.severity)
    }
}
