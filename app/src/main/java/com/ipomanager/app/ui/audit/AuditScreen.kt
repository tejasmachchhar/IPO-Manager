package com.ipomanager.app.ui.audit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ipomanager.app.data.csv.Csv
import com.ipomanager.app.data.local.AuditLogEntity
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.components.*
import com.ipomanager.app.ui.reports.PdfSpec
import com.ipomanager.app.ui.reports.ReportExportBar
import org.json.JSONObject

private fun prettyJson(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return runCatching { JSONObject(raw).toString(2) }.getOrDefault(raw)
}

private fun auditTone(action: String): String = when (action) {
    "CREATED", "RESTORED", "RESTORE", "BACKUP", "IMPORT" -> "ok"
    "ARCHIVED", "DELETED", "DATABASE_CLEARED" -> "mismatch"
    "OVERRIDE" -> "action"
    else -> "pending"
}

private fun logCsv(logs: List<AuditLogEntity>): String {
    val headers = listOf("ID", "Timestamp", "Action", "Entity Type", "Record Code", "Reason", "Previous Values", "New Values")
    return Csv.serialize(headers, logs.map {
        listOf(
            it.id.toString(), formatDateTime(it.timestamp), it.action, it.entityType, it.recordCode,
            it.reason.orEmpty(), it.previousValues.orEmpty(), it.newValues.orEmpty(),
        )
    })
}

private fun logPdf(logs: List<AuditLogEntity>): PdfSpec = PdfSpec(
    title = "Audit Log",
    subtitle = "${logs.size} append-only event(s) · newest first",
    headers = listOf("Time", "Action", "Entity", "Code", "Reason"),
    rows = logs.map {
        listOf(formatDateTime(it.timestamp), it.action, it.entityType, it.recordCode, it.reason.orEmpty())
    },
    footerNote = "Audit log is append-only; entries can never be edited or deleted from the app.",
)

@Composable
fun AuditScreen(
    state: AppUiState,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var actionFilter by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val actions = remember(state.auditLogs) { state.auditLogs.map { it.action }.distinct().sorted() }
    val filtered = state.auditLogs.filter { log ->
        (actionFilter == null || log.action == actionFilter) &&
            (query.isBlank() || listOf(log.recordCode, log.entityType, log.reason.orEmpty(), log.newValues.orEmpty(), log.previousValues.orEmpty())
                .any { it.contains(query.trim(), true) })
    }.sortedByDescending { it.timestamp }

    ScreenScaffold(title = "Audit Log", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            SearchField(query, { query = it }, "Search record code, reason, values")
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = actionFilter == null, onClick = { actionFilter = null }, label = { Text("All (${state.auditLogs.size})") })
                actions.forEach { a ->
                    FilterChip(selected = actionFilter == a, onClick = { actionFilter = if (actionFilter == a) null else a }, label = { Text(a) })
                }
            }
            ReportExportBar(
                fileBase = "audit_log",
                csv = { logCsv(filtered) },
                pdf = { logPdf(filtered) },
                onMessage = { message = it },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Append-only: SQLite triggers reject any UPDATE or DELETE on audit_logs. ${filtered.size} event(s) shown.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            if (filtered.isEmpty()) {
                EmptyState("No audit entries", "Actions such as create, update, archive, restore, override, import, backup and restore are recorded here.")
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    items(filtered, key = { it.id }) { log ->
                        var expanded by remember(log.id) { mutableStateOf(false) }
                        SectionCard(modifier = Modifier.clickable { expanded = !expanded }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(log.action, auditTone(log.action))
                                        Text("${log.entityType} · ${log.recordCode}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text("${formatDateTime(log.timestamp)} · Entry #${log.id}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(if (expanded) "Hide" else "Details", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            if (!log.reason.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("Reason: ${log.reason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (expanded) {
                                Spacer(Modifier.height(8.dp))
                                if (log.previousValues != null) {
                                    Text("Previous values", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(prettyJson(log.previousValues), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                    Spacer(Modifier.height(6.dp))
                                }
                                Text("New values", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(prettyJson(log.newValues), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
    }
    message?.let { msg ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("Export") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}
