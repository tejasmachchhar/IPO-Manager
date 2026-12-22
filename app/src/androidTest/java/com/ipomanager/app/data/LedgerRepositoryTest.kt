package com.ipomanager.app.data

import android.database.sqlite.SQLiteException
import androidx.room.RoomDatabase
import com.ipomanager.app.data.local.AppDatabase
import com.ipomanager.app.data.repository.DependencyBlockedException
import com.ipomanager.app.data.repository.LedgerRepository
import com.ipomanager.app.data.repository.OverrideRequiredException
import com.ipomanager.app.data.repository.ValidationException
import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class LedgerRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: LedgerRepository
    private var now = 1_767_000_000_000L

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.buildInMemory(context)
        repo = LedgerRepository(db) { now }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedMasters(): Pair<Ipo, Pair<Account, Account>> {
        val ipo = repo.createIpo(
            Ipo(
                code = "", name = "Alpha IPO", ipoType = IpoType.MAINBOARD,
                openDate = LocalDate.of(2026, 12, 1), closeDate = LocalDate.of(2026, 12, 5),
                allotmentDate = LocalDate.of(2026, 12, 6), listingDate = LocalDate.of(2026, 12, 10),
                priceMin = Money.of("90"), priceMax = Money.of("100"), finalIssuePrice = Money.of("100"),
                lotSize = 10,
            )
        )
        val self = repo.createAccount(
            Account(code = "", holderName = "Me", ownerType = OwnerType.SELF, nickname = "Self")
        )
        val friend = repo.createAccount(
            Account(code = "", holderName = "Friend", ownerType = OwnerType.FRIEND, nickname = "Friend")
        )
        return ipo to (self to friend)
    }

    private fun appDraft(
        ipoId: Long,
        accountId: Long,
        method: ApplicationMethod = ApplicationMethod.FRIEND,
        lots: Int = 10,
        stage: ApplicationStage = ApplicationStage.APPLICATION_CONFIRMED,
        mandate: MandateStatus = MandateStatus.APPROVED,
        appNo: String? = null,
    ) = Application(
        code = "", ipoId = ipoId, applicationDate = LocalDate.of(2026, 12, 2),
        accountId = accountId, applicationMethod = method, lots = lots,
        applicationStage = stage, mandateStatus = mandate, applicationNumber = appNo,
    )

    @Test
    fun createsSequentialCodesAndAuditTrail() = runBlocking {
        val (ipo, accounts) = seedMasters()
        val (self, friend) = accounts
        assertEquals("IPO0001", ipo.code)
        assertEquals("ACC0001", self.code)
        assertEquals("ACC0002", friend.code)

        now += 1000
        val updated = repo.updateIpo(ipo.copy(name = "Alpha IPO Ltd"))
        assertEquals("IPO0001", updated.code)
        assertEquals("Alpha IPO Ltd", updated.name)
        assertEquals(ipo.createdAt, updated.createdAt)
        assertEquals(now, updated.updatedAt)

        val audit = repo.readAudit()
        assertEquals(listOf("UPDATED", "CREATED", "CREATED", "CREATED"), audit.map { it.action })
        assertTrue(audit.all { it.entityType == "IPO" || it.entityType == "ACCOUNT" })
        val updateEntry = audit.first()
        assertEquals("IPO0001", updateEntry.recordCode)
        assertNotNull(updateEntry.previousValues)
        assertNotNull(updateEntry.newValues)
        assertTrue(updateEntry.previousValues!!.contains("Alpha IPO"))
        assertTrue(updateEntry.newValues!!.contains("Alpha IPO Ltd"))

        // sequence must not be reused by archive/restore
        repo.archiveIpo(ipo.id)
        val nextIpo = repo.createIpo(
            Ipo(code = "", name = "Beta", ipoType = IpoType.SME, priceMax = Money.of("50"), lotSize = 1)
        )
        assertEquals("IPO0002", nextIpo.code)
        repo.restoreIpo(ipo.id)
        assertTrue(repo.readAudit().any { it.action == "ARCHIVED" && it.recordCode == "IPO0001" })
        assertTrue(repo.readAudit().any { it.action == "RESTORED" && it.recordCode == "IPO0001" })

        // import/restore can only advance, never decrease
        repo.advanceSequence("IPO", 9)
        val tenth = repo.createIpo(
            Ipo(code = "", name = "Tenth", ipoType = IpoType.MAINBOARD, priceMax = Money.of("10"), lotSize = 1)
        )
        assertEquals("IPO0010", tenth.code)
        repo.advanceSequence("IPO", 5)
        val eleventh = repo.createIpo(
            Ipo(code = "", name = "Eleventh", ipoType = IpoType.MAINBOARD, priceMax = Money.of("10"), lotSize = 1)
        )
        assertEquals("IPO0011", eleventh.code)
    }

    @Test
    fun auditLogsAreAppendOnly() = runBlocking {
        seedMasters()
        assertTrue(repo.readAudit().isNotEmpty())
        try {
            db.openHelper.writableDatabase.execSQL("DELETE FROM audit_logs")
            fail("Expected append-only trigger to reject DELETE")
        } catch (expected: SQLiteException) {
            assertTrue(expected.message.orEmpty().contains("append-only"))
        }
        try {
            db.openHelper.writableDatabase.execSQL("UPDATE audit_logs SET reason = 'tamper'")
            fail("Expected append-only trigger to reject UPDATE")
        } catch (expected: SQLiteException) {
            assertTrue(expected.message.orEmpty().contains("append-only"))
        }
        assertTrue(repo.readAudit().isNotEmpty())
    }

    @Test
    fun applicationValidationAndArchiveDependencyBlocks() = runBlocking {
        val (ipo, accounts) = seedMasters()
        val self = accounts.first

        val app = repo.createApplication(appDraft(ipo.id, self.id, ApplicationMethod.SELF, appNo = "APP-NO-1"))
        assertEquals("APP0001", app.code)

        expectValidation("Duplicate application number") {
            repo.createApplication(appDraft(ipo.id, self.id, ApplicationMethod.SELF, appNo = " APP-NO-1 "))
        }
        expectValidation("at least 1") {
            repo.createApplication(appDraft(ipo.id, self.id, ApplicationMethod.SELF, lots = 0))
        }
        // draft with zero lots is permitted
        val draft = repo.createApplication(
            appDraft(ipo.id, self.id, ApplicationMethod.SELF, lots = 0, stage = ApplicationStage.DRAFT, mandate = MandateStatus.PENDING)
        )
        assertTrue(draft.applicationStage == ApplicationStage.DRAFT)

        expectBlocked("IPO") { repo.archiveIpo(ipo.id) }
        expectBlocked("Account") { repo.archiveAccount(self.id) }

        // Archived records are excluded from the live snapshot flow.
        val snapshot = repo.observeSnapshot().first()
        assertEquals(1, snapshot.ipos.size)
        assertEquals(2, snapshot.accounts.size)
        assertEquals(2, snapshot.applications.size)
    }

    @Test
    fun allocationAndRefundOverridesRequireReasonAndAreAudited() = runBlocking {
        val (ipo, accounts) = seedMasters()
        val (self, friend) = accounts
        // lot size 10 x 1 lot x price 100 => application amount 1000
        val selfApp = repo.createApplication(appDraft(ipo.id, self.id, ApplicationMethod.SELF, lots = 1))
        val friendApp = repo.createApplication(appDraft(ipo.id, friend.id, ApplicationMethod.FRIEND, lots = 1))
        val transfer = repo.createTransfer(
            FundTransfer(
                code = "", transactionDate = LocalDate.of(2026, 12, 1), amount = Money.of("5000"),
                senderAccountId = self.id, receiver = "Friend",
            )
        )
        assertEquals("TRF0001", transfer.code)

        // Self application allocation needs explicit override.
        expectOverride {
            repo.createAllocation(
                FundAllocation(
                    code = "", transferId = transfer.id, applicationId = selfApp.id,
                    amountUsed = Money.of("500"), utilizationDate = LocalDate.of(2026, 12, 2),
                )
            )
        }
        val selfAlloc = repo.createAllocation(
            FundAllocation(
                code = "", transferId = transfer.id, applicationId = selfApp.id,
                amountUsed = Money.of("500"), utilizationDate = LocalDate.of(2026, 12, 2),
            ),
            overrideReason = "Legacy self funding",
        )
        val overrideAudit = repo.readAudit().first()
        assertEquals("OVERRIDE", overrideAudit.action)
        assertEquals("Legacy self funding", overrideAudit.reason)
        assertTrue(overrideAudit.newValues!!.contains("Legacy self funding"))

        // Over application amount (friend app amount = 1000) requires override.
        repo.createAllocation(
            FundAllocation(
                code = "", transferId = transfer.id, applicationId = friendApp.id,
                amountUsed = Money.of("800"), utilizationDate = LocalDate.of(2026, 12, 2),
            )
        )
        expectOverride {
            repo.createAllocation(
                FundAllocation(
                    code = "", transferId = transfer.id, applicationId = friendApp.id,
                    amountUsed = Money.of("300"), utilizationDate = LocalDate.of(2026, 12, 2),
                )
            )
        }
        repo.createAllocation(
            FundAllocation(
                code = "", transferId = transfer.id, applicationId = friendApp.id,
                amountUsed = Money.of("300"), utilizationDate = LocalDate.of(2026, 12, 2),
            ),
            overrideReason = "Over-linked for test",
        )

        // Over source transfer amount needs override (transfer 5000, used 500+800+300=1600).
        val bigTransfer = repo.createTransfer(
            FundTransfer(
                code = "", transactionDate = LocalDate.of(2026, 12, 1), amount = Money.of("100"),
                senderAccountId = self.id, receiver = "Friend",
            )
        )
        expectOverride {
            repo.createAllocation(
                FundAllocation(
                    code = "", transferId = bigTransfer.id, applicationId = friendApp.id,
                    amountUsed = Money.of("200"), utilizationDate = LocalDate.of(2026, 12, 3),
                )
            )
        }

        // Refund above eligible (friend app linked = 1100, debit = 0) requires override.
        expectOverride {
            repo.createRefund(
                Refund(
                    code = "", applicationId = friendApp.id, refundDate = LocalDate.of(2026, 12, 4),
                    amountReleased = Money.of("1200"), releasedToAccountId = self.id,
                )
            )
        }
        val refund = repo.createRefund(
            Refund(
                code = "", applicationId = friendApp.id, refundDate = LocalDate.of(2026, 12, 4),
                amountReleased = Money.of("1200"), releasedToAccountId = self.id,
            ),
            overrideReason = "Manual over-refund",
        )
        assertEquals("RFD0001", refund.code)
        assertEquals("OVERRIDE", repo.readAudit().first().action)
    }

    @Test
    fun allocationUnattributedAllowedAndAudited() = runBlocking {
        val (ipo, accounts) = seedMasters()
        val friend = accounts.second
        val app = repo.createApplication(appDraft(ipo.id, friend.id, ApplicationMethod.FRIEND))
        val alloc = repo.createAllocation(
            FundAllocation(
                code = "", transferId = null, applicationId = app.id,
                amountUsed = Money.of("250"), utilizationDate = LocalDate.of(2026, 12, 2),
            )
        )
        assertEquals("ALC0001", alloc.code)
        assertNull(alloc.transferId)
        assertTrue(repo.readAudit().any { it.entityType == "FUND_ALLOCATION" && it.recordCode == "ALC0001" })
    }

    @Test
    fun allotmentSaleCreditHardBlocksAndDependencyOrder() = runBlocking {
        val (ipo, accounts) = seedMasters()
        val (self, friend) = accounts
        val friendApp = repo.createApplication(appDraft(ipo.id, friend.id))
        val selfApp = repo.createApplication(appDraft(ipo.id, self.id, ApplicationMethod.SELF))

        val alt = repo.createAllotment(
            Allotment(
                code = "", applicationId = friendApp.id,
                allotmentDate = LocalDate.of(2026, 12, 6),
                result = AllotmentResult.ALLOTTED, sharesAllotted = 100,
            )
        )
        assertEquals("ALT0001", alt.code)
        expectValidation("already exists") {
            repo.createAllotment(
                Allotment(
                    code = "", applicationId = friendApp.id,
                    allotmentDate = LocalDate.of(2026, 12, 6),
                    result = AllotmentResult.ALLOTTED, sharesAllotted = 100,
                )
            )
        }
        expectValidation("exceed shares applied") {
            repo.createAllotment(
                Allotment(
                    code = "", applicationId = selfApp.id,
                    allotmentDate = LocalDate.of(2026, 12, 6),
                    result = AllotmentResult.ALLOTTED, sharesAllotted = 101,
                )
            )
        }
        expectValidation("greater than 0") {
            repo.createAllotment(
                Allotment(
                    code = "", applicationId = selfApp.id,
                    allotmentDate = LocalDate.of(2026, 12, 6),
                    result = AllotmentResult.ALLOTTED, sharesAllotted = 0,
                )
            )
        }
        // NOT_ALLOTTED always stores zero shares (normalised)
        val notAllotted = repo.createAllotment(
            Allotment(
                code = "", applicationId = selfApp.id,
                allotmentDate = LocalDate.of(2026, 12, 6),
                result = AllotmentResult.NOT_ALLOTTED, sharesAllotted = 5,
            )
        )
        assertEquals(0, notAllotted.sharesAllotted)
        assertEquals("ALT0002", notAllotted.code)

        expectValidation("can only be sold") {
            repo.createSale(
                Sale(
                    code = "", applicationId = selfApp.id, saleDate = LocalDate.of(2026, 12, 11),
                    sharesSold = 10, sellingPrice = Money.of("120"), charges = Money.ZERO,
                )
            )
        }
        val sale = repo.createSale(
            Sale(
                code = "", applicationId = friendApp.id, saleDate = LocalDate.of(2026, 12, 11),
                sharesSold = 50, sellingPrice = Money.of("120"), charges = Money.of("10"),
            )
        )
        assertEquals("SAL0001", sale.code)
        expectValidation("exceed shares held") {
            repo.createSale(
                Sale(
                    code = "", applicationId = friendApp.id, saleDate = LocalDate.of(2026, 12, 12),
                    sharesSold = 51, sellingPrice = Money.of("120"), charges = Money.ZERO,
                )
            )
        }
        expectValidation("Cannot switch to Not Allotted") {
            repo.updateAllotment(alt.copy(result = AllotmentResult.NOT_ALLOTTED, sharesAllotted = 0))
        }
        expectValidation("cannot be less than already sold") {
            repo.updateAllotment(alt.copy(sharesAllotted = 40))
        }
        expectBlocked("Allotment") { repo.deleteAllotment(alt.id) }

        val credit1 = repo.createBankCredit(
            BankCredit(
                code = "", saleId = sale.id, creditDate = LocalDate.of(2026, 12, 12),
                amountCredited = Money.of("5000"), accountId = friend.id,
            )
        )
        assertEquals("CRD0001", credit1.code)
        expectValidation("cannot exceed net sale") {
            repo.createBankCredit(
                BankCredit(
                    code = "", saleId = sale.id, creditDate = LocalDate.of(2026, 12, 12),
                    amountCredited = Money.of("1000"), accountId = friend.id,
                )
            )
        }
        val credit2 = repo.createBankCredit(
            BankCredit(
                code = "", saleId = sale.id, creditDate = LocalDate.of(2026, 12, 13),
                amountCredited = Money.of("990"), accountId = friend.id,
            )
        )
        assertEquals("CRD0002", credit2.code)

        expectBlocked("Sale") { repo.archiveSale(sale.id) }
        repo.archiveBankCredit(credit1.id)
        repo.archiveBankCredit(credit2.id)
        repo.archiveSale(sale.id)

        expectBlocked("Application") { repo.archiveApplication(friendApp.id) }
        expectBlocked("Account") { repo.archiveAccount(friend.id) }
        repo.deleteAllotment(alt.id)
        repo.archiveApplication(friendApp.id)
        repo.restoreApplication(friendApp.id)
        // The Not Allotted application still has its own allotment and is blocked.
        expectBlocked("Application") { repo.archiveApplication(selfApp.id) }
        repo.deleteAllotment(notAllotted.id)
        repo.archiveApplication(selfApp.id)
        assertEquals(2, repo.readAudit().count { it.action == "DELETED" && it.entityType == "ALLOTMENT" })

        val snapshot = repo.observeSnapshot().first()
        assertEquals(0, snapshot.sales.size) // archived sale excluded
        assertEquals(0, snapshot.bankCredits.size) // archived credits excluded
        assertTrue(snapshot.allotments.isEmpty()) // hard-deleted
    }

    @Test
    fun returnValidationAndArchiveBlockers() = runBlocking {
        val (ipo, accounts) = seedMasters()
        val (self, friend) = accounts
        val app = repo.createApplication(appDraft(ipo.id, friend.id))
        val transfer = repo.createTransfer(
            FundTransfer(
                code = "", transactionDate = LocalDate.of(2026, 12, 1), amount = Money.of("1000"),
                senderAccountId = self.id, receiver = "Friend",
            )
        )
        val alloc = repo.createAllocation(
            FundAllocation(
                code = "", transferId = transfer.id, applicationId = app.id,
                amountUsed = Money.of("400"), utilizationDate = LocalDate.of(2026, 12, 2),
            )
        )
        val requested = repo.createReturn(
            ReturnRecord(
                code = "", requestDate = LocalDate.of(2026, 12, 3), amount = Money.of("100"),
                status = ReturnStatus.REQUESTED,
            )
        )
        assertEquals("RET0001", requested.code)
        assertNull(requested.receivedDate)

        expectValidation("Received date is required") {
            repo.createReturn(
                ReturnRecord(
                    code = "", requestDate = LocalDate.of(2026, 12, 3), amount = Money.of("100"),
                    status = ReturnStatus.RECEIVED, receivedDate = null,
                )
            )
        }
        // Workbook: received-in account is optional
        val received = repo.createReturn(
            ReturnRecord(
                code = "", requestDate = LocalDate.of(2026, 12, 3), amount = Money.of("100"),
                status = ReturnStatus.RECEIVED, receivedDate = LocalDate.of(2026, 12, 4),
                transferId = transfer.id, receivedInAccountId = null,
            )
        )
        assertEquals("RET0002", received.code)
        assertNull(received.receivedInAccountId)

        expectBlocked("Fund transfer") { repo.archiveTransfer(transfer.id) }
        repo.archiveAllocation(alloc.id)
        expectBlocked("Fund transfer") { repo.archiveTransfer(transfer.id) }
        repo.archiveReturn(received.id)
        // Requested return does not block transfer archive; archived return excluded.
        repo.archiveTransfer(transfer.id)
        expectValidation("Cannot update an archived") { repo.updateTransfer(transfer.copy(amount = Money.of("900"))) }
        repo.restoreTransfer(transfer.id)

        // Archived records are invisible in snapshot
        val snapshot = repo.observeSnapshot().first()
        assertEquals(1, snapshot.fundTransfers.size)
        assertEquals(0, snapshot.fundAllocations.size)
        assertEquals(1, snapshot.returns.size) // only REQUESTED remains active
    }

    @Test
    fun seededLookupsCanBeExtendedWithoutDuplicates() = runBlocking {
        val categories = repo.activeLookupValues("CATEGORY")
        assertEquals(listOf("Retail", "HNI", "SHNI", "BHNI", "Other"), categories.map { it.value })
        expectValidation("already exists") { repo.addLookupValue("CATEGORY", "Retail") }
        val added = repo.addLookupValue("CATEGORY", "Employee")
        assertEquals("Employee", added.value)
        assertTrue(repo.activeLookupValues("CATEGORY").any { it.value == "Employee" })
        repo.setLookupActive(added.id, false)
        assertFalse(repo.activeLookupValues("CATEGORY").any { it.value == "Employee" })
    }

    private suspend fun expectValidation(fragment: String, block: suspend () -> Unit) {
        try {
            block()
            fail("Expected ValidationException containing '$fragment'")
        } catch (e: ValidationException) {
            assertTrue("Message was '${e.message}'", e.message.orEmpty().contains(fragment, ignoreCase = true))
        }
    }

    private suspend fun expectOverride(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected OverrideRequiredException")
        } catch (e: OverrideRequiredException) {
            assertTrue(e.message.orEmpty().contains("Override required"))
        }
    }

    private suspend fun expectBlocked(type: String, block: suspend () -> Unit) {
        try {
            block()
            fail("Expected DependencyBlockedException for $type")
        } catch (e: DependencyBlockedException) {
            assertEquals(type, e.recordType)
            assertTrue(e.blockers.isNotEmpty())
        }
    }
}
