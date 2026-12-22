package com.ipomanager.app.data.repository

import com.ipomanager.app.data.local.AuditDao
import com.ipomanager.app.data.local.AuditLogEntity
import com.ipomanager.app.domain.money.Money
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate

internal object AuditJson {
    fun toJson(values: Map<String, Any?>?): String? {
        if (values == null) return null
        val obj = JSONObject()
        for ((key, value) in values) {
            when (value) {
                null -> obj.put(key, JSONObject.NULL)
                is BigDecimal -> obj.put(key, Money.round2(value).toPlainString())
                is LocalDate -> obj.put(key, value.toString())
                is Enum<*> -> obj.put(key, value.name)
                else -> obj.put(key, value)
            }
        }
        return obj.toString()
    }
}

internal suspend fun AuditDao.write(
    now: Long,
    action: String,
    entityType: String,
    recordCode: String,
    previous: Map<String, Any?>? = null,
    new: Map<String, Any?>? = null,
    reason: String? = null,
) {
    insertAudit(
        AuditLogEntity(
            timestamp = now,
            action = action,
            entityType = entityType,
            recordCode = recordCode,
            previousValues = AuditJson.toJson(previous),
            newValues = AuditJson.toJson(new),
            reason = reason?.takeIf { it.isNotBlank() },
        )
    )
}
