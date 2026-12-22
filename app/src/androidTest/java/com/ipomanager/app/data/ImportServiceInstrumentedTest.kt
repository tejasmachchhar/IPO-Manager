package com.ipomanager.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ipomanager.app.data.csv.Csv
import com.ipomanager.app.data.csv.ImportDataset
import com.ipomanager.app.data.csv.ImportService
import com.ipomanager.app.data.local.AppDatabase
import com.ipomanager.app.data.repository.LedgerRepository
import com.ipomanager.app.domain.model.Account
import com.ipomanager.app.domain.model.Allotment
import com.ipomanager.app.domain.model.AllotmentResult
import com.ipomanager.app.domain.model.Application
import com.ipomanager.app.domain.model.ApplicationMethod
import com.ipomanager.app.domain.model.ApplicationStage
import com.ipomanager.app.domain.model.Ipo
import com.ipomanager.app.domain.model.IpoType
import com.ipomanager.app.domain.model.MandateStatus
import com.ipomanager.app.domain.model.OwnerType
import com.ipomanager.app.domain.money.Money
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class ImportServiceInstrumentedTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: LedgerRepository
    private lateinit var service: ImportService
    private var now = 1_767_000_000_000L

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.buildInMemory(context)
        repo = LedgerRepository(db) { now }
        service = ImportService(db, repo) { now }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun seedFriendApplication(): Pair<Ipo, Application> = runBlocking {
        val ipo = repo.createIpo(
            Ipo(
                code = "", name = "Import IPO", ipoType = IpoType.MAINBOARD,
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
        val app = repo.createApplication(
            Application(
                code = "", ipoId = ipo.id, applicationDate = LocalDate.of(2026, 12, 2),
                accountId = friend.id, applicationMethod = ApplicationMethod.FRIEND,
                lots = 1, applicationStage = ApplicationStage.APPLICATION_CONFIRMED,
                mandateStatus = MandateStatus.APPROVED,
            )
        )
        ipo to app
    }

    @Test
    fun allotmentUpdateByCodeWorksAndDuplicateAllotmentIsError() = runBlocking {
        val (_, app) = seedFriendApplication()
        repo.createAllotment(
            Allotment(
                code = "", applicationId = app.id, allotmentDate = LocalDate.of(2026, 12, 6),
                result = AllotmentResult.ALLOTTED, sharesAllotted = 10,
            )
        )

        val updateCsv = Csv.serialize(
            ImportDataset.ALLOTMENT.headers,
            listOf(listOf("ALT0001", "APP0001", "2026-12-06", "ALLOTTED", "8", "", "", "updated via csv")),
        )
        // Updates are skipped unless explicitly enabled.
        val skipPreview = service.preview(ImportDataset.ALLOTMENT, updateCsv, updateDuplicates = false)
        assertEquals(1, skipPreview.skipCount)
        assertEquals(0, skipPreview.errorCount)

        val preview = service.preview(ImportDataset.ALLOTMENT, updateCsv, updateDuplicates = true)
        assertEquals(1, preview.updateCount)
        assertEquals(0, preview.errorCount)
        val result = service.apply(preview, updateDuplicates = true)
        assertEquals(1, result.imported)
        assertEquals(8, repo.readAllSnapshot().allotments.single().sharesAllotted)
        assertTrue(repo.readAudit().any { it.action == "IMPORT" && it.entityType == "CSV_IMPORT" })

        // A new code cannot create a second allotment for the same application.
        val duplicateCsv = Csv.serialize(
            ImportDataset.ALLOTMENT.headers,
            listOf(listOf("ALT0009", "APP0001", "2026-12-06", "ALLOTTED", "8", "", "", "")),
        )
        val duplicatePreview = service.preview(ImportDataset.ALLOTMENT, duplicateCsv, updateDuplicates = false)
        assertEquals(0, duplicatePreview.newCount)
        assertEquals(1, duplicatePreview.errorCount)
        assertTrue(duplicatePreview.rows.single().messages.any { it.contains("already exists") })
        val skipped = service.apply(duplicatePreview, updateDuplicates = false)
        assertEquals(0, skipped.imported)
        assertEquals(1, skipped.failed)
        assertEquals(1, repo.readAllSnapshot().allotments.size)
    }

    @Test
    fun warningRowImportsAfterConfirmationAndErrorRowNeverImports() = runBlocking {
        seedFriendApplication()

        // Application amount is 1 lot x 10 shares x 100 = 1000; 1500 is a warning.
        val warningCsv = Csv.serialize(
            ImportDataset.FUND_ALLOCATION.headers,
            listOf(listOf("", "", "APP0001", "1500", "2026-12-02", "over application amount")),
        )
        val warningPreview = service.preview(ImportDataset.FUND_ALLOCATION, warningCsv, updateDuplicates = false)
        assertEquals(1, warningPreview.warningCount)
        assertEquals(0, warningPreview.errorCount)
        assertTrue(warningPreview.rows.single().messages.any { it.contains("exceed the application amount") })
        val warningResult = service.apply(warningPreview, updateDuplicates = false)
        assertEquals(1, warningResult.imported)
        assertEquals(Money.of("1500"), repo.readAllSnapshot().fundAllocations.single().amountUsed)

        // Zero amount is an error and must never be imported.
        val badCsv = Csv.serialize(
            ImportDataset.FUND_ALLOCATION.headers,
            listOf(listOf("", "", "APP0001", "0", "2026-12-02", "bad amount")),
        )
        val badPreview = service.preview(ImportDataset.FUND_ALLOCATION, badCsv, updateDuplicates = false)
        assertEquals(1, badPreview.errorCount)
        assertEquals(0, badPreview.newCount)
        val badResult = service.apply(badPreview, updateDuplicates = false)
        assertEquals(0, badResult.imported)
        assertEquals(1, badResult.failed)
        assertEquals(1, repo.readAllSnapshot().fundAllocations.size)
    }
}
