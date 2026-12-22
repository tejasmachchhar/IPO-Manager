package com.ipomanager.app.ui.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ipomanager.app.data.repository.DependencyBlockedException
import com.ipomanager.app.data.repository.LedgerException
import com.ipomanager.app.data.repository.LedgerRepository
import com.ipomanager.app.domain.model.Account
import com.ipomanager.app.domain.model.AccountStatus
import com.ipomanager.app.domain.model.OwnerType
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.components.*
import com.ipomanager.app.ui.theme.GainGreen
import com.ipomanager.app.ui.theme.LossRed
import kotlinx.coroutines.launch

@Composable
fun AccountListScreen(
    state: AppUiState,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var ownerFilter by remember { mutableStateOf<OwnerType?>(null) }
    val source = if (showArchived) state.archived.accounts else state.active.accounts
    val reports = state.engine.accountReports().associateBy { it.account.id }
    val filtered = source.filter { acc ->
        (ownerFilter == null || acc.ownerType == ownerFilter) &&
            (query.isBlank() || listOf(acc.code, acc.holderName, acc.nickname, acc.bankName).any { it.contains(query.trim(), true) })
    }.sortedBy { it.code }
    ScreenScaffold(
        title = "Accounts",
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add Account") },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            SearchField(query, { query = it }, "Search code, holder, nickname, bank")
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = ownerFilter == null, onClick = { ownerFilter = null }, label = { Text("All") })
                FilterChip(selected = ownerFilter == OwnerType.SELF, onClick = { ownerFilter = OwnerType.SELF }, label = { Text("Self") })
                FilterChip(selected = ownerFilter == OwnerType.FRIEND, onClick = { ownerFilter = OwnerType.FRIEND }, label = { Text("Friend") })
                FilterChip(selected = ownerFilter == OwnerType.OTHER, onClick = { ownerFilter = OwnerType.OTHER }, label = { Text("Other") })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = showArchived, onCheckedChange = { showArchived = it })
                Spacer(Modifier.width(8.dp))
                Text("Show archived only", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Text("${filtered.size} account(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            if (filtered.isEmpty()) {
                EmptyState(
                    if (showArchived) "No archived accounts" else "No accounts yet",
                    "Add your Self account and any family/friend accounts used for IPO applications.",
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(filtered, key = { it.id }) { acc ->
                        val rep = reports[acc.id]
                        SectionCard(modifier = Modifier.clickable { onOpen(acc.id) }) {
                            Row(Modifier.fillMaxWidth()) {
                                Column(Modifier.weight(1f)) {
                                    Text(acc.holderName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${acc.code} · ${acc.nickname}${if (acc.bankName.isNotBlank()) " · ${acc.bankName}" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StatusPill(enumLabel(acc.ownerType), if (acc.ownerType == OwnerType.FRIEND) "action" else "ok")
                                    if (acc.archivedAt != null) StatusPill("Archived")
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("Applications", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${rep?.applications ?: 0} (${rep?.successful ?: 0} allotted)", style = MaterialTheme.typography.bodyMedium)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Actual debit", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(Money.formatIndian(rep?.actualDebit ?: java.math.BigDecimal.ZERO, true), style = MaterialTheme.typography.bodyMedium)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Net P/L", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyText(rep?.netRealisedPnl ?: java.math.BigDecimal.ZERO, signed = true)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountDetailScreen(
    state: AppUiState,
    accountId: Long,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenApplication: (Long) -> Unit,
    onOpenIpo: (Long) -> Unit,
) {
    val active = state.active.accounts.firstOrNull { it.id == accountId }
    val archived = state.archived.accounts.firstOrNull { it.id == accountId }
    val account = active ?: archived
    val report = state.engine.accountReports().firstOrNull { it.account.id == accountId }
    var confirmArchive by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }
    var blockMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    if (account == null) {
        ScreenScaffold(title = "Account", onBack = onBack) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState("Account not found", "It may have been removed or is unavailable.")
            }
        }
        return
    }
    ScreenScaffold(
        title = account.holderName,
        onBack = onBack,
        actions = {
            if (archived == null) {
                IconButton(onClick = { onEdit(account.id) }) { Icon(Icons.Default.Edit, contentDescription = "Edit account") }
                TextButton(onClick = { confirmArchive = true }) { Text("Archive") }
            } else {
                TextButton(onClick = { confirmRestore = true }) { Text("Restore") }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (archived != null) StatusPill("Archived — excluded from calculations")
            SectionCard(title = "Account details") {
                KeyValueRow("Code", account.code)
                KeyValueRow("Owner type", enumLabel(account.ownerType))
                KeyValueRow("Nickname", account.nickname)
                KeyValueRow("Bank", account.bankName.ifBlank { "—" })
                KeyValueRow("Demat ID (masked)", account.dematIdMasked.ifBlank { "—" })
                KeyValueRow("UPI ID", account.upiId.ifBlank { "—" })
                KeyValueRow("Platform", account.applicationPlatform.ifBlank { "—" })
                KeyValueRow("Status", enumLabel(account.status))
                if (account.remarks.isNotBlank()) KeyValueRow("Remarks", account.remarks)
            }
            if (report != null) {
                SectionCard(title = "Account performance") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Applications", report.applications.toString(), Modifier.weight(1f), sub = "${report.successful} allotted")
                        MetricTile("Allotment ratio", report.allotmentRatio?.let { Money.formatIndian(it.multiply(java.math.BigDecimal(100)), false) + "%" } ?: "—", Modifier.weight(1f), sub = "${report.unsuccessful} not allotted")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Investment", Money.formatIndian(report.investment, false), Modifier.weight(1f))
                        MetricTile("Net P/L", Money.formatIndian(report.netRealisedPnl, false), Modifier.weight(1f), tone = if (report.netRealisedPnl.signum() < 0) LossRed else GainGreen)
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyValueMoneyRow("Still blocked", report.stillBlocked)
                    KeyValueMoneyRow("Actual debit", report.actualDebit)
                    KeyValueMoneyRow("Refunds released", report.released)
                    KeyValueMoneyRow("Bank credits received", report.bankCredits)
                    KeyValueMoneyRow("Net realised P/L", report.netRealisedPnl, signed = true)
                }
                val apps = state.engine.applications.filter { it.app.accountId == accountId }
                SectionCard(title = "Applications (${apps.size})") {
                    if (apps.isEmpty()) Text("No applications use this account.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    apps.forEach { a ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpenApplication(a.app.id) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("${a.app.code} · ${a.ipoName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("${enumLabel(a.app.applicationMethod)} · ${Money.formatIndian(a.applicationAmount, true)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(enumLabel(a.status), a.rowCheck.severity.name.lowercase())
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
                val transfers = state.engine.transfers.filter { it.transfer.senderAccountId == accountId }
                if (transfers.isNotEmpty()) {
                    SectionCard(title = "Fund transfers sent (${transfers.size})") {
                        transfers.forEach { t ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${t.transfer.code} → ${t.transfer.receiver}", style = MaterialTheme.typography.bodyMedium)
                                    Text("${formatDate(t.transfer.transactionDate)} · unused ${Money.formatIndian(t.unusedFromTransfer, true)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(Money.formatIndian(t.transfer.amount, true), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    StatusPill(enumLabel(t.status), if (t.status.name == "RECONCILED") "ok" else if (t.status.name == "MISMATCH") "mismatch" else "pending")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmArchive) {
        ConfirmDialog(
            title = "Archive account?",
            message = "Archiving ${account.code} hides it from new entries and calculations. Blocked while active applications, transfers, refunds, returns or bank credits reference it.",
            confirmLabel = "Archive", destructive = true,
            onConfirm = {
                scope.launch {
                    try { repo.archiveAccount(account.id) }
                    catch (e: DependencyBlockedException) { blockMsg = e.message }
                    catch (e: LedgerException) { blockMsg = e.message }
                }
            },
            onDismiss = { confirmArchive = false },
        )
    }
    if (confirmRestore) {
        ConfirmDialog(
            title = "Restore account?",
            message = "Restoring ${account.code} makes it active again.",
            confirmLabel = "Restore",
            onConfirm = { scope.launch { runCatching { repo.restoreAccount(account.id) }.onFailure { blockMsg = it.message } } },
            onDismiss = { confirmRestore = false },
        )
    }
    blockMsg?.let { msg ->
        AlertDialog(
            onDismissRequest = { blockMsg = null },
            title = { Text("Cannot archive yet") },
            text = { Text(msg ?: "") },
            confirmButton = { TextButton(onClick = { blockMsg = null }) { Text("OK") } },
        )
    }
}

@Composable
fun AccountFormScreen(
    state: AppUiState,
    accountId: Long?,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val existing = accountId?.let { id -> state.active.accounts.firstOrNull { it.id == id } }
    var holder by remember(accountId) { mutableStateOf(existing?.holderName.orEmpty()) }
    var ownerType by remember(accountId) { mutableStateOf(existing?.ownerType ?: OwnerType.SELF) }
    var bank by remember(accountId) { mutableStateOf(existing?.bankName.orEmpty()) }
    var nickname by remember(accountId) { mutableStateOf(existing?.nickname.orEmpty()) }
    var demat by remember(accountId) { mutableStateOf(existing?.dematIdMasked.orEmpty()) }
    var upi by remember(accountId) { mutableStateOf(existing?.upiId.orEmpty()) }
    var platform by remember(accountId) { mutableStateOf(existing?.applicationPlatform.orEmpty()) }
    var status by remember(accountId) { mutableStateOf(existing?.status ?: AccountStatus.ACTIVE) }
    var remarks by remember(accountId) { mutableStateOf(existing?.remarks.orEmpty()) }
    var platformPicker by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun clear() {
        holder = ""; ownerType = OwnerType.SELF; bank = ""; nickname = ""; demat = ""
        upi = ""; platform = ""; status = AccountStatus.ACTIVE; remarks = ""
    }

    fun save() {
        if (saving) return
        saving = true
        scope.launch {
            try {
                val draft = Account(
                    id = existing?.id ?: 0, code = existing?.code.orEmpty(),
                    holderName = holder, ownerType = ownerType, bankName = bank, nickname = nickname,
                    dematIdMasked = demat, upiId = upi, applicationPlatform = platform,
                    status = status, remarks = remarks,
                )
                val saved = if (existing == null) repo.createAccount(draft) else repo.updateAccount(draft)
                onSaved(saved.id)
            } catch (e: Exception) {
                error = e.message ?: "Could not save account"
            } finally { saving = false }
        }
    }

    FormScaffold(
        title = if (existing == null) "Add Account" else "Edit ${existing.code}",
        onBack = onBack, onSave = { save() },
        onClear = if (existing == null) ({ clear() }) else null,
        saving = saving,
    ) {
        SectionCard(title = "Holder") {
            AppTextField(holder, { holder = it }, "Holder name *")
            Spacer(Modifier.height(8.dp))
            AppTextField(nickname, { nickname = it }, "Nickname *")
            Spacer(Modifier.height(8.dp))
            Text("Owner type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                OwnerType.entries.forEach { t ->
                    FilterChip(selected = ownerType == t, onClick = { ownerType = t }, label = { Text(enumLabel(t)) })
                }
            }
            Text(
                "Friend-owned accounts feed the friend pool when they receive sale credits. Self accounts are your own money.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionCard(title = "Banking & identifiers") {
            AppTextField(bank, { bank = it }, "Bank name")
            Spacer(Modifier.height(8.dp))
            AppTextField(demat, { demat = it }, "Demat ID (masked only, e.g. XXXX1234)")
            Spacer(Modifier.height(8.dp))
            AppTextField(upi, { upi = it }, "UPI ID")
            Spacer(Modifier.height(8.dp))
            PickerField(
                "Application platform",
                platform.takeIf { it.isNotBlank() },
                onClick = { platformPicker = true },
            )
            Spacer(Modifier.height(8.dp))
            Text("Account status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountStatus.entries.forEach { s ->
                    FilterChip(selected = status == s, onClick = { status = s }, label = { Text(enumLabel(s)) })
                }
            }
            Spacer(Modifier.height(8.dp))
            AppTextField(remarks, { remarks = it }, "Remarks", singleLine = false)
        }
        Text(
            "Security: never enter bank passwords, UPI PINs, OTPs, card numbers or full account numbers. Store only a masked Demat ID.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (platformPicker) {
        val values = state.lookupValues("APPLICATION_PLATFORM").ifEmpty { listOf("IPO App", "Broker App", "Bank App", "Other") }
        SearchablePickerDialog(
            title = "Application platform",
            options = values.mapIndexed { idx, v -> PickerOption(idx.toLong() + 1, v) },
            selectedId = values.indexOf(platform).takeIf { it >= 0 }?.toLong()?.plus(1),
            onSelect = { platform = if (it.id < 0) "" else it.title },
            onDismiss = { platformPicker = false },
            noneLabel = "None",
        )
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Cannot save account") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}
