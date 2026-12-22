package com.ipomanager.app.ui.backup

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ipomanager.app.data.backup.BackupInfo
import com.ipomanager.app.data.backup.BackupManager
import com.ipomanager.app.data.backup.BackupValidation
import com.ipomanager.app.data.csv.ImportDataset
import com.ipomanager.app.data.csv.ImportPreview
import com.ipomanager.app.data.csv.ImportRowStatus
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.MainViewModel
import com.ipomanager.app.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupScreen(
    state: AppUiState,
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var messageTitle by remember { mutableStateOf("Backup & Import") }
    var restoreProblems by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingRestore by remember { mutableStateOf<Pair<ByteArray, BackupInfo>?>(null) }
    var restoring by remember { mutableStateOf(false) }

    var dataset by remember { mutableStateOf(ImportDataset.IPO) }
    var updateDuplicates by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var exportBusy by remember { mutableStateOf(false) }

    val createBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val manager = viewModel.container.backupManager
                    val bytes = manager.createBackupBytes()
                    manager.writeToUri(uri, bytes).getOrThrow()
                    viewModel.container.repository.logSystemEvent(
                        "BACKUP", "SYSTEM", "BACKUP",
                        mapOf("bytes" to bytes.size, "uri" to uri.toString()),
                        "Manual backup file created",
                    )
                    viewModel.container.settings.setLastBackup(System.currentTimeMillis(), uri.toString(), "Success (manual)")
                    bytes.size
                }
            }
            if (result.isFailure) {
                runCatching {
                    viewModel.container.settings.setLastBackupStatus("Manual backup failed: ${result.exceptionOrNull()?.message}")
                }
            }
            messageTitle = "Backup"
            message = result.fold(
                { "Backup created ($it bytes) with checksum manifest and SQLite database." },
                { "Backup failed: ${it.message}" },
            )
        }
    }

    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            restoreProblems = emptyList()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val manager = viewModel.container.backupManager
                    val bytes = manager.readFromUri(uri).getOrThrow()
                    bytes to manager.validate(bytes)
                }
            }
            result.onSuccess { (bytes, validation) ->
                when (validation) {
                    is BackupValidation.Invalid -> restoreProblems = validation.reasons
                    // Replace the live database with the validated SQLite payload,
                    // never the outer .ipobak ZIP package.
                    is BackupValidation.Valid -> pendingRestore = validation.info.databaseBytes to validation.info
                }
            }.onFailure {
                restoreProblems = listOf(it.message ?: "Could not read the selected file")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ds = dataset
        scope.launch {
            exportBusy = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val csv = viewModel.container.importService.exportCsv(ds)
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not open destination for writing")
                    ds
                }
            }
            exportBusy = false
            messageTitle = "CSV export"
            message = result.fold(
                { "Exported ${it.label} records to CSV." },
                { "CSV export failed: ${it.message}" },
            )
        }
    }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ds = dataset
        val update = updateDuplicates
        scope.launch {
            preview = null
            previewError = null
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > 10 * 1024 * 1024) error("CSV file is larger than 10 MB")
                            out.write(buf, 0, n)
                        }
                        out.toString(Charsets.UTF_8.name())
                    } ?: error("Could not open the selected CSV file")
                    viewModel.container.importService.preview(ds, text, update)
                }
            }
            result.onSuccess { preview = it }
                .onFailure { previewError = it.message ?: "Could not preview CSV" }
        }
    }

    fun applyPreview() {
        val p = preview ?: return
        if (importing) return
        importing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { viewModel.container.importService.apply(p, updateDuplicates) }
            }
            importing = false
            result.onSuccess { r ->
                preview = null
                messageTitle = "CSV import complete"
                message = "Imported ${r.imported} row(s), skipped ${r.skipped}, failed ${r.failed}. Codes and sequences were advanced; audit log updated."
            }.onFailure {
                messageTitle = "CSV import failed"
                message = "${it.message ?: "Import error"}\nNo changes were saved (transaction rolled back)."
            }
        }
    }

    ScreenScaffold(title = "Backup & Import", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
        ) {
            item {
                SectionCard(title = "Local backup") {
                    Text(
                        "A backup is one .ipobak file containing the SQLite database and a manifest with schema version, row counts, timestamp and SHA-256 checksum. Files stay wherever you save them; nothing leaves the phone.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    KeyValueRow("Last backup", state.prefs.lastBackupAt?.let { formatDateTime(it) } ?: "Never")
                    state.prefs.lastBackupStatus?.let { KeyValueRow("Last result", it) }
                    KeyValueRow("Schema version", "v1")
                    KeyValueRow("Active records", "${state.active.ipos.size} IPOs · ${state.active.accounts.size} accounts · ${state.active.applications.size} applications")
                    KeyValueRow("Audit entries", state.auditLogs.size.toString())
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
                            createBackupLauncher.launch("IPO_Manager_backup_$stamp.ipobak")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Create backup file…") }
                }
            }
            item {
                SectionCard(title = "Restore from backup") {
                    Text(
                        "Before anything changes, the file is checked: ZIP structure, manifest, SHA-256 checksum, schema version, SQLite integrity_check, foreign_key_check and row counts. A safety copy of the current database is saved to the app cache, then the database is replaced and the app reloads.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { restorePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !restoring,
                    ) { Text("Choose backup file…") }
                    if (restoreProblems.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Backup rejected — nothing was changed:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                        restoreProblems.forEach { problem ->
                            Text("• $problem", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            item {
                SectionCard(title = "CSV export & import") {
                    Text("Choose a dataset. Export writes every record (active and archived) with codes and references. Import previews and validates each row before any change is committed in a single transaction.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ImportDataset.entries.forEach { ds ->
                            FilterChip(
                                selected = dataset == ds,
                                onClick = { dataset = ds; preview = null; previewError = null },
                                label = { Text(ds.label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Headers (${dataset.label}): ${dataset.headers.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = updateDuplicates, onCheckedChange = { updateDuplicates = it; preview = null }, enabled = !importing)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Update matching codes", style = MaterialTheme.typography.bodyMedium)
                            Text("Otherwise existing codes are skipped during import.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { exportCsvLauncher.launch("${dataset.name.lowercase()}.csv") },
                            modifier = Modifier.weight(1f),
                            enabled = !exportBusy,
                        ) { Text("Export CSV…") }
                        OutlinedButton(
                            onClick = { importPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f),
                            enabled = !importing,
                        ) { Text("Import CSV…") }
                    }
                    previewError?.let {
                        Spacer(Modifier.height(8.dp))
                        Text("Preview failed: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            preview?.let { p ->
                item {
                    SectionCard(
                        title = "${p.dataset.label} import preview",
                        trailing = {
                            StatusPill(
                                when {
                                    p.errorCount > 0 -> "${p.errorCount} error(s)"
                                    p.warningCount > 0 -> "${p.warningCount} warning(s)"
                                    else -> "Ready"
                                },
                                if (p.errorCount > 0) "mismatch" else if (p.warningCount > 0) "pending" else "ok",
                            )
                        },
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MetricTile("New", p.newCount.toString(), Modifier.weight(1f))
                            MetricTile("Update", p.updateCount.toString(), Modifier.weight(1f))
                            MetricTile("Skip", p.skipCount.toString(), Modifier.weight(1f))
                            MetricTile(
                                "Warn", p.warningCount.toString(), Modifier.weight(1f),
                                tone = if (p.warningCount > 0) MaterialTheme.colorScheme.tertiary else null,
                            )
                            MetricTile(
                                "Errors", p.errorCount.toString(), Modifier.weight(1f),
                                tone = if (p.errorCount > 0) MaterialTheme.colorScheme.error else null,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Rows with errors are never imported. Warning rows are inconsistent-but-parseable: they are imported only when you confirm with Apply import and remain flagged by validation. New records receive the codes from the file; blank codes get the next sequential code. Update uses the code to find the existing record.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { applyPreview() },
                                modifier = Modifier.weight(1f),
                                enabled = !importing && p.rows.any {
                                    it.status == ImportRowStatus.NEW || it.status == ImportRowStatus.UPDATE ||
                                        it.status == ImportRowStatus.WARNING
                                },
                            ) { Text(if (importing) "Importing…" else "Apply import") }
                            OutlinedButton(
                                onClick = { preview = null },
                                modifier = Modifier.weight(1f),
                                enabled = !importing,
                            ) { Text("Discard preview") }
                        }
                    }
                }
                val shown = p.rows.take(200)
                items(shown, key = { it.line }) { row ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        tonalElevation = 1.dp,
                    ) {
                        Column(Modifier.fillMaxWidth().padding(10.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Line ${row.line}${if (row.code.isNotBlank()) " · ${row.code}" else ""}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                StatusPill(
                                    row.status.name.replace('_', ' '),
                                    when (row.status) {
                                        ImportRowStatus.NEW -> "ok"
                                        ImportRowStatus.UPDATE -> "action"
                                        ImportRowStatus.WARNING -> "pending"
                                        ImportRowStatus.DUPLICATE_SKIP -> "neutral"
                                        ImportRowStatus.ERROR -> "mismatch"
                                    },
                                )
                            }
                            row.messages.forEach { msg ->
                                Text(msg, style = MaterialTheme.typography.bodySmall, color = if (row.status == ImportRowStatus.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (p.rows.size > 200) {
                    item {
                        Text("Showing the first 200 of ${p.rows.size} rows. All valid rows will be imported.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    pendingRestore?.let { (_, info) ->
        AlertDialog(
            onDismissRequest = { if (!restoring) pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = {
                Column {
                    Text("The backup passed all validation checks.")
                    Spacer(Modifier.height(8.dp))
                    KeyValueRow("Created", formatDateTime(info.manifest.createdAt))
                    KeyValueRow("Schema version", "v${info.manifest.schemaVersion}")
                    KeyValueRow("App version", info.manifest.appVersion)
                    KeyValueRow("Database size", "${info.databaseBytes.size} bytes")
                    Spacer(Modifier.height(6.dp))
                    Text("Row counts in backup:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    info.manifest.rowCounts.forEach { (table, count) ->
                        KeyValueRow(table, count.toString())
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("All current data is replaced by this backup. A safety copy of the current database is saved in app cache first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        restoring = true
                        pendingRestore = null
                        viewModel.restoreBackup(info.databaseBytes) { result ->
                            restoring = false
                            result.onSuccess {
                                Toast.makeText(context, "Backup restored", Toast.LENGTH_SHORT).show()
                                activity?.recreate()
                            }.onFailure {
                                restoreProblems = listOf(it.message ?: "Restore failed")
                                messageTitle = "Restore failed"
                                message = "The backup could not be restored: ${it.message}"
                            }
                        }
                    },
                    enabled = !restoring,
                ) { Text("Replace database & restore", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }, enabled = !restoring) { Text("Cancel") } },
        )
    }
    message?.let { msg ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text(messageTitle) },
            text = { Text(msg ?: "") },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}
