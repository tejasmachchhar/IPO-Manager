package com.ipomanager.app.ui.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ipomanager.app.data.repository.DependencyBlockedException
import com.ipomanager.app.data.repository.LedgerException
import com.ipomanager.app.data.repository.LedgerRepository
import com.ipomanager.app.domain.calc.ApplicationComputed
import com.ipomanager.app.domain.calc.CheckSeverity
import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.components.*
import com.ipomanager.app.ui.theme.GainGreen
import com.ipomanager.app.ui.theme.LossRed
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

@Composable
fun ApplicationListScreen(
    state: AppUiState,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var pendingOnly by remember { mutableStateOf(false) }
    var statusFilter by remember { mutableStateOf<ApplicationStatus?>(null) }
    var methodFilter by remember { mutableStateOf<ApplicationMethod?>(null) }
    val source = if (showArchived) state.archived.applications else state.active.applications
    val computed = state.engine.applicationsById
    val archivedList = if (showArchived) source.map { app ->
        val comp = computed[app.id]
        app to comp
    } else source.map { app -> app to computed[app.id] }

    val filtered = archivedList.filter { (app, comp) ->
        (methodFilter == null || app.applicationMethod == methodFilter) &&
            (statusFilter == null || comp?.status == statusFilter) &&
            (!pendingOnly || (comp != null && (comp.rowCheck.severity != CheckSeverity.OK ||
                comp.refundPending.signum() > 0 || comp.saleCreditPending.signum() > 0))) &&
            (query.isBlank() || listOfNotNull(
                app.code, app.applicationNumber, app.upiPaymentRef, comp?.ipoName, comp?.ipoCode,
                app.appliedThrough, comp?.accountHolder, comp?.ipo?.code,
            ).any { it.contains(query.trim(), true) })
    }.sortedByDescending { (it.first.applicationDate) }

    ScreenScaffold(
        title = "Applications",
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add Application") },
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            SearchField(query, { query = it }, "Search app no., IPO, holder, UTR/UPI ref")
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("All status") })
                ApplicationStatus.entries.forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text(enumLabel(st)) },
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(selected = methodFilter == null, onClick = { methodFilter = null }, label = { Text("Self + Friend") })
                FilterChip(selected = methodFilter == ApplicationMethod.SELF, onClick = { methodFilter = ApplicationMethod.SELF }, label = { Text("Self") })
                FilterChip(selected = methodFilter == ApplicationMethod.FRIEND, onClick = { methodFilter = ApplicationMethod.FRIEND }, label = { Text("Friend") })
                FilterChip(selected = pendingOnly, onClick = { pendingOnly = !pendingOnly }, label = { Text("Needs attention") })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = showArchived, onCheckedChange = { showArchived = it })
                Spacer(Modifier.width(8.dp))
                Text("Show archived only", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Text("${filtered.size} application(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            if (filtered.isEmpty()) {
                EmptyState(
                    if (showArchived) "No archived applications" else "No applications match",
                    "Add an IPO application or adjust the search and filters.",
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 100.dp)) {
                    items(filtered, key = { it.first.id }) { (app, comp) ->
                        ApplicationCard(app, comp, onClick = { onOpen(app.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ApplicationCard(app: Application, comp: ApplicationComputed?, onClick: () -> Unit) {
    SectionCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(comp?.ipoName ?: "Unknown IPO", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("${app.code} · ${comp?.accountHolder ?: "Unknown account"}${if (!app.applicationNumber.isNullOrBlank()) " · App# ${app.applicationNumber}" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                StatusPill(enumLabel(comp?.status ?: ApplicationStatus.DRAFT), comp?.status?.name?.lowercase() ?: "draft")
                StatusPill(enumLabel(app.applicationMethod), if (app.applicationMethod == ApplicationMethod.FRIEND) "action" else "neutral")
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Application", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Money.formatIndian(comp?.applicationAmount ?: BigDecimal.ZERO, true), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
            Column {
                Text("Shares", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${comp?.sharesAllotted ?: 0} / ${comp?.sharesApplied ?: (app.lots * (comp?.ipo?.lotSize ?: 0))}", style = MaterialTheme.typography.bodyMedium)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Net P/L", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(comp?.netRealisedPnl ?: BigDecimal.ZERO, signed = true)
            }
        }
        if (comp != null && comp.rowCheck.severity != CheckSeverity.OK) {
            Spacer(Modifier.height(6.dp))
            StatusPill(comp.rowCheck.message, if (comp.rowCheck.severity == CheckSeverity.MISMATCH) "mismatch" else if (comp.rowCheck.severity == CheckSeverity.ACTION_REQUIRED) "action" else "pending")
        }
        if (comp != null && comp.refundPending.signum() > 0) {
            Spacer(Modifier.height(3.dp))
            Text("Refund pending ${Money.formatIndian(comp.refundPending, true)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (comp != null && comp.saleCreditPending.signum() > 0) {
            Spacer(Modifier.height(3.dp))
            Text("Bank credit pending ${Money.formatIndian(comp.saleCreditPending, true)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ApplicationDetailScreen(
    state: AppUiState,
    appId: Long,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onAllocate: (Long) -> Unit,
    onRefund: (Long) -> Unit,
    onAllotment: (Long) -> Unit,
    onSale: (Long) -> Unit,
    onCredit: (Long, Long) -> Unit,
    onOpenIpo: (Long) -> Unit,
    onOpenAllotment: (Long) -> Unit,
    onOpenSale: (Long) -> Unit,
) {
    val comp = state.engine.applicationsById[appId]
    val archivedApp = state.archived.applications.firstOrNull { it.id == appId }
    val app = comp?.app ?: archivedApp
    var confirmArchive by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }
    var deleteAllotmentId by remember { mutableStateOf<Long?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageTitle by remember { mutableStateOf("Notice") }
    val scope = rememberCoroutineScope()

    if (app == null) {
        ScreenScaffold(title = "Application", onBack = onBack) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState("Application not found", "It may have been removed or is unavailable.")
            }
        }
        return
    }
    val appIssues = state.issues.filter { it.recordType == "APPLICATION" && it.recordCode == app.code }
    ScreenScaffold(
        title = app.code,
        onBack = onBack,
        actions = {
            if (archivedApp == null) {
                IconButton(onClick = { onEdit(app.id) }) { Icon(Icons.Default.Edit, contentDescription = "Edit application") }
                TextButton(onClick = { confirmArchive = true }) { Text("Archive") }
            } else TextButton(onClick = { confirmRestore = true }) { Text("Restore") }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (archivedApp != null) StatusPill("Archived — excluded from calculations")
            if (comp != null) {
                SectionCard(title = "Application summary") {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(comp.ipoName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("${comp.ipoCode} · ${comp.accountHolder}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusPill(enumLabel(comp.status), comp.status.name.lowercase())
                            CheckPill(comp.rowCheck)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyValueRow("Application date", formatDate(app.applicationDate))
                    KeyValueRow("Method", enumLabel(app.applicationMethod))
                    KeyValueRow("Stage", enumLabel(app.applicationStage))
                    KeyValueRow("Mandate status", enumLabel(app.mandateStatus))
                    KeyValueRow("IPO price used", comp.ipoPrice?.let { Money.formatIndian(it, true) } ?: "—")
                    if (app.priceOverride != null) KeyValueRow("Price override", Money.formatIndian(app.priceOverride, true))
                    KeyValueRow("Lots × lot size", "${app.lots} × ${comp.ipo?.lotSize ?: 0} = ${comp.sharesApplied} shares")
                    if (!app.applicationNumber.isNullOrBlank()) KeyValueRow("Application number", app.applicationNumber)
                    if (!app.upiPaymentRef.isNullOrBlank()) KeyValueRow("UPI / payment ref", app.upiPaymentRef)
                    if (app.appliedThrough.isNotBlank()) KeyValueRow("Applied through", app.appliedThrough)
                    if (app.category.isNotBlank()) KeyValueRow("Category", app.category)
                    if (app.remarks.isNotBlank()) KeyValueRow("Remarks", app.remarks)
                }
                SectionCard(title = "Funding & refunds") {
                    KeyValueMoneyRow("Application amount", comp.applicationAmount)
                    KeyValueMoneyRow("Mandate amount (approved)", comp.mandateAmount)
                    KeyValueMoneyRow("Money committed", comp.moneyCommitted)
                    KeyValueMoneyRow("Friend funds linked", comp.friendFundsLinked)
                    KeyValueMoneyRow("Actual debit", comp.actualDebit)
                    KeyValueMoneyRow("Refunds released", comp.released)
                    KeyValueMoneyRow("Outstanding", comp.outstanding)
                    KeyValueMoneyRow("Still blocked", comp.stillBlocked)
                    KeyValueMoneyRow("Refund pending", comp.refundPending)
                    KeyValueMoneyRow("Friend funds invested", comp.friendFundsInvested)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onAllocate(app.id) }, modifier = Modifier.weight(1f)) { Text("Allocate funds") }
                        OutlinedButton(onClick = { onRefund(app.id) }, modifier = Modifier.weight(1f)) { Text("Record refund") }
                    }
                }
                SectionCard(title = "Shares & P/L") {
                    if (comp.allotmentResult == null) {
                        Text("No allotment recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { onAllotment(app.id) }, modifier = Modifier.fillMaxWidth()) { Text("Record allotment") }
                    } else {
                        val allotment = state.engine.allotments.firstOrNull { it.allotment.applicationId == app.id }?.allotment
                        KeyValueRow("Allotment result", enumLabel(comp.allotmentResult))
                        KeyValueRow("Shares allotted", comp.sharesAllotted.toString())
                        KeyValueRow("Shares sold / held", "${comp.sharesSold} / ${comp.sharesHeld}")
                        KeyValueMoneyRow("Cost of shares held", comp.costOfSharesHeld)
                        KeyValueMoneyRow("Net sale value", comp.netSaleValue)
                        KeyValueMoneyRow("Bank credited", comp.bankCredited)
                        KeyValueMoneyRow("Sale credit pending", comp.saleCreditPending)
                        KeyValueMoneyRow("Net realised P/L", comp.netRealisedPnl, signed = true)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { allotment?.let { onOpenAllotment(it.id) } },
                                enabled = allotment != null,
                                modifier = Modifier.weight(1f),
                            ) { Text("Open allotment") }
                            OutlinedButton(onClick = { onAllotment(app.id) }, modifier = Modifier.weight(1f)) { Text("Update allotment") }
                            OutlinedButton(onClick = { onSale(app.id) }, modifier = Modifier.weight(1f)) { Text("Sell shares") }
                        }
                        if (allotment != null) {
                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                onClick = { deleteAllotmentId = allotment.id },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) { Text("Delete allotment record") }
                        }
                    }
                }
                val allocations = state.active.fundAllocations.filter { it.applicationId == app.id }
                SectionCard(title = "Linked fund allocations (${allocations.size})") {
                    if (allocations.isEmpty()) Text("No friend funds allocated to this application.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    allocations.forEach { a ->
                        val computed = state.engine.allocations.firstOrNull { it.allocation.id == a.id }
                        val transfer = state.active.fundTransfers.firstOrNull { it.id == a.transferId }
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${a.code} · ${a.utilizationDate}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(Money.formatIndian(a.amountUsed, true), style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(
                                "Source: ${transfer?.code ?: "Unattributed (pool)"} · released share ${Money.formatIndian(computed?.releasedShare ?: BigDecimal.ZERO, true)} · net still used ${Money.formatIndian(computed?.netStillUsed ?: a.amountUsed, true)}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
                val refunds = state.active.refunds.filter { it.applicationId == app.id }
                SectionCard(title = "Refunds (${refunds.size})") {
                    if (refunds.isEmpty()) Text("No refunds released for this application.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    refunds.forEach { r ->
                        val account = state.active.accounts.firstOrNull { it.id == r.releasedToAccountId }
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${r.code} · ${formatDate(r.refundDate)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("To ${account?.holderName ?: "Unknown account"}${if (!r.reference.isNullOrBlank()) " · ${r.reference}" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(Money.formatIndian(r.amountReleased, true), style = MaterialTheme.typography.bodyMedium)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
                val sales = state.engine.sales.filter { it.sale.applicationId == app.id }
                SectionCard(title = "Share sales (${sales.size})") {
                    if (sales.isEmpty()) Text("No shares sold yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    sales.forEach { s ->
                        Column(Modifier.fillMaxWidth().clickable { onOpenSale(s.sale.id) }.padding(vertical = 6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${s.sale.code} · ${formatDate(s.sale.saleDate)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                MoneyText(s.netRealisedPnl, signed = true, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text("${s.sale.sharesSold} sh @ ${Money.formatIndian(s.sale.sellingPrice, true)} · charges ${Money.formatIndian(s.sale.charges, true)} · net ${Money.formatIndian(s.netSaleAmount, true)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill("Credit ${enumLabel(s.creditStatus)}", if (s.creditStatus == CreditStatus.RECEIVED) "ok" else if (s.creditStatus == CreditStatus.MISMATCH) "mismatch" else "pending")
                                Text("pending ${Money.formatIndian(s.creditPending, true)}", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.weight(1f))
                                if (s.creditPending.signum() > 0) {
                                    TextButton(onClick = { onCredit(app.id, s.sale.id) }) { Text("Record credit") }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                    if (sales.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = { onSale(app.id) }, modifier = Modifier.fillMaxWidth()) { Text("Record another sale") }
                    }
                }
                val credits = state.engine.bankCredits.filter { c -> sales.any { it.sale.id == c.credit.saleId } }
                if (credits.isNotEmpty()) {
                    SectionCard(title = "Bank credits (${credits.size})") {
                        credits.forEach { c ->
                            val acc = state.active.accounts.firstOrNull { it.id == c.credit.accountId }
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${c.credit.code} · ${formatDate(c.credit.creditDate)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("Sale ${state.engine.sales.firstOrNull { it.sale.id == c.credit.saleId }?.sale?.code ?: "—"} → ${acc?.holderName ?: "Unknown account"} (${enumLabel(c.ownerType ?: OwnerType.OTHER)})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(Money.formatIndian(c.credit.amountCredited, true), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                if (appIssues.isNotEmpty()) {
                    SectionCard(title = "Validation (${appIssues.size})") {
                        appIssues.forEach { issue ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(issue.code, if (issue.severity == CheckSeverity.MISMATCH) "mismatch" else if (issue.severity == CheckSeverity.ACTION_REQUIRED) "action" else "pending")
                                Spacer(Modifier.width(8.dp))
                                Text(issue.message, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                if (app.ipoId != 0L) {
                    OutlinedButton(onClick = { onOpenIpo(app.ipoId) }, modifier = Modifier.fillMaxWidth()) { Text("Open IPO ${comp.ipoCode}") }
                }
            } else {
                SectionCard(title = "Archived application") {
                    KeyValueRow("Code", app.code)
                    KeyValueRow("Application date", formatDate(app.applicationDate))
                    KeyValueRow("Stage", enumLabel(app.applicationStage))
                    KeyValueRow("Method", enumLabel(app.applicationMethod))
                }
            }
        }
    }
    if (confirmArchive) {
        ConfirmDialog(
            title = "Archive application?",
            message = "Blocked while active allocations, refunds, an allotment or active sales exist. Archived applications are excluded from calculations.",
            confirmLabel = "Archive", destructive = true,
            onConfirm = {
                scope.launch {
                    try { repo.archiveApplication(app.id) }
                    catch (e: DependencyBlockedException) { messageTitle = "Cannot archive yet"; message = e.message }
                    catch (e: LedgerException) { messageTitle = "Cannot archive"; message = e.message }
                }
            },
            onDismiss = { confirmArchive = false },
        )
    }
    if (confirmRestore) {
        ConfirmDialog(
            title = "Restore application?",
            message = "Restoring ${app.code} makes it active again in calculations.",
            confirmLabel = "Restore",
            onConfirm = { scope.launch { runCatching { repo.restoreApplication(app.id) }.onFailure { messageTitle = "Restore failed"; message = it.message } } },
            onDismiss = { confirmRestore = false },
        )
    }
    deleteAllotmentId?.let { id ->
        ConfirmDialog(
            title = "Delete allotment record?",
            message = "This permanently removes the allotment (audit log keeps the previous values). Blocked while active share sales exist.",
            confirmLabel = "Delete permanently", destructive = true,
            onConfirm = {
                scope.launch {
                    try { repo.deleteAllotment(id) }
                    catch (e: DependencyBlockedException) { messageTitle = "Cannot delete allotment"; message = e.message }
                    catch (e: LedgerException) { messageTitle = "Cannot delete allotment"; message = e.message }
                }
            },
            onDismiss = { deleteAllotmentId = null },
        )
    }
    message?.let { msg ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text(messageTitle) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}

@Composable
fun ApplicationFormScreen(
    state: AppUiState,
    appId: Long?,
    presetIpoId: Long?,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val existing = appId?.let { state.engine.applicationsById[it] }
    val ips = state.active.ipos.sortedBy { it.code }
    val accs = state.active.accounts.sortedBy { it.code }
    var ipoId by remember(appId) { mutableStateOf(existing?.app?.ipoId ?: presetIpoId ?: ips.firstOrNull()?.id) }
    var accountId by remember(appId) { mutableStateOf(existing?.app?.accountId ?: accs.firstOrNull()?.id) }
    var appDate by remember(appId) { mutableStateOf(existing?.app?.applicationDate ?: state.today) }
    var method by remember(appId) { mutableStateOf(existing?.app?.applicationMethod ?: ApplicationMethod.SELF) }
    var appliedThrough by remember(appId) { mutableStateOf(existing?.app?.appliedThrough.orEmpty()) }
    var appNumber by remember(appId) { mutableStateOf(existing?.app?.applicationNumber.orEmpty()) }
    var upiRef by remember(appId) { mutableStateOf(existing?.app?.upiPaymentRef.orEmpty()) }
    var category by remember(appId) { mutableStateOf(existing?.app?.category.orEmpty()) }
    var lots by remember(appId) { mutableStateOf((existing?.app?.lots ?: 1).toString()) }
    var priceOverride by remember(appId) { mutableStateOf(existing?.app?.priceOverride?.toPlainString().orEmpty()) }
    var stage by remember(appId) { mutableStateOf(existing?.app?.applicationStage ?: ApplicationStage.DRAFT) }
    var mandate by remember(appId) { mutableStateOf(existing?.app?.mandateStatus ?: MandateStatus.PENDING) }
    var remarks by remember(appId) { mutableStateOf(existing?.app?.remarks.orEmpty()) }
    var picker by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    var warning by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val selectedIpo = ips.firstOrNull { it.id == ipoId }
    val selectedAccount = accs.firstOrNull { it.id == accountId }
    val priceUsed = parseMoneyInput(priceOverride) ?: selectedIpo?.let { it.finalIssuePrice ?: it.priceMax }
    val lotsInt = lots.trim().toIntOrNull() ?: 0
    val shares = lotsInt * (selectedIpo?.lotSize ?: 0)
    val appAmount = if (priceUsed != null) Money.round2(BigDecimal.valueOf(shares.toLong()).multiply(priceUsed)) else BigDecimal.ZERO
    val mandateAmount = if (mandate == MandateStatus.APPROVED) appAmount else BigDecimal.ZERO
    val linked = existing?.friendFundsLinked ?: BigDecimal.ZERO
    val debit = existing?.actualDebit ?: BigDecimal.ZERO
    val released = existing?.released ?: BigDecimal.ZERO
    val committed = if (method == ApplicationMethod.FRIEND) linked else mandateAmount
    val outstanding = Money.max0(Money.round2(committed - debit - released))

    fun clear() {
        ipoId = ips.firstOrNull()?.id; accountId = accs.firstOrNull()?.id
        appDate = state.today; method = ApplicationMethod.SELF; appliedThrough = ""; appNumber = ""
        upiRef = ""; category = ""; lots = "1"; priceOverride = ""
        stage = ApplicationStage.DRAFT; mandate = MandateStatus.PENDING; remarks = ""
    }

    fun save() {
        if (saving) return
        if (selectedIpo == null || selectedAccount == null) {
            error = "Select an IPO and an account first"; return
        }
        val perform: () -> Unit = {
            saving = true
            scope.launch {
                try {
                    val draft = Application(
                        id = existing?.app?.id ?: 0,
                        code = existing?.app?.code.orEmpty(),
                        ipoId = ipoId!!,
                        applicationDate = appDate,
                        accountId = accountId!!,
                        applicationMethod = method,
                        appliedThrough = appliedThrough,
                        applicationNumber = appNumber,
                        upiPaymentRef = upiRef,
                        category = category,
                        lots = lotsInt,
                        priceOverride = parseMoneyInput(priceOverride),
                        applicationStage = stage,
                        mandateStatus = mandate,
                        remarks = remarks,
                    )
                    val saved = if (existing == null) repo.createApplication(draft) else repo.updateApplication(draft)
                    onSaved(saved.id)
                } catch (e: Exception) {
                    error = e.message ?: "Could not save application"
                } finally { saving = false }
            }
        }
        val ipo = selectedIpo
        val outside = (ipo.openDate != null && appDate.isBefore(ipo.openDate)) ||
            (ipo.closeDate != null && appDate.isAfter(ipo.closeDate))
        if (outside) {
            pendingSave = perform
            warning = "Application date ${formatDate(appDate)} is outside the IPO window (${formatDate(ipo.openDate)} – ${formatDate(ipo.closeDate)}). This is a warning only and will be recorded as entered."
        } else perform()
    }

    FormScaffold(
        title = if (existing == null) "Add Application" else "Edit ${existing.app.code}",
        onBack = onBack, onSave = { save() },
        onClear = if (existing == null) ({ clear() }) else null,
        saving = saving,
    ) {
        SectionCard(title = "IPO & account") {
            PickerField(
                "IPO *", selectedIpo?.let { "${it.code} | ${it.name}" }, { picker = "ipo" },
                supportingText = selectedIpo?.let { "Lot ${it.lotSize} · issue price ${Money.formatIndian(it.finalIssuePrice ?: it.priceMax, true)}" },
            )
            Spacer(Modifier.height(8.dp))
            PickerField(
                "Account *", selectedAccount?.let { "${it.code} | ${it.holderName} (${enumLabel(it.ownerType)})" }, { picker = "account" },
                supportingText = selectedAccount?.let { "Nickname: ${it.nickname}${if (it.bankName.isNotBlank()) " · ${it.bankName}" else ""}" },
            )
            Spacer(Modifier.height(8.dp))
            AppDateField("Application date *", appDate, { if (it != null) appDate = it })
        }
        SectionCard(title = "Application details") {
            Text("Method", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                FilterChip(selected = method == ApplicationMethod.SELF, onClick = { method = ApplicationMethod.SELF }, label = { Text("Self funded") })
                FilterChip(selected = method == ApplicationMethod.FRIEND, onClick = { method = ApplicationMethod.FRIEND }, label = { Text("Friend funded") })
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(lots, { value -> lots = value.filter { it.isDigit() } }, "Lots *", Modifier.weight(1f), KeyboardType.Number)
                AppTextField(priceOverride, { priceOverride = it }, "Price override", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerField("Category", category.takeIf { it.isNotBlank() }, { picker = "category" }, Modifier.weight(1f))
                PickerField("Applied through", appliedThrough.takeIf { it.isNotBlank() }, { picker = "appliedThrough" }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            AppTextField(appNumber, { appNumber = it }, "Application number")
            Spacer(Modifier.height(8.dp))
            AppTextField(upiRef, { upiRef = it }, "UPI / payment reference")
            Spacer(Modifier.height(8.dp))
            AppTextField(remarks, { remarks = it }, "Remarks", singleLine = false)
        }
        SectionCard(title = "Stage & mandate") {
            Text("Application stage", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ApplicationStage.entries.forEach { s ->
                    FilterChip(selected = stage == s, onClick = { stage = s }, label = { Text(enumLabel(s)) })
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Mandate status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MandateStatus.entries.forEach { m ->
                    FilterChip(selected = mandate == m, onClick = { mandate = m }, label = { Text(enumLabel(m)) })
                }
            }
            Text(
                "Stages are progressed manually. Changing stage or mandate never creates financial records; amounts and pending refunds update automatically.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        CalculatedCard {
            KeyValueRow("IPO price used", priceUsed?.let { Money.formatIndian(it, true) } ?: "—")
            KeyValueRow("Shares applied", shares.toString())
            KeyValueMoneyRow("Application amount", appAmount)
            KeyValueMoneyRow("Mandate amount", mandateAmount)
            KeyValueMoneyRow("Money committed", committed)
            if (existing != null) {
                KeyValueMoneyRow("Actual debit", debit)
                KeyValueMoneyRow("Refunds released", released)
                KeyValueMoneyRow("Outstanding", outstanding)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Derived status", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    StatusPill(enumLabel(existing?.status ?: ApplicationStatus.DRAFT))
                }
            }
        }
    }

    if (picker != null) {
        when (picker) {
            "ipo" -> SearchablePickerDialog(
                title = "Select IPO",
                options = ips.map { PickerOption(it.id, "${it.code} | ${it.name}", "${enumLabel(it.ipoType)} · Lot ${it.lotSize} · ${formatDate(it.openDate)} – ${formatDate(it.closeDate)}") },
                selectedId = ipoId, onSelect = { ipoId = it.id }, onDismiss = { picker = null },
            )
            "account" -> SearchablePickerDialog(
                title = "Select Account",
                options = accs.map { PickerOption(it.id, "${it.code} | ${it.holderName}", "${it.nickname} · ${enumLabel(it.ownerType)}${if (it.bankName.isNotBlank()) " · ${it.bankName}" else ""}") },
                selectedId = accountId, onSelect = { accountId = it.id }, onDismiss = { picker = null },
            )
            "category" -> {
                val values = state.lookupValues("CATEGORY")
                SearchablePickerDialog(
                    title = "Category",
                    options = values.mapIndexed { i, v -> PickerOption(i.toLong() + 1, v) },
                    selectedId = values.indexOf(category).takeIf { it >= 0 }?.toLong()?.plus(1),
                    onSelect = { category = if (it.id < 0) "" else it.title }, onDismiss = { picker = null },
                    noneLabel = "None",
                )
            }
            "appliedThrough" -> {
                val values = state.lookupValues("APPLIED_THROUGH")
                SearchablePickerDialog(
                    title = "Applied through",
                    options = values.mapIndexed { i, v -> PickerOption(i.toLong() + 1, v) },
                    selectedId = values.indexOf(appliedThrough).takeIf { it >= 0 }?.toLong()?.plus(1),
                    onSelect = { appliedThrough = if (it.id < 0) "" else it.title }, onDismiss = { picker = null },
                    noneLabel = "None",
                )
            }
        }
    }
    warning?.let { msg ->
        AlertDialog(
            onDismissRequest = { warning = null; pendingSave = null },
            title = { Text("Date outside IPO window") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { warning = null; val p = pendingSave; pendingSave = null; p?.invoke() }) { Text("Save anyway") } },
            dismissButton = { TextButton(onClick = { warning = null; pendingSave = null }) { Text("Cancel") } },
        )
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Cannot save application") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}
