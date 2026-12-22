package com.ipomanager.app.ui.funds

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ipomanager.app.data.repository.DependencyBlockedException
import com.ipomanager.app.data.repository.LedgerException
import com.ipomanager.app.data.repository.LedgerRepository
import com.ipomanager.app.data.repository.OverrideRequiredException
import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.components.*
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

@Composable
private fun FriendPoolCard(state: AppUiState) {
    val rec = state.engine.reconciliation()
    SectionCard(
        title = "Friend fund pool (all-time)",
        trailing = { StatusPill(rec.status, if (rec.status == "Reconciled") "reconciled" else "mismatch") },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("Available free", Money.formatIndian(rec.availableForNewIpo, false), Modifier.weight(1f), sub = if (rec.availableForNewIpo.signum() < 0) "Negative balance" else "With friend")
            MetricTile("Blocked in IPOs", Money.formatIndian(rec.blockedInActiveIpos, false), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("Invested in shares", Money.formatIndian(rec.investedInAllottedShares, false), Modifier.weight(1f))
            MetricTile("Refund pending", Money.formatIndian(rec.pendingRefundNotReleased, false), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        KeyValueMoneyRow("Transferred by me", rec.transferredByMe)
        KeyValueMoneyRow("Sale proceeds into friend accounts", rec.saleProceedsInFriendAccounts)
        KeyValueMoneyRow("Total reached friend", rec.totalReachedFriend)
        KeyValueMoneyRow("Returned to me (received)", rec.returnedToMeActuallyReceived)
        KeyValueMoneyRow("Accounted for", rec.totalAccountedFor)
        KeyValueMoneyRow("Unexplained difference", rec.unexplainedDifference, signed = true)
        if (rec.returnRequestedNotReceived.signum() > 0) {
            Spacer(Modifier.height(4.dp))
            Text("Returns requested but not yet received: ${Money.formatIndian(rec.returnRequestedNotReceived, true)} (no effect on balance until received).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (rec.unexplainedDifference.signum() != 0 || rec.availableForNewIpo.signum() < 0 || rec.status != "Reconciled") {
            Spacer(Modifier.height(8.dp))
            StatusPill("Reconciliation warning: ${if (rec.availableForNewIpo.signum() < 0) "negative free balance" else "difference " + Money.formatIndian(rec.unexplainedDifference, true)}", "mismatch")
        }
    }
}

@Composable
fun FundsScreen(
    state: AppUiState,
    repo: LedgerRepository,
    initialTab: Int,
    onAdd: (Int) -> Unit,
    onEditTransfer: (Long) -> Unit,
    onEditAllocation: (Long) -> Unit,
    onEditRefund: (Long) -> Unit,
    onEditReturn: (Long) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    var tab by remember(initialTab) { mutableStateOf(initialTab.coerceIn(0, 3)) }
    var showArchived by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val tabs = listOf("Transfers", "Allocations", "Refunds", "Returns")
    val activeSnapshot = state.active
    val source = if (showArchived) state.archived else activeSnapshot

    fun archiveAction(type: String, id: Long, block: suspend () -> Unit) {
        scope.launch {
            try { block() }
            catch (e: LedgerException) { message = e.message }
        }
    }

    ScreenScaffold(
        title = "Funds",
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAdd(tab) },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(when (tab) { 0 -> "Record transfer"; 1 -> "Allocate funds"; 2 -> "Record refund"; else -> "Record return" }) },
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp, divider = {}) {
                tabs.forEachIndexed { index, title ->
                    Tab(selected = tab == index, onClick = { tab = index }, text = { Text(title) })
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 100.dp)) {
                item { FriendPoolCard(state) }
                item {
                    SearchField(query, { query = it }, "Search code, reference, UTR or person")
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = showArchived, onCheckedChange = { showArchived = it })
                        Spacer(Modifier.width(8.dp))
                        Text("Show archived only", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                when (tab) {
                    0 -> {
                        val list = source.fundTransfers.filter {
                            query.isBlank() || listOfNotNull(it.code, it.receiver, it.utrReference, it.purpose, it.remarks).any { v -> v.contains(query.trim(), true) }
                        }.sortedBy { it.code }
                        if (list.isEmpty()) item { EmptyState(if (showArchived) "No archived transfers" else "No fund transfers", "Record money sent to your friend. Unused transfers show as pending until allocated or returned.") }
                        items(list, key = { it.id }) { t ->
                            val comp = state.engine.transfers.firstOrNull { it.transfer.id == t.id }
                            val sender = activeSnapshot.accounts.firstOrNull { it.id == t.senderAccountId }
                            val archived = t.archivedAt != null
                            SectionCard(modifier = Modifier.clickable { if (!archived) onEditTransfer(t.id) }) {
                                Row(Modifier.fillMaxWidth()) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${t.code} → ${t.receiver}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("${formatDate(t.transactionDate)}${if (t.transactionTime.isNotBlank()) " ${t.transactionTime}" else ""} · from ${sender?.holderName ?: "Unknown"} · ${t.transferMode.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(Money.formatIndian(t.amount, true), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        if (archived) StatusPill("Archived") else comp?.let {
                                            StatusPill(enumLabel(it.status), if (it.status == TransferStatus.RECONCILED) "reconciled" else if (it.status == TransferStatus.MISMATCH) "mismatch" else "pending")
                                        }
                                    }
                                }
                                if (!archived && comp != null) {
                                    Spacer(Modifier.height(6.dp))
                                    KeyValueMoneyRow("Linked to applications", comp.linkedToApplications)
                                    KeyValueMoneyRow("Released back via refunds", comp.releasedBack)
                                    KeyValueMoneyRow("Returned to me (received)", comp.returnedLinked)
                                    KeyValueMoneyRow("Unused from transfer", comp.unusedFromTransfer)
                                    if (t.utrReference != null) KeyValueRow("UTR / ref", t.utrReference!!)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        TextButton(onClick = { onEditTransfer(t.id) }) { Text("Edit") }
                                        TextButton(onClick = { archiveAction("Transfer", t.id) { repo.archiveTransfer(t.id) } }) { Text("Archive") }
                                    }
                                } else if (archived) {
                                    TextButton(onClick = { archiveAction("Transfer", t.id) { repo.restoreTransfer(t.id) } }) { Text("Restore") }
                                }
                            }
                        }
                    }
                    1 -> {
                        val list = source.fundAllocations.filter {
                            query.isBlank() || listOf(it.code, it.remarks).any { v -> v.contains(query.trim(), true) }
                        }.sortedBy { it.code }
                        if (list.isEmpty()) item { EmptyState(if (showArchived) "No archived allocations" else "No fund allocations", "Allocate friend funds to an application. One transfer can fund many applications and one application can use many transfers.") }
                        items(list, key = { it.id }) { a ->
                            val comp = state.engine.allocations.firstOrNull { it.allocation.id == a.id }
                            val app = activeSnapshot.applications.firstOrNull { it.id == a.applicationId }
                            val appComp = state.engine.applicationsById[a.applicationId]
                            val transfer = activeSnapshot.fundTransfers.firstOrNull { it.id == a.transferId }
                            val archived = a.archivedAt != null
                            SectionCard(modifier = Modifier.clickable { if (!archived) onEditAllocation(a.id) }) {
                                Row(Modifier.fillMaxWidth()) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${a.code} · ${appComp?.ipoName ?: app?.code ?: "Unknown application"}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("App ${app?.code ?: "—"} · Source ${transfer?.code ?: "Unattributed (pool)"} · ${formatDate(a.utilizationDate)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(Money.formatIndian(a.amountUsed, true), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        if (archived) StatusPill("Archived") else comp?.let { CheckPill(it.check) }
                                    }
                                }
                                if (!archived && comp != null) {
                                    Spacer(Modifier.height(6.dp))
                                    KeyValueMoneyRow("Released share via refunds", comp.releasedShare)
                                    KeyValueMoneyRow("Net still used", comp.netStillUsed)
                                    KeyValueMoneyRow("Friend free balance that day", comp.freeBalanceThatDay)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        TextButton(onClick = { onEditAllocation(a.id) }) { Text("Edit") }
                                        TextButton(onClick = { archiveAction("Allocation", a.id) { repo.archiveAllocation(a.id) } }) { Text("Archive") }
                                    }
                                } else if (archived) {
                                    TextButton(onClick = { archiveAction("Allocation", a.id) { repo.restoreAllocation(a.id) } }) { Text("Restore") }
                                }
                            }
                        }
                    }
                    2 -> {
                        val list = source.refunds.filter {
                            query.isBlank() || listOfNotNull(it.code, it.reference, it.remarks).any { v -> v.contains(query.trim(), true) }
                        }.sortedBy { it.code }
                        if (list.isEmpty()) item { EmptyState(if (showArchived) "No archived refunds" else "No refunds recorded", "Record actual money released after a rejection or partial allotment. This reduces blocked money and can restore friend free balance.") }
                        items(list, key = { it.id }) { r ->
                            val comp = state.engine.refunds.firstOrNull { it.refund.id == r.id }
                            val app = activeSnapshot.applications.firstOrNull { it.id == r.applicationId }
                            val appComp = state.engine.applicationsById[r.applicationId]
                            val account = activeSnapshot.accounts.firstOrNull { it.id == r.releasedToAccountId }
                            val archived = r.archivedAt != null
                            SectionCard(modifier = Modifier.clickable { if (!archived) onEditRefund(r.id) }) {
                                Row(Modifier.fillMaxWidth()) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${r.code} · ${comp?.ipoName ?: "Unknown IPO"}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("App ${app?.code ?: "—"} → ${account?.holderName ?: "Unknown account"} · ${formatDate(r.refundDate)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(Money.formatIndian(r.amountReleased, true), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        if (archived) StatusPill("Archived") else StatusPill(enumLabel(appComp?.status ?: ApplicationStatus.DRAFT))
                                    }
                                }
                                if (!archived) {
                                    Text("Freed with friend: ${Money.formatIndian(comp?.freedWithFriend ?: BigDecimal.ZERO, true)} · Application ${app?.code ?: "—"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (!r.reference.isNullOrBlank()) Text("Reference: ${r.reference}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        TextButton(onClick = { onEditRefund(r.id) }) { Text("Edit") }
                                        TextButton(onClick = { archiveAction("Refund", r.id) { repo.archiveRefund(r.id) } }) { Text("Archive") }
                                    }
                                } else {
                                    TextButton(onClick = { archiveAction("Refund", r.id) { repo.restoreRefund(r.id) } }) { Text("Restore") }
                                }
                            }
                        }
                    }
                    else -> {
                        val list = source.returns.filter {
                            query.isBlank() || listOfNotNull(it.code, it.utrReference, it.remarks).any { v -> v.contains(query.trim(), true) }
                        }.sortedBy { it.code }
                        if (list.isEmpty()) item { EmptyState(if (showArchived) "No archived returns" else "No returns recorded", "Requested returns do not affect the friend balance. Only Received returns with a received date reduce it.") }
                        items(list, key = { it.id }) { r ->
                            val comp = state.engine.returns.firstOrNull { it.record.id == r.id }
                            val transfer = activeSnapshot.fundTransfers.firstOrNull { it.id == r.transferId }
                            val account = activeSnapshot.accounts.firstOrNull { it.id == r.receivedInAccountId }
                            val archived = r.archivedAt != null
                            SectionCard(modifier = Modifier.clickable { if (!archived) onEditReturn(r.id) }) {
                                Row(Modifier.fillMaxWidth()) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${r.code} · ${enumLabel(r.status)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("Requested ${formatDate(r.requestDate)}${if (r.receivedDate != null) " · Received ${formatDate(r.receivedDate)}" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(Money.formatIndian(r.amount, true), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        if (archived) StatusPill("Archived") else comp?.let { CheckPill(it.check) }
                                    }
                                }
                                if (!archived) {
                                    if (transfer != null || account != null) {
                                        Text("Source: ${transfer?.code ?: "Unlinked"} · Received in: ${account?.holderName ?: "Not specified"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (r.status == ReturnStatus.RECEIVED) Text("Actually received: ${Money.formatIndian(comp?.actuallyReceived ?: r.amount, true)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (r.status == ReturnStatus.REQUESTED) Text("Requested, not received — no effect on friend balance.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        TextButton(onClick = { onEditReturn(r.id) }) { Text("Edit") }
                                        TextButton(onClick = { archiveAction("Return", r.id) { repo.archiveReturn(r.id) } }) { Text("Archive") }
                                    }
                                } else {
                                    TextButton(onClick = { archiveAction("Return", r.id) { repo.restoreReturn(r.id) } }) { Text("Restore") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    message?.let {
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("Action blocked") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}

@Composable
fun TransferFormScreen(
    state: AppUiState,
    transferId: Long?,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val existing = transferId?.let { id -> state.active.fundTransfers.firstOrNull { it.id == id } }
    val accounts = state.active.accounts.sortedBy { it.code }
    var date by remember(transferId) { mutableStateOf(existing?.transactionDate ?: state.today) }
    var time by remember(transferId) { mutableStateOf(existing?.transactionTime.orEmpty()) }
    var amount by remember(transferId) { mutableStateOf(existing?.amount?.toPlainString().orEmpty()) }
    var mode by remember(transferId) { mutableStateOf(existing?.transferMode.orEmpty()) }
    var senderId by remember(transferId) { mutableStateOf(existing?.senderAccountId ?: accounts.firstOrNull { it.ownerType == OwnerType.SELF }?.id ?: accounts.firstOrNull()?.id) }
    var receiver by remember(transferId) { mutableStateOf(existing?.receiver.orEmpty()) }
    var utr by remember(transferId) { mutableStateOf(existing?.utrReference.orEmpty()) }
    var purpose by remember(transferId) { mutableStateOf(existing?.purpose.orEmpty()) }
    var remarks by remember(transferId) { mutableStateOf(existing?.remarks.orEmpty()) }
    var picker by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var warningConfirm by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scope = rememberCoroutineScope()
    val sender = accounts.firstOrNull { it.id == senderId }
    val parsedAmount = parseMoneyInput(amount)

    fun doSave() {
        if (saving) return
        if (senderId == null) { error = "Select a sender account"; return }
        saving = true
        scope.launch {
            try {
                val draft = FundTransfer(
                    id = existing?.id ?: 0, code = existing?.code.orEmpty(),
                    transactionDate = date, transactionTime = time,
                    amount = parsedAmount ?: BigDecimal.ZERO, transferMode = mode,
                    senderAccountId = senderId!!, receiver = receiver, utrReference = utr.takeIf { it.isNotBlank() },
                    purpose = purpose, remarks = remarks,
                )
                val saved = if (existing == null) repo.createTransfer(draft) else repo.updateTransfer(draft)
                onSaved(saved.id)
            } catch (e: Exception) {
                error = e.message ?: "Could not save transfer"
            } finally { saving = false }
        }
    }

    FormScaffold(
        title = if (existing == null) "Record Fund Transfer" else "Edit ${existing.code}",
        onBack = onBack, onSave = {
            if (sender != null && sender.ownerType != OwnerType.SELF) {
                warningConfirm = { doSave() }
            } else doSave()
        },
        onClear = if (existing == null) ({
            date = state.today; time = ""; amount = ""; mode = ""; receiver = ""
            utr = ""; purpose = ""; remarks = ""
            senderId = accounts.firstOrNull { it.ownerType == OwnerType.SELF }?.id ?: accounts.firstOrNull()?.id
        }) else null,
        saving = saving,
    ) {
        SectionCard(title = "Transfer details") {
            AppDateField("Transaction date *", date, { if (it != null) date = it })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(amount, { amount = it }, "Amount *", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
                AppTextField(time, { v -> time = v.filter { it.isDigit() || it == ':' }.take(5) }, "Time (HH:mm)", Modifier.weight(1f), KeyboardType.Number, supportingText = "24-hour, optional")
            }
            Spacer(Modifier.height(8.dp))
            PickerField(
                "Sender account *", sender?.let { "${it.code} | ${it.holderName} (${enumLabel(it.ownerType)})" }, { picker = "sender" },
                supportingText = if (sender != null && sender.ownerType != OwnerType.SELF) "Warning: sender is not a Self account. You will be asked to confirm." else null,
            )
            Spacer(Modifier.height(8.dp))
            PickerField("Transfer mode", mode.takeIf { it.isNotBlank() }, { picker = "mode" })
            Spacer(Modifier.height(8.dp))
            AppTextField(receiver, { receiver = it }, "Receiver *")
            Spacer(Modifier.height(8.dp))
            AppTextField(utr, { utr = it }, "UTR / reference")
            Spacer(Modifier.height(8.dp))
            AppTextField(purpose, { purpose = it }, "Purpose")
            Spacer(Modifier.height(8.dp))
            AppTextField(remarks, { remarks = it }, "Remarks", singleLine = false)
        }
        CalculatedCard {
            KeyValueMoneyRow("Transfer amount", parsedAmount ?: BigDecimal.ZERO)
            if (existing != null) {
                val comp = state.engine.transfers.firstOrNull { it.transfer.id == existing.id }
                if (comp != null) {
                    KeyValueMoneyRow("Already linked to applications", comp.linkedToApplications)
                    KeyValueMoneyRow("Released back via refunds", comp.releasedBack)
                    KeyValueMoneyRow("Returned to me", comp.returnedLinked)
                    KeyValueMoneyRow("Unused from this transfer", comp.unusedFromTransfer)
                }
            }
        }
    }
    if (picker != null) {
        when (picker) {
            "sender" -> SearchablePickerDialog(
                title = "Sender account",
                options = accounts.map { PickerOption(it.id, "${it.code} | ${it.holderName}", "${it.nickname} · ${enumLabel(it.ownerType)}") },
                selectedId = senderId, onSelect = { senderId = it.id }, onDismiss = { picker = null },
            )
            "mode" -> {
                val values = state.lookupValues("TRANSFER_MODE").ifEmpty { listOf("UPI", "Bank Transfer", "Cash", "Other") }
                SearchablePickerDialog(
                    title = "Transfer mode",
                    options = values.mapIndexed { i, v -> PickerOption(i.toLong() + 1, v) },
                    selectedId = values.indexOf(mode).takeIf { it >= 0 }?.toLong()?.plus(1),
                    onSelect = { mode = it.title }, onDismiss = { picker = null },
                )
            }
        }
    }
    warningConfirm?.let { cont ->
        AlertDialog(
            onDismissRequest = { warningConfirm = null },
            title = { Text("Sender is not a Self account") },
            text = { Text("${sender?.holderName} is marked ${enumLabel(sender?.ownerType ?: OwnerType.OTHER)}. Sending from a non-Self account is recorded but flagged for review. Continue?") },
            confirmButton = { TextButton(onClick = { warningConfirm = null; cont() }) { Text("Continue") } },
            dismissButton = { TextButton(onClick = { warningConfirm = null }) { Text("Cancel") } },
        )
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Cannot save transfer") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}

@Composable
fun AllocationFormScreen(
    state: AppUiState,
    allocationId: Long?,
    presetAppId: Long?,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val existing = allocationId?.let { id -> state.active.fundAllocations.firstOrNull { it.id == id } }
    val apps = state.active.applications.sortedBy { it.code }
    val transfers = state.active.fundTransfers.sortedBy { it.code }
    var appId by remember(allocationId) { mutableStateOf(existing?.applicationId ?: presetAppId ?: apps.firstOrNull()?.id) }
    var transferId by remember(allocationId) { mutableStateOf(existing?.transferId) }
    var amount by remember(allocationId) { mutableStateOf(existing?.amountUsed?.toPlainString().orEmpty()) }
    var date by remember(allocationId) { mutableStateOf(existing?.utilizationDate ?: state.today) }
    var remarks by remember(allocationId) { mutableStateOf(existing?.remarks.orEmpty()) }
    var picker by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var overrideInfo by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val selectedApp = apps.firstOrNull { it.id == appId }
    val appComp = appId?.let { state.engine.applicationsById[it] }
    val selectedTransfer = transfers.firstOrNull { it.id == transferId }
    val transferComp = transferId?.let { id -> state.engine.transfers.firstOrNull { it.transfer.id == id } }
    val alreadyLinked = appComp?.let { comp ->
        Money.round2(state.active.fundAllocations.filter { it.applicationId == comp.app.id && it.id != existing?.id }
            .fold(BigDecimal.ZERO) { acc, a -> acc + a.amountUsed })
    } ?: BigDecimal.ZERO
    val parsedAmount = parseMoneyInput(amount) ?: BigDecimal.ZERO
    val rec = state.engine.reconciliation()

    fun attempt(overrideReason: String?) {
        if (saving) return
        saving = true
        scope.launch {
            try {
                val draft = FundAllocation(
                    id = existing?.id ?: 0, code = existing?.code.orEmpty(),
                    transferId = transferId, applicationId = appId ?: 0,
                    amountUsed = parseMoneyInput(amount) ?: BigDecimal.ZERO,
                    utilizationDate = date, remarks = remarks,
                )
                val saved = if (existing == null) repo.createAllocation(draft, overrideReason)
                else repo.updateAllocation(draft, overrideReason)
                onSaved(saved.id)
            } catch (e: OverrideRequiredException) {
                overrideInfo = e.message ?: "Override required"
            } catch (e: Exception) {
                error = e.message ?: "Could not save allocation"
            } finally { saving = false }
        }
    }

    FormScaffold(
        title = if (existing == null) "Allocate Friend Funds" else "Edit ${existing.code}",
        onBack = onBack, onSave = { if (appId == null) error = "Select an application" else attempt(null) },
        onClear = if (existing == null) ({
            appId = presetAppId ?: apps.firstOrNull()?.id; transferId = null; amount = ""; date = state.today; remarks = ""
        }) else null,
        saving = saving,
    ) {
        SectionCard(title = "Allocation") {
            PickerField(
                "Application *", selectedApp?.let { "${it.code} | ${appComp?.ipoName ?: "Unknown IPO"}" }, { picker = "app" },
                supportingText = appComp?.let { "${it.accountHolder} · ${enumLabel(it.app.applicationMethod)} · app amount ${Money.formatIndian(it.applicationAmount, true)} · linked already ${Money.formatIndian(alreadyLinked, true)}" },
            )
            Spacer(Modifier.height(8.dp))
            PickerField(
                "Source transfer (optional)",
                selectedTransfer?.let { "${it.code} · ${Money.formatIndian(it.amount, true)} to ${it.receiver}" } ?: "Unattributed (pool)",
                { picker = "transfer" },
                supportingText = selectedTransfer?.let { t ->
                    val linkedToT = state.active.fundAllocations.filter { it.transferId == t.id && it.id != existing?.id }.fold(BigDecimal.ZERO) { acc, a -> acc + a.amountUsed }
                    "Amount ${Money.formatIndian(t.amount, true)} · linked ${Money.formatIndian(linkedToT, true)} · unused ${Money.formatIndian(Money.round2(t.amount - linkedToT), true)}"
                },
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(amount, { amount = it }, "Amount used *", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
                AppDateField("Utilization date *", date, { if (it != null) date = it }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            AppTextField(remarks, { remarks = it }, "Remarks", singleLine = false)
        }
        CalculatedCard {
            if (appComp != null) {
                KeyValueMoneyRow("Application amount", appComp.applicationAmount)
                KeyValueMoneyRow("Already linked (other rows)", alreadyLinked)
                KeyValueMoneyRow("Remaining needed", Money.max0(Money.round2(appComp.applicationAmount - alreadyLinked)))
            }
            if (transferComp != null) {
                KeyValueMoneyRow("Source transfer unused", transferComp.unusedFromTransfer)
            }
            KeyValueMoneyRow("Friend pool free balance", rec.availableForNewIpo)
            Spacer(Modifier.height(4.dp))
            Text(
                "Guideline: allocations to a Self application, above the application amount, or above the source transfer require an explicit override reason.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (picker != null) {
        when (picker) {
            "app" -> SearchablePickerDialog(
                title = "Select application",
                options = apps.map { a ->
                    val c = state.engine.applicationsById[a.id]
                    PickerOption(a.id, "${a.code} | ${c?.ipoName ?: "Unknown IPO"}", "${c?.accountHolder ?: ""} · ${enumLabel(a.applicationMethod)} · ${Money.formatIndian(c?.applicationAmount ?: BigDecimal.ZERO, true)} · linked ${Money.formatIndian(c?.friendFundsLinked ?: BigDecimal.ZERO, true)}")
                },
                selectedId = appId, onSelect = { appId = it.id }, onDismiss = { picker = null },
            )
            "transfer" -> SearchablePickerDialog(
                title = "Source transfer",
                options = transfers.map { t ->
                    val used = state.active.fundAllocations.filter { it.transferId == t.id && it.id != existing?.id }.fold(BigDecimal.ZERO) { acc, a -> acc + a.amountUsed }
                    PickerOption(t.id, "${t.code} · ${Money.formatIndian(t.amount, true)}", "Unused ${Money.formatIndian(Money.round2(t.amount - used), true)} · to ${t.receiver}")
                },
                selectedId = transferId,
                onSelect = { transferId = if (it.id < 0) null else it.id },
                onDismiss = { picker = null },
                noneLabel = "Unattributed (pool)",
            )
        }
    }
    overrideInfo?.let { msg ->
        OverrideReasonDialog(
            title = "Override required",
            reasons = listOf(msg.replace("Override required:", "").trim()),
            onConfirm = { reason -> overrideInfo = null; attempt(reason) },
            onDismiss = { overrideInfo = null },
        )
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Cannot save allocation") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}

@Composable
fun RefundFormScreen(
    state: AppUiState,
    refundId: Long?,
    presetAppId: Long?,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val existing = refundId?.let { id -> state.active.refunds.firstOrNull { it.id == id } }
    val apps = state.active.applications.sortedBy { it.code }
    val accounts = state.active.accounts.sortedBy { it.code }
    var appId by remember(refundId) { mutableStateOf(existing?.applicationId ?: presetAppId ?: apps.firstOrNull()?.id) }
    var date by remember(refundId) { mutableStateOf(existing?.refundDate ?: state.today) }
    var amount by remember(refundId) { mutableStateOf(existing?.amountReleased?.toPlainString().orEmpty()) }
    var accountId by remember(refundId) {
        mutableStateOf(existing?.releasedToAccountId ?: presetAppId?.let { id -> state.active.applications.firstOrNull { it.id == id }?.accountId } ?: accounts.firstOrNull()?.id)
    }
    var reference by remember(refundId) { mutableStateOf(existing?.reference.orEmpty()) }
    var remarks by remember(refundId) { mutableStateOf(existing?.remarks.orEmpty()) }
    var picker by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var overrideMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val app = apps.firstOrNull { it.id == appId }
    val appComp = appId?.let { state.engine.applicationsById[it] }
    val account = accounts.firstOrNull { it.id == accountId }
    val parsedAmount = parseMoneyInput(amount) ?: BigDecimal.ZERO

    // Eligible copy for preview (same formula as repository validation)
    val otherReleased = state.active.refunds.filter { it.applicationId == appId && it.id != existing?.id }
        .fold(BigDecimal.ZERO) { acc, r -> acc + r.amountReleased }
    val eligible = appComp?.let { c ->
        val committed = when {
            c.app.applicationMethod == ApplicationMethod.FRIEND -> c.friendFundsLinked
            c.app.mandateStatus == MandateStatus.APPROVED -> c.applicationAmount
            else -> BigDecimal.ZERO
        }
        Money.max0(Money.round2(committed - c.actualDebit - otherReleased))
    } ?: BigDecimal.ZERO

    fun attempt(overrideReason: String?) {
        if (saving) return
        if (appId == null || accountId == null) { error = "Select application and released-to account"; return }
        saving = true
        scope.launch {
            try {
                val draft = Refund(
                    id = existing?.id ?: 0, code = existing?.code.orEmpty(),
                    applicationId = appId!!, refundDate = date,
                    amountReleased = parsedAmount, releasedToAccountId = accountId!!,
                    reference = reference.takeIf { it.isNotBlank() }, remarks = remarks,
                )
                val saved = if (existing == null) repo.createRefund(draft, overrideReason)
                else repo.updateRefund(draft, overrideReason)
                onSaved(saved.id)
            } catch (e: OverrideRequiredException) {
                overrideMsg = e.message ?: "Override required"
            } catch (e: Exception) {
                error = e.message ?: "Could not save refund"
            } finally { saving = false }
        }
    }

    FormScaffold(
        title = if (existing == null) "Record Refund / Unblock" else "Edit ${existing.code}",
        onBack = onBack,
        onSave = { attempt(null) },
        onClear = if (existing == null) ({
            appId = presetAppId ?: apps.firstOrNull()?.id
            accountId = presetAppId?.let { id -> state.active.applications.firstOrNull { it.id == id }?.accountId } ?: accounts.firstOrNull()?.id
            date = state.today; amount = ""; reference = ""; remarks = ""
        }) else null,
        saving = saving,
    ) {
        SectionCard(title = "Refund details") {
            PickerField(
                "Application *", app?.let { "${it.code} | ${appComp?.ipoName ?: "Unknown IPO"}" }, { picker = "app" },
                supportingText = appComp?.let { "${it.accountHolder} · ${enumLabel(it.app.applicationMethod)} · ${enumLabel(it.status)}" },
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(amount, { amount = it }, "Amount released *", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
                AppDateField("Refund date *", date, { if (it != null) date = it }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            PickerField(
                "Released to account *", account?.let { "${it.code} | ${it.holderName} (${enumLabel(it.ownerType)})" }, { picker = "account" },
            )
            Spacer(Modifier.height(8.dp))
            AppTextField(reference, { reference = it }, "Bank / UTR reference")
            Spacer(Modifier.height(8.dp))
            AppTextField(remarks, { remarks = it }, "Remarks", singleLine = false)
        }
        CalculatedCard {
            if (appComp != null) {
                KeyValueMoneyRow("Money committed", appComp.moneyCommitted)
                KeyValueMoneyRow("Actual debit", appComp.actualDebit)
                KeyValueMoneyRow("Already released (other rows)", otherReleased)
                KeyValueMoneyRow("Eligible remaining", eligible)
                KeyValueMoneyRow("Refund pending after this", Money.max0(Money.round2(appComp.refundPending - parsedAmount)))
                KeyValueMoneyRow("Friend pool free balance (now)", state.engine.reconciliation().availableForNewIpo)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "A refund records actual money returned; it is not a new transfer. For friend-funded applications, it releases the proportional allocation share and can restore friend free balance.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (parsedAmount > eligible) {
                Spacer(Modifier.height(4.dp))
                Text("Entered amount exceeds currently eligible refund — an override reason will be required.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (picker != null) {
        when (picker) {
            "app" -> SearchablePickerDialog(
                title = "Select application",
                options = apps.map { a ->
                    val c = state.engine.applicationsById[a.id]
                    PickerOption(a.id, "${a.code} | ${c?.ipoName ?: "Unknown IPO"}", "${c?.accountHolder ?: ""} · ${enumLabel(c?.status ?: ApplicationStatus.DRAFT)} · refund pending ${Money.formatIndian(c?.refundPending ?: BigDecimal.ZERO, true)}")
                },
                selectedId = appId,
                onSelect = { opt ->
                    appId = opt.id
                    appComp?.app?.accountId?.let { accountId = it }
                },
                onDismiss = { picker = null },
            )
            "account" -> SearchablePickerDialog(
                title = "Released-to account",
                options = accounts.map { PickerOption(it.id, "${it.code} | ${it.holderName}", "${it.nickname} · ${enumLabel(it.ownerType)}") },
                selectedId = accountId, onSelect = { accountId = it.id }, onDismiss = { picker = null },
            )
        }
    }
    overrideMsg?.let { msg ->
        OverrideReasonDialog(
            title = "Refund override required",
            reasons = listOf(msg.replace("Override required:", "").trim()),
            onConfirm = { reason -> overrideMsg = null; attempt(reason) },
            onDismiss = { overrideMsg = null },
        )
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Cannot save refund") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}

@Composable
fun ReturnFormScreen(
    state: AppUiState,
    returnId: Long?,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val existing = returnId?.let { id -> state.active.returns.firstOrNull { it.id == id } }
    val transfers = state.active.fundTransfers.sortedBy { it.code }
    val accounts = state.active.accounts.sortedBy { it.code }
    var requestDate by remember(returnId) { mutableStateOf(existing?.requestDate ?: state.today) }
    var amount by remember(returnId) { mutableStateOf(existing?.amount?.toPlainString().orEmpty()) }
    var status by remember(returnId) { mutableStateOf(existing?.status ?: ReturnStatus.REQUESTED) }
    var receivedDate by remember(returnId) { mutableStateOf(existing?.receivedDate) }
    var transferId by remember(returnId) { mutableStateOf(existing?.transferId) }
    var accountId by remember(returnId) { mutableStateOf(existing?.receivedInAccountId) }
    var utr by remember(returnId) { mutableStateOf(existing?.utrReference.orEmpty()) }
    var remarks by remember(returnId) { mutableStateOf(existing?.remarks.orEmpty()) }
    var picker by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val parsedAmount = parseMoneyInput(amount) ?: BigDecimal.ZERO
    val transfer = transfers.firstOrNull { it.id == transferId }
    val account = accounts.firstOrNull { it.id == accountId }

    fun save() {
        if (saving) return
        saving = true
        scope.launch {
            try {
                val draft = ReturnRecord(
                    id = existing?.id ?: 0, code = existing?.code.orEmpty(),
                    requestDate = requestDate, amount = parsedAmount, status = status,
                    receivedDate = if (status == ReturnStatus.RECEIVED) receivedDate else null,
                    transferId = transferId, receivedInAccountId = accountId,
                    utrReference = utr.takeIf { it.isNotBlank() }, remarks = remarks,
                )
                val saved = if (existing == null) repo.createReturn(draft) else repo.updateReturn(draft)
                onSaved(saved.id)
            } catch (e: Exception) {
                error = e.message ?: "Could not save return"
            } finally { saving = false }
        }
    }

    FormScaffold(
        title = if (existing == null) "Record Return" else "Edit ${existing.code}",
        onBack = onBack, onSave = { save() },
        onClear = if (existing == null) ({
            requestDate = state.today; amount = ""; status = ReturnStatus.REQUESTED
            receivedDate = null; transferId = null; accountId = null; utr = ""; remarks = ""
        }) else null,
        saving = saving,
    ) {
        SectionCard(title = "Return details") {
            AppDateField("Request date *", requestDate, { if (it != null) requestDate = it })
            Spacer(Modifier.height(8.dp))
            AppTextField(amount, { amount = it }, "Amount *", keyboardType = KeyboardType.Decimal, prefix = "₹")
            Spacer(Modifier.height(8.dp))
            Text("Status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReturnStatus.entries.forEach { st ->
                    FilterChip(
                        selected = status == st,
                        onClick = { status = st; if (st == ReturnStatus.RECEIVED && receivedDate == null) receivedDate = state.today },
                        label = { Text(enumLabel(st)) },
                    )
                }
            }
            Text(
                when (status) {
                    ReturnStatus.REQUESTED -> "Requested, not received: shown as pending and has NO effect on the friend balance."
                    ReturnStatus.RECEIVED -> "Received money reduces the friend balance and requires a received date."
                    ReturnStatus.CANCELLED -> "Cancelled returns have no effect on any balance."
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (status == ReturnStatus.RECEIVED) {
                Spacer(Modifier.height(8.dp))
                AppDateField("Received date *", receivedDate, { receivedDate = it }, supportingText = "Required when status is Received")
            }
            Spacer(Modifier.height(8.dp))
            PickerField("Source transfer (optional)", transfer?.let { "${it.code} · ${Money.formatIndian(it.amount, true)}" }, { picker = "transfer" })
            Spacer(Modifier.height(8.dp))
            PickerField("Received-in account (optional)", account?.let { "${it.code} | ${it.holderName} (${enumLabel(it.ownerType)})" }, { picker = "account" })
            Spacer(Modifier.height(8.dp))
            AppTextField(utr, { utr = it }, "UTR / reference")
            Spacer(Modifier.height(8.dp))
            AppTextField(remarks, { remarks = it }, "Remarks", singleLine = false)
        }
        CalculatedCard {
            KeyValueRow("Effect on balances", if (status == ReturnStatus.RECEIVED) "Reduces friend free balance by ${Money.formatIndian(parsedAmount, true)}" else "No effect")
            KeyValueMoneyRow("Friend pool free balance (now)", state.engine.reconciliation().availableForNewIpo)
            KeyValueMoneyRow("Balance after this return", if (status == ReturnStatus.RECEIVED)
                Money.round2(state.engine.reconciliation().availableForNewIpo - parsedAmount) else state.engine.reconciliation().availableForNewIpo)
        }
    }
    if (picker != null) {
        when (picker) {
            "transfer" -> SearchablePickerDialog(
                title = "Source transfer",
                options = transfers.map { PickerOption(it.id, "${it.code} · ${Money.formatIndian(it.amount, true)}", "${formatDate(it.transactionDate)} · to ${it.receiver}") },
                selectedId = transferId, onSelect = { transferId = if (it.id < 0) null else it.id },
                onDismiss = { picker = null }, noneLabel = "None (unlinked)",
            )
            "account" -> SearchablePickerDialog(
                title = "Received-in account",
                options = accounts.map { PickerOption(it.id, "${it.code} | ${it.holderName}", "${it.nickname} · ${enumLabel(it.ownerType)}") },
                selectedId = accountId, onSelect = { accountId = if (it.id < 0) null else it.id },
                onDismiss = { picker = null }, noneLabel = "None",
            )
        }
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Cannot save return") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}
