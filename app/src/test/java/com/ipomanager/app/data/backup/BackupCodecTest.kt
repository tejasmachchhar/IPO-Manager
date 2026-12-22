package com.ipomanager.app.data.backup

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.sql.DriverManager
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupCodecTest {
    private val sqliteHeader = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(200) { it.toByte() }
    private val counts = mapOf("ipos" to 2, "accounts" to 1, "audit_logs" to 5)

    private fun validPackage(
        db: ByteArray = sqliteHeader,
        schemaVersion: Int = 1,
        createdAt: Long = 1_764_000_000_000L,
    ): ByteArray = BackupCodec.encode(db, schemaVersion, "1.0.0", createdAt, counts)

    @Test
    fun encodeDecodeRoundTripPreservesManifestAndPayload() {
        val db = sqliteHeader
        val bytes = validPackage(db)
        val decoded = BackupCodec.decode(bytes, supportedSchemaVersion = 1)
        assertTrue(decoded is BackupDecodeResult.Valid)
        val valid = decoded as BackupDecodeResult.Valid
        assertEquals(1, valid.manifest.schemaVersion)
        assertEquals("1.0.0", valid.manifest.appVersion)
        assertEquals(1_764_000_000_000L, valid.manifest.createdAt)
        assertEquals(counts, valid.manifest.rowCounts)
        assertEquals(BackupCodec.sha256(db), valid.manifest.sha256)
        assertTrue(valid.databaseBytes.contentEquals(db))
    }

    private fun rebuildWithSameManifest(original: ByteArray, newDb: ByteArray): ByteArray {
        var manifest: ByteArray? = null
        java.util.zip.ZipInputStream(original.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "manifest.json") manifest = zip.readBytes()
                entry = zip.nextEntry
            }
        }
        assertTrue(manifest != null)
        return ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(manifest!!)
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("database.sqlite"))
                zip.write(newDb)
                zip.closeEntry()
            }
        }.toByteArray()
    }

    @Test
    fun tamperedDatabaseFailsChecksum() {
        val bytes = validPackage()
        val tamperedDb = sqliteHeader.copyOf()
        tamperedDb[20] = (tamperedDb[20].toInt() xor 0x7f).toByte()
        val tampered = rebuildWithSameManifest(bytes, tamperedDb)
        val decoded = BackupCodec.decode(tampered, 1)
        assertTrue(decoded is BackupDecodeResult.Invalid)
        assertTrue((decoded as BackupDecodeResult.Invalid).reasons.any { it.contains("Checksum", ignoreCase = true) })
    }

    @Test
    fun newerSchemaAndOlderSchemaValidation() {
        val v2 = validPackage(schemaVersion = 2)
        val newer = BackupCodec.decode(v2, supportedSchemaVersion = 1)
        assertTrue(newer is BackupDecodeResult.Invalid)
        assertTrue((newer as BackupDecodeResult.Invalid).reasons.any { it.contains("newer") })

        val v1 = validPackage(schemaVersion = 1)
        val onV2 = BackupCodec.decode(v1, supportedSchemaVersion = 2)
        assertTrue(onV2 is BackupDecodeResult.Valid)
    }

    @Test
    fun missingMetadataAndCorruptZipAreRejected() {
        val noTimestamp = validPackage(createdAt = 0)
        val r1 = BackupCodec.decode(noTimestamp, 1)
        assertTrue(r1 is BackupDecodeResult.Invalid)
        assertTrue((r1 as BackupDecodeResult.Invalid).reasons.any { it.contains("timestamp") })

        val notSqlite = validPackage(db = "not a database".toByteArray())
        val r2 = BackupCodec.decode(notSqlite, 1)
        assertTrue(r2 is BackupDecodeResult.Invalid)
        assertTrue((r2 as BackupDecodeResult.Invalid).reasons.any { it.contains("SQLite") })

        val r3 = BackupCodec.decode("plain garbage".toByteArray(), 1)
        assertTrue(r3 is BackupDecodeResult.Invalid)
        assertTrue((r3 as BackupDecodeResult.Invalid).reasons.any { it.contains("manifest.json") })
        assertFalse((r3 as BackupDecodeResult.Invalid).reasons.isEmpty())
    }

    @Test
    fun zipMissingEntriesAndMalformedManifestAreRejected() {
        val onlyDb = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("database.sqlite"))
                zip.write(sqliteHeader)
                zip.closeEntry()
            }
        }.toByteArray()
        val missing = BackupCodec.decode(onlyDb, 1)
        assertTrue(missing is BackupDecodeResult.Invalid)
        assertTrue((missing as BackupDecodeResult.Invalid).reasons.any { it.contains("manifest.json") })

        val badManifest = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write("{not json".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("database.sqlite"))
                zip.write(sqliteHeader)
                zip.closeEntry()
            }
        }.toByteArray()
        val bad = BackupCodec.decode(badManifest, 1)
        assertTrue(bad is BackupDecodeResult.Invalid)
        assertTrue((bad as BackupDecodeResult.Invalid).reasons.any { it.contains("Manifest") })
    }

    @Test
    fun realSqliteDatabaseBytesRoundTrip() {
        val tmp = File.createTempFile("backup_codec_test_", ".db")
        try {
            DriverManager.getConnection("jdbc:sqlite:${tmp.absolutePath}").use { conn ->
                conn.createStatement().use {
                    it.execute("CREATE TABLE ipos (id INTEGER PRIMARY KEY, code TEXT)")
                    it.execute("INSERT INTO ipos(code) VALUES ('IPO0001'), ('IPO0002')")
                }
            }
            val dbBytes = tmp.readBytes()
            val pkg = BackupCodec.encode(dbBytes, 1, "1.0.0", 1_764_000_000_000L, mapOf("ipos" to 2))
            val decoded = BackupCodec.decode(pkg, 1) as BackupDecodeResult.Valid
            assertTrue(decoded.databaseBytes.contentEquals(dbBytes))
            assertEquals(BackupCodec.sha256(dbBytes), decoded.manifest.sha256)
            assertFalse(pkg.contentEquals(dbBytes))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun manifestJsonContainsHumanReadableIsoTimestamp() {
        val pkg = validPackage()
        val decoded = BackupCodec.decode(pkg, 1) as BackupDecodeResult.Valid
        val manifest = JSONObject().apply {
            put("createdAt", decoded.manifest.createdAt)
            put("createdAtIso", BackupCodec.iso(decoded.manifest.createdAt))
        }
        assertTrue(manifest.getString("createdAtIso").matches(Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z")))
    }
}
