package com.ipomanager.app.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ipomanager.app.data.local.AppDatabase
import com.ipomanager.app.data.local.LookupValueEntity
import com.ipomanager.app.data.prefs.ThemeMode
import com.ipomanager.app.data.repository.LedgerRepository
import com.ipomanager.app.platform.BackupScheduler
import com.ipomanager.app.platform.SampleData
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.MainViewModel
import com.ipomanager.app.ui.components.*
import kotlinx.coroutines.launch

private fun lookupKeyLabel(key: String): String = key.split('_').joinToString(" ") { part ->
    part.lowercase().replaceFirstChar { it.uppercase() }
}

@Composable
fun SettingsScreen(
    state: AppUiState,
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val repo: LedgerRepository = viewModel.repo
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var messageTitle by remember { mutableStateOf("Notice") }
    var pendingScheduleDays by remember { mutableStateOf<Int?>(null) }
    var confirmSample by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    var lookupKey by remember { mutableStateOf(AppDatabase.DEFAULT_LOOKUPS.keys.first()) }
    var newLookup by remember { mutableStateOf("") }

    val destinationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val days = pendingScheduleDays
        pendingScheduleDays = null
        if (uri == null || days == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        scope.launch {
            runCatching {
                viewModel.container.settings.setBackupSchedule(days, uri.toString())
                BackupScheduler.schedule(context, days)
            }.onFailure { message = it.message }
            messageTitle = "Scheduled backup"
            message = "Backup destination saved. Automatic local backup runs about every $days day(s) to the chosen file (replaced each run)."
        }
    }

    fun chooseSchedule(days: Int) {
        if (days == 0) {
            scope.launch {
                runCatching {
                    viewModel.container.settings.setBackupSchedule(0, null)
                    BackupScheduler.schedule(context, 0)
                }.onFailure { message = it.message }
                messageTitle = "Scheduled backup"
                message = "Automatic scheduled backup is off."
            }
        } else if (!state.prefs.backupUri.isNullOrBlank()) {
            scope.launch {
                runCatching {
                    viewModel.container.settings.setBackupSchedule(days, null)
                    BackupScheduler.schedule(context, days)
                }.onFailure { message = it.message }
                messageTitle = "Scheduled backup"
                message = "Automatic local backup scheduled about every $days day(s) to the saved destination."
            }
        } else {
            pendingScheduleDays = days
            destinationLauncher.launch("IPO_Manager_scheduled_backup.ipobak")
        }
    }

    ScreenScaffold(title = "Settings", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
        ) {
            item {
                SectionCard(title = "Appearance") {
                    Text("Theme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.prefs.themeMode == mode,
                                onClick = { scope.launch { viewModel.container.settings.setTheme(mode) } },
                                label = { Text(when (mode) { ThemeMode.SYSTEM -> "System"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark" }) },
                            )
                        }
                    }
                }
            }
            item {
                SectionCard(title = "Scheduled local backup (optional)") {
                    Text(
                        "Automatic backup stays on this phone and writes only to the destination file you pick. No internet permission is requested.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("Interval", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Off", 1 to "Daily", 7 to "Weekly", 30 to "Monthly").forEach { (days, label) ->
                            FilterChip(
                                selected = state.prefs.backupIntervalDays == days,
                                onClick = { chooseSchedule(days) },
                                label = { Text(label) },
                            )
                        }
                    }
                    KeyValueRow("Destination", state.prefs.backupUri ?: "Not chosen")
                    KeyValueRow("Last backup", state.prefs.lastBackupAt?.let { formatDateTime(it) } ?: "Never")
                    state.prefs.lastBackupStatus?.let { KeyValueRow("Last result", it) }
                    if (state.prefs.backupIntervalDays > 0) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                pendingScheduleDays = state.prefs.backupIntervalDays
                                destinationLauncher.launch("IPO_Manager_scheduled_backup.ipobak")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Change backup destination") }
                    }
                }
            }
            item {
                SectionCard(title = "Data summary") {
                    val active = state.active
                    val archived = state.archived
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Active IPOs", active.ipos.size.toString(), Modifier.weight(1f), sub = "${archived.ipos.size} archived")
                        MetricTile("Active apps", active.applications.size.toString(), Modifier.weight(1f), sub = "${archived.applications.size} archived")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Accounts", active.accounts.size.toString(), Modifier.weight(1f))
                        MetricTile("Transfers / allocations", "${active.fundTransfers.size}/${active.fundAllocations.size}", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Refunds / returns", "${active.refunds.size}/${active.returns.size}", Modifier.weight(1f))
                        MetricTile("Allotments / sales / credits", "${active.allotments.size}/${active.sales.size}/${active.bankCredits.size}", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyValueRow("Audit log entries", state.auditLogs.size.toString())
                    KeyValueRow("Validation issues", "${state.issues.size} (${state.issues.count { it.severity.name == "MISMATCH" }} mismatch)")
                    KeyValueRow("App version", AppDatabase.APP_VERSION)
                }
            }
            item {
                SectionCard(title = "Sample data") {
                    Text(
                        "Load a small, clearly labelled sample ledger (Self and Friend accounts, two IPOs, applications, transfer, allocation, allotment, sale, credit and refund) to explore the app. You can delete all data later from the danger zone.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { confirmSample = true }, modifier = Modifier.fillMaxWidth()) { Text("Load sample data") }
                }
            }
            item {
                SectionCard(title = "Dropdown lists (lookups)") {
                    val keys = AppDatabase.DEFAULT_LOOKUPS.keys.toList()
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        keys.forEach { key ->
                            FilterChip(
                                selected = lookupKey == key,
                                onClick = { lookupKey = key; newLookup = "" },
                                label = { Text(lookupKeyLabel(key)) },
                            )
                        }
                    }
                    val values = state.lookups[lookupKey].orEmpty().sortedWith(compareBy({ it.sortOrder }, { it.id }))
                    if (values.isEmpty()) {
                        Text("No values yet for ${lookupKeyLabel(lookupKey)}.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        values.forEachIndexed { index, item ->
                            LookupRow(
                                item = item,
                                canMoveUp = index > 0,
                                canMoveDown = index < values.lastIndex,
                                onToggle = { active ->
                                    scope.launch { runCatching { repo.setLookupActive(item.id, active) }.onFailure { message = it.message } }
                                },
                                onMoveUp = {
                                    val prev = values[index - 1]
                                    scope.launch {
                                        runCatching {
                                            repo.setLookupOrder(item.id, prev.sortOrder)
                                            repo.setLookupOrder(prev.id, item.sortOrder)
                                        }.onFailure { message = it.message }
                                    }
                                },
                                onMoveDown = {
                                    val next = values[index + 1]
                                    scope.launch {
                                        runCatching {
                                            repo.setLookupOrder(item.id, next.sortOrder)
                                            repo.setLookupOrder(next.id, item.sortOrder)
                                        }.onFailure { message = it.message }
                                    }
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppTextField(newLookup, { newLookup = it }, "Add value to ${lookupKeyLabel(lookupKey)}", Modifier.weight(1f))
                        Button(
                            onClick = {
                                val value = newLookup.trim()
                                if (value.isEmpty()) return@Button
                                scope.launch {
                                    runCatching { repo.addLookupValue(lookupKey, value) }
                                        .onSuccess { newLookup = ""; messageTitle = "Lookup added"; message = "'$value' added to ${lookupKeyLabel(lookupKey)}." }
                                        .onFailure { messageTitle = "Cannot add value"; message = it.message }
                                }
                            },
                            enabled = newLookup.isNotBlank(),
                        ) { Text("Add") }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Inactive values remain in the list for existing records but are hidden from new pickers.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                SectionCard(title = "Danger zone") {
                    Text(
                        "Delete all IPOs, accounts, applications, funds, refunds, returns, allotments, sales, credits and lookups. Sequential codes reset to 0001. The append-only audit trail is preserved and records DATABASE_CLEARED.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { confirmWipe = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Delete all data…") }
                }
            }
        }
    }

    if (confirmSample) {
        ConfirmDialog(
            title = "Load sample data?",
            message = "Sample records (remarks 'Sample data') will be added to the current database. Existing records are not changed.",
            confirmLabel = "Load sample data",
            onConfirm = {
                scope.launch {
                    runCatching { SampleData.load(viewModel.repo, state.today) }
                        .onSuccess { messageTitle = "Sample data"; message = "Sample ledger loaded. Explore Home, Applications, Funds and Reports, then delete it from the danger zone when finished." }
                        .onFailure { messageTitle = "Sample data failed"; message = it.message }
                }
            },
            onDismiss = { confirmSample = false },
        )
    }
    if (confirmWipe) {
        var typed by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Delete all data?") },
            text = {
                Column {
                    Text("This cannot be undone. Type WIPE to confirm deletion of all active and archived ledger records.")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = typed, onValueChange = { typed = it.uppercase() },
                        label = { Text("Type WIPE") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmWipe = false
                        scope.launch {
                            runCatching { viewModel.repo.wipeAllData() }
                                .onSuccess { messageTitle = "Data deleted"; message = "All ledger data was deleted. Audit trail preserved." }
                                .onFailure { messageTitle = "Delete failed"; message = it.message }
                        }
                    },
                    enabled = typed.trim() == "WIPE",
                ) { Text("Delete everything", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Cancel") } },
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

@Composable
private fun LookupRow(
    item: LookupValueEntity,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(item.value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(if (item.isActive) "Active · order ${item.sortOrder}" else "Inactive · order ${item.sortOrder}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onMoveUp, enabled = canMoveUp) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up") }
        IconButton(onClick = onMoveDown, enabled = canMoveDown) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down") }
        Switch(checked = item.isActive, onCheckedChange = onToggle)
    }
}
