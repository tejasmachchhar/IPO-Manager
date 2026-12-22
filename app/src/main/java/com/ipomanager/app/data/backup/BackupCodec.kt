package com.ipomanager.app.data.backup

import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupManifest(
    val schemaVersion: Int,
    val appVersion: String,
    val createdAt: Long,
    val rowCounts: Map<String, Int>,
    val sha256: String,
)

sealed class BackupDecodeResult {
    data class Valid(
        val manifest: BackupManifest,
        val databaseBytes: ByteArray,
    ) : BackupDecodeResult()

    data class Invalid(val reasons: List<String>) : BackupDecodeResult()
}

/** Pure-JVM backup package codec (zip containing manifest.json + database.sqlite). */
object BackupCodec {
    private const val MANIFEST = "manifest.json"
    private const val DATABASE = "database.sqlite"

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun encode(
        databaseBytes: ByteArray,
        schemaVersion: Int,
        appVersion: String,
        createdAt: Long,
        rowCounts: Map<String, Int>,
    ): ByteArray {
        val manifest = JSONObject().apply {
            put("schemaVersion", schemaVersion)
            put("appVersion", appVersion)
            put("createdAt", createdAt)
            put("createdAtIso", iso(createdAt))
            put("rowCounts", JSONObject(rowCounts as Map<*, *>))
            put("sha256", sha256(databaseBytes))
        }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(DATABASE))
            zip.write(databaseBytes)
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    fun decode(
        packageBytes: ByteArray,
        supportedSchemaVersion: Int,
        maxBytes: Int = 200 * 1024 * 1024,
    ): BackupDecodeResult {
        val reasons = mutableListOf<String>()
        if (packageBytes.size > maxBytes) return BackupDecodeResult.Invalid(listOf("Backup file is too large"))
        var manifestText: String? = null
        var dbBytes: ByteArray? = null
        try {
            ZipInputStream(ByteArrayInputStream(packageBytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val buf = ByteArrayOutputStream()
                    val tmp = ByteArray(8192)
                    var read = zip.read(tmp)
                    while (read > 0) {
                        buf.write(tmp, 0, read)
                        if (buf.size() > maxBytes) {
                            return BackupDecodeResult.Invalid(listOf("Backup entry exceeds size limit"))
                        }
                        read = zip.read(tmp)
                    }
                    when (entry.name) {
                        MANIFEST -> manifestText = buf.toString(Charsets.UTF_8.name())
                        DATABASE -> dbBytes = buf.toByteArray()
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (e: Exception) {
            return BackupDecodeResult.Invalid(listOf("Not a valid backup package: ${e.message}"))
        }
        if (manifestText == null) reasons += "Missing manifest.json"
        if (dbBytes == null) reasons += "Missing database.sqlite"
        if (reasons.isNotEmpty()) return BackupDecodeResult.Invalid(reasons)

        val manifest = try {
            val obj = JSONObject(manifestText!!)
            val counts = mutableMapOf<String, Int>()
            val rc = obj.optJSONObject("rowCounts")
            if (rc != null) {
                for (key in rc.keys()) counts[key] = rc.optInt(key)
                if (rc.keys().asSequence().none()) counts.clear()
            }
            BackupManifest(
                schemaVersion = obj.optInt("schemaVersion", -1),
                appVersion = obj.optString("appVersion", ""),
                createdAt = obj.optLong("createdAt", 0L),
                rowCounts = counts,
                sha256 = obj.optString("sha256", ""),
            )
        } catch (e: Exception) {
            return BackupDecodeResult.Invalid(listOf("Manifest is not valid JSON"))
        }
        if (manifest.schemaVersion <= 0) reasons += "Missing schema version"
        if (manifest.schemaVersion > supportedSchemaVersion) {
            reasons += "Backup schema v${manifest.schemaVersion} is newer than supported v$supportedSchemaVersion"
        }
        val data = dbBytes!!
        if (data.size < 16 || String(data, 0, 15, Charsets.US_ASCII) != "SQLite format 3") {
            reasons += "Database file is not a SQLite database"
        }
        if (manifest.sha256.isBlank()) {
            reasons += "Missing checksum"
        } else if (!manifest.sha256.equals(sha256(data), ignoreCase = true)) {
            reasons += "Checksum mismatch (file may be corrupted)"
        }
        if (manifest.createdAt <= 0L) reasons += "Missing creation timestamp"
        return if (reasons.isEmpty()) BackupDecodeResult.Valid(manifest, data)
        else BackupDecodeResult.Invalid(reasons)
    }

    fun iso(ts: Long): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ts))
}
