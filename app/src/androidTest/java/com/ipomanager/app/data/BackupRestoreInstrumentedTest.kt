package com.ipomanager.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ipomanager.app.data.backup.BackupValidation
import com.ipomanager.app.data.local.AppDatabase
import com.ipomanager.app.domain.model.Account
import com.ipomanager.app.domain.model.Ipo
import com.ipomanager.app.domain.model.IpoType
import com.ipomanager.app.domain.model.OwnerType
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.platform.AppContainer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class BackupRestoreInstrumentedTest {

    private lateinit var context: Context
    private lateinit var container: AppContainer

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        deleteDatabaseFiles()
        container = AppContainer(context)
    }

    @After
    fun tearDown() {
        runCatching { container.database.close() }
        deleteDatabaseFiles()
    }

    private fun deleteDatabaseFiles() {
        val file = context.getDatabasePath(AppDatabase.DB_NAME)
        runCatching { context.deleteDatabase(AppDatabase.DB_NAME) }
        listOf("", "-wal", "-shm").forEach { suffix ->
            runCatching { File(file.path + suffix).delete() }
        }
    }

    @Test
    fun backupValidatesAndRestoreReplacesLiveDatabaseWithSafetyCopy(): Unit = runBlocking {
        val repo = container.repository
        val manager = container.backupManager
        val ipo = repo.createIpo(
            Ipo(
                code = "", name = "Backup IPO", ipoType = IpoType.MAINBOARD,
                openDate = LocalDate.of(2026, 12, 1), closeDate = LocalDate.of(2026, 12, 5),
                allotmentDate = LocalDate.of(2026, 12, 6), listingDate = LocalDate.of(2026, 12, 10),
                priceMin = Money.of("90"), priceMax = Money.of("100"), finalIssuePrice = Money.of("100"),
                lotSize = 10,
            )
        )
        val account = repo.createAccount(
            Account(code = "", holderName = "Me", ownerType = OwnerType.SELF, nickname = "Self")
        )
        assertEquals("IPO0001", ipo.code)
        assertEquals("ACC0001", account.code)

        // Real WAL checkpoint + file packaging + SQLite validation on device.
        val packageBytes = manager.createBackupBytes(now = 1_767_000_000_000L)
        val validation = manager.validate(packageBytes)
        if (validation is BackupValidation.Invalid) {
            fail("Backup validation failed: ${validation.reasons.joinToString("; ")}")
        }
        val info = (validation as BackupValidation.Valid).info
        assertEquals(1, info.manifest.rowCounts["ipos"])
        assertEquals(1, info.manifest.rowCounts["accounts"])
        assertEquals(10, info.manifest.rowCounts["id_sequences"])
        assertTrue((info.manifest.rowCounts["lookup_values"] ?: 0) > 0)
        assertTrue(info.databaseBytes.isNotEmpty())
        assertTrue(info.verifiedCounts["audit_logs"]!! >= 2)

        // Mutate live data after the backup: restore must replace it.
        val second = repo.createIpo(
            Ipo(
                code = "", name = "After Backup IPO", ipoType = IpoType.SME,
                priceMax = Money.of("50"), lotSize = 1,
            )
        )
        assertEquals("IPO0002", second.code)
        assertEquals(2, repo.readAllSnapshot().ipos.size)

        val safety = container.restoreDatabase(info.databaseBytes)
        assertTrue("Safety copy should exist in cache", safety.exists())
        assertTrue("Safety copy should not be empty", safety.length() > 0)

        val restored = container.repository.readAllSnapshot()
        assertEquals(1, restored.ipos.size)
        assertEquals("Backup IPO", restored.ipos.single().name)
        assertFalse(restored.ipos.any { it.name == "After Backup IPO" })

        // Database is open and writable after restore; sequences continue from backup.
        val next = container.repository.createIpo(
            Ipo(code = "", name = "Post Restore IPO", ipoType = IpoType.MAINBOARD, priceMax = Money.of("10"), lotSize = 1)
        )
        assertEquals("IPO0002", next.code)
        assertTrue(container.repository.readAudit().any { it.entityType == "IPO" && it.recordCode == "IPO0002" })
        runCatching { safety.delete() }
        Unit
    }
}
