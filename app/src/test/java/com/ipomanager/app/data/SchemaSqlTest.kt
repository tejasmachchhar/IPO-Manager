package com.ipomanager.app.data

import com.ipomanager.app.data.local.AppDatabase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

/**
 * Executes the exported Room schema (v1) plus the append-only triggers against
 * a real SQLite engine on the JVM to verify constraints that Room itself
 * generates. Repository transaction tests live in androidTest (code paths are
 * identical; they require an Android runtime).
 */
class SchemaSqlTest {

    private fun schemaFile(): File {
        val candidates = listOf(
            File("schemas/com.ipomanager.app.data.local.AppDatabase/1.json"),
            File("app/schemas/com.ipomanager.app.data.local.AppDatabase/1.json"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Exported Room schema not found in ${candidates.map { it.absolutePath }}")
    }

    private fun createDatabase(): Connection {
        val schema = JSONObject(schemaFile().readText()).getJSONObject("database")
        val conn: Connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            val createSql = entity.getString("createSql")
                .replace("\${TABLE_NAME}", table)
            conn.createStatement().use { it.execute(createSql) }
            val indices = entity.optJSONArray("indices")
            if (indices != null) {
                for (j in 0 until indices.length()) {
                    val idx = indices.getJSONObject(j)
                    val idxSql = idx.getString("createSql")
                        .replace("\${TABLE_NAME}", table)
                        .replace("\${INDEX_NAME}", idx.getString("name"))
                    conn.createStatement().use { it.execute(idxSql) }
                }
            }
        }
        conn.createStatement().use { it.execute("PRAGMA foreign_keys = ON") }
        for (sql in AppDatabase.AUDIT_TRIGGER_SQL) {
            conn.createStatement().use { it.execute(sql) }
        }
        return conn
    }

    private fun Connection.exec(sql: String) {
        createStatement().use { it.execute(sql) }
    }

    @Test
    fun schemaExportsAllThirteenTablesWithCanonicalTypes() {
        createDatabase().use { conn ->
            val expected = setOf(
                "ipos", "accounts", "applications", "fund_transfers", "fund_allocations",
                "refunds", "returns", "allotments", "sales", "bank_credits",
                "audit_logs", "id_sequences", "lookup_values",
            )
            val tables = mutableSetOf<String>()
            conn.createStatement().use { st ->
                st.executeQuery("SELECT name FROM sqlite_master WHERE type='table'").use { rs ->
                    while (rs.next()) tables += rs.getString(1)
                }
            }
            assertTrue(tables.containsAll(expected))
            // Money is canonical decimal TEXT, never REAL/INTEGER paise.
            val moneyColumns = mapOf(
                "ipos" to listOf("price_min", "price_max", "final_issue_price", "max_investment", "listing_price", "current_market_price"),
                "fund_transfers" to listOf("amount"),
                "fund_allocations" to listOf("amount_used"),
                "refunds" to listOf("amount_released"),
                "returns" to listOf("amount"),
                "allotments" to listOf("allotment_price_override", "debit_override"),
                "sales" to listOf("selling_price", "charges"),
                "bank_credits" to listOf("amount_credited"),
            )
            for ((table, cols) in moneyColumns) {
                val types = mutableMapOf<String, String>()
                conn.createStatement().use { st ->
                    st.executeQuery("PRAGMA table_info($table)").use { rs ->
                        while (rs.next()) types[rs.getString("name")] = rs.getString("type")
                    }
                }
                for (col in cols) assertEquals("$table.$col", "TEXT", types[col])
            }
        }
    }

    private fun Connection.seedIpoAndAccount(): Pair<Long, Long> {
        exec(
            "INSERT INTO ipos(code,name,company_name,ipo_type,price_max,lot_size,remarks,created_at,updated_at) " +
                "VALUES('IPO0001','Alpha','','MAINBOARD','100.00',10,'',1,1)"
        )
        exec(
            "INSERT INTO accounts(code,holder_name,owner_type,bank_name,nickname,demat_id_masked,upi_id,application_platform,status,remarks,created_at,updated_at) " +
                "VALUES('ACC0001','Me','SELF','','Self','','','','ACTIVE','',1,1)"
        )
        val ipoId = singleLong(this, "SELECT id FROM ipos WHERE code='IPO0001'")
        val accId = singleLong(this, "SELECT id FROM accounts WHERE code='ACC0001'")
        return ipoId to accId
    }

    private fun singleLong(conn: Connection, sql: String): Long =
        conn.createStatement().use { st ->
            st.executeQuery(sql).use { rs ->
                assertTrue(rs.next())
                rs.getLong(1)
            }
        }

    @Test
    fun foreignKeysRestrictDeletesAndAllotmentIsUnique() {
        createDatabase().use { conn ->
            val (ipoId, accId) = conn.seedIpoAndAccount()
            conn.exec(
                "INSERT INTO applications(code,ipo_id,application_date,account_id,application_method,applied_through,category,lots,application_stage,mandate_status,remarks,created_at,updated_at) " +
                    "VALUES('APP0001',$ipoId,'2026-12-02',$accId,'SELF','','',10,'APPLICATION_CONFIRMED','APPROVED','',1,1)"
            )
            val appId = singleLong(conn, "SELECT id FROM applications WHERE code='APP0001'")
            try {
                conn.exec("DELETE FROM ipos WHERE id=$ipoId")
                fail("FK RESTRICT must block deleting IPO referenced by application")
            } catch (expected: SQLException) {
                assertTrue(expected.message.orEmpty().contains("FOREIGN KEY"))
            }
            conn.exec(
                "INSERT INTO allotments(code,application_id,allotment_date,result,shares_allotted,remarks,created_at,updated_at) " +
                    "VALUES('ALT0001',$appId,'2026-12-06','ALLOTTED',100,'',1,1)"
            )
            try {
                conn.exec(
                    "INSERT INTO allotments(code,application_id,allotment_date,result,shares_allotted,remarks,created_at,updated_at) " +
                        "VALUES('ALT0002',$appId,'2026-12-06','ALLOTTED',100,'',1,1)"
                )
                fail("One allotment per application must be enforced by UNIQUE index")
            } catch (expected: SQLException) {
                assertTrue(expected.message.orEmpty().contains("UNIQUE"))
            }
        }
    }

    @Test
    fun auditLogsAreAppendOnlyViaSqliteTriggers() {
        createDatabase().use { conn ->
            conn.exec(
                "INSERT INTO audit_logs(timestamp,action,entity_type,record_code,reason) " +
                    "VALUES(1,'CREATED','IPO','IPO0001',NULL)"
            )
            try {
                conn.exec("UPDATE audit_logs SET reason='tamper'")
                fail("UPDATE on audit_logs must abort")
            } catch (expected: SQLException) {
                assertTrue(expected.message.orEmpty().contains("append-only"))
            }
            try {
                conn.exec("DELETE FROM audit_logs")
                fail("DELETE on audit_logs must abort")
            } catch (expected: SQLException) {
                assertTrue(expected.message.orEmpty().contains("append-only"))
            }
            assertEquals(1L, singleLong(conn, "SELECT COUNT(*) FROM audit_logs"))
        }
    }
}
