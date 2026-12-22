package com.ipomanager.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ipomanager.app.domain.calc.CheckSeverity
import com.ipomanager.app.domain.calc.DashboardFilter
import com.ipomanager.app.domain.model.ApplicationMethod
import com.ipomanager.app.domain.model.ApplicationStatus
import com.ipomanager.app.domain.model.IpoType
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.components.*
import com.ipomanager.app.ui.theme.GainGreen
import com.ipomanager.app.ui.theme.LossRed
import com.ipomanager.app.ui.theme.WarnAmber
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: AppUiState,
    onOpenIpo: (Long) -> Unit,
    onOpenApplication: (Long) -> Unit,
    onOpenSale: (Long) -> Unit,
    onNavigate: (String) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    var filter by remember { mutableStateOf(DashboardFilter()) }
    var showFilter by remember { mutableStateOf(false) }
    val summary = state.engine.dashboard(filter)
    val rec = state.engine.reconciliation()
    val pendingRefundApps = state.engine.applications.filter { it.refundPending.signum() > 0 }
    val pendingCreditSales = state.engine.sales.filter { it.creditPending.signum() > 0 }
    val attentionApps = state.engine.applications.filter { it.rowCheck.severity != CheckSeverity.OK }
        .sortedWith(
            compareBy(
                { when (it.rowCheck.severity) { CheckSeverity.MISMATCH -> 0; CheckSeverity.ACTION_REQUIRED -> 1; else -> 2 } },
                { it.app.code },
            )
        )
    val activeFilterCount = listOf(
        filter.financialYear, filter.month, filter.ipoCode, filter.ipoType?.name,
        filter.accountHolder, filter.method?.name, filter.status?.name,
    ).count { it != null }

    ScreenScaffold(
        title = "IPO Manager",
        actions = {
            BadgedBox(badge = { if (attentionApps.isNotEmpty()) Badge { Text(attentionApps.size.toString()) } }) {
                TextButton(onClick = { showFilter = true }) { Text("Filters") }
            }
        },
        bottomBar = bottomBar,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
        ) {
            item {
                SectionCard(
                    title = "Dashboard",
                    trailing = {
                        if (activeFilterCount > 0) {
                            TextButton(onClick = { filter = DashboardFilter() }) { Text("Clear filters") }
                        }
                    },
                ) {
                    Text(
                        if (activeFilterCount == 0) "All active records"
                        else "$activeFilterCount filter(s) applied — figures reflect the selected slice",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (activeFilterCount > 0) {
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            filter.financialYear?.let { StatusPill("FY $it", "action") }
                            filter.month?.let { StatusPill(it, "action") }
                            filter.ipoCode?.let { StatusPill("IPO $it", "action") }
                            filter.ipoType?.let { StatusPill(enumLabel(it), "action") }
                            filter.accountHolder?.let { StatusPill(it, "action") }
                            filter.method?.let { StatusPill(enumLabel(it), "action") }
                            filter.status?.let { StatusPill(enumLabel(it), "action") }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("IPOs tracked", summary.totalIposTracked.toString(), Modifier.weight(1f), sub = "${summary.iposAllotted} allotted")
                    MetricTile("Applications", summary.totalApplications.toString(), Modifier.weight(1f), sub = "${summary.activeApplications} active")
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        "Total IPO investment",
                        Money.formatIndian(summary.totalIpoInvestment, false),
                        Modifier.weight(1f),
                        sub = "Application amounts",
                    )
                    MetricTile(
                        "Funds blocked",
                        Money.formatIndian(summary.fundsBlocked, false),
                        Modifier.weight(1f),
                        sub = "Still committed",
                    )
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        "Refunds pending", Money.formatIndian(summary.refundsPending, false), Modifier.weight(1f),
                        tone = if (summary.refundsPending.signum() > 0) WarnAmber else null,
                        sub = "${pendingRefundApps.size} application(s)",
                    )
                    MetricTile(
                        "Returns requested", Money.formatIndian(summary.returnsRequestedPending, false), Modifier.weight(1f),
                        tone = if (summary.returnsRequestedPending.signum() > 0) WarnAmber else null,
                        sub = "Not yet received",
                    )
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Shares allotted", summary.sharesAllotted.toString(), Modifier.weight(1f), sub = "${summary.sharesSold} sold")
                    MetricTile("Net sale proceeds", Money.formatIndian(summary.saleProceedsNet, false), Modifier.weight(1f), sub = "${pendingCreditSales.size} awaiting credit")
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        "Net realised P/L",
                        (if (summary.netRealisedPnl.signum() > 0) "+" else "") + Money.formatIndian(summary.netRealisedPnl, false),
                        Modifier.weight(1f),
                        tone = if (summary.netRealisedPnl.signum() > 0) GainGreen else if (summary.netRealisedPnl.signum() < 0) LossRed else null,
                        sub = "Recognised on sale date",
                    )
                    MetricTile("Available with friend", Money.formatIndian(summary.availableWithFriend, false), Modifier.weight(1f), sub = "Free pool")
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Transferred to friend", Money.formatIndian(summary.transferredToFriend, false), Modifier.weight(1f), sub = "Cumulative")
                    MetricTile("Accounts", state.active.accounts.size.toString(), Modifier.weight(1f), sub = "${state.active.accounts.count { it.ownerType.name == "SELF" }} Self")
                }
            }
            item {
                SectionCard(
                    title = "Pending actions",
                    trailing = {
                        StatusPill(
                            if (attentionApps.isEmpty() && rec.status == "Reconciled") "All clear" else "${attentionApps.size + pendingRefundApps.size + pendingCreditSales.size} item(s)",
                            if (attentionApps.any { it.rowCheck.severity == CheckSeverity.MISMATCH }) "mismatch" else if (attentionApps.isEmpty() && pendingRefundApps.isEmpty() && pendingCreditSales.isEmpty()) "ok" else "pending",
                        )
                    },
                ) {
                    KeyValueRow("Refunds pending", "${pendingRefundApps.size} app(s) · ${Money.formatIndian(summary.refundsPending, true)}")
                    KeyValueRow("Sale credits pending", "${pendingCreditSales.size} sale(s) · ${Money.formatIndian(pendingCreditSales.fold(BigDecimal.ZERO) { a, s -> a + s.creditPending }, true)}")
                    KeyValueRow("Returns requested not received", Money.formatIndian(rec.returnRequestedNotReceived, true))
                    KeyValueRow("Friend pool status", rec.status)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onNavigate("reconciliation") }, modifier = Modifier.weight(1f)) { Text("Reconcile") }
                        OutlinedButton(onClick = { onNavigate("funds/2") }, modifier = Modifier.weight(1f)) { Text("Refunds") }
                        OutlinedButton(onClick = { onNavigate("funds/3") }, modifier = Modifier.weight(1f)) { Text("Returns") }
                    }
                }
            }
            item {
                SectionCard(
                    title = "Applications needing attention (${attentionApps.size})",
                    trailing = { TextButton(onClick = { onNavigate("applications") }) { Text("View all") } },
                ) {
                    if (attentionApps.isEmpty()) {
                        Text("No applications need attention.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        attentionApps.take(6).forEach { a ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onOpenApplication(a.app.id) }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${a.app.code} · ${a.ipoName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("${a.accountHolder} · ${Money.formatIndian(a.applicationAmount, true)} · ${formatDate(a.app.applicationDate)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(a.rowCheck.message, when (a.rowCheck.severity) {
                                    CheckSeverity.MISMATCH -> "mismatch"
                                    CheckSeverity.ACTION_REQUIRED -> "action"
                                    else -> "pending"
                                })
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        }
                    }
                }
            }
            item {
                val recentIpos = state.active.ipos.sortedByDescending { it.openDate ?: it.createdAt?.let { c -> java.time.LocalDate.now() } }.take(5)
                val ipoComputed = state.engine.ipos.associateBy { it.ipo.id }
                SectionCard(
                    title = "IPO activity",
                    trailing = { TextButton(onClick = { onNavigate("ipos") }) { Text("All IPOs") } },
                ) {
                    if (recentIpos.isEmpty()) {
                        Text("No IPOs added yet. Start by adding an IPO issue.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        recentIpos.forEach { ipo ->
                            val c = ipoComputed[ipo.id]
                            Row(
                                Modifier.fillMaxWidth().clickable { onOpenIpo(ipo.id) }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(ipo.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("${ipo.code} · ${enumLabel(ipo.ipoType)} · open ${formatDate(ipo.openDate)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    StatusPill(enumLabel(ipo.statusOverride ?: c?.currentStatus ?: com.ipomanager.app.domain.model.IpoStatus.UPCOMING))
                                    MoneyText(c?.netRealisedPnl ?: BigDecimal.ZERO, signed = true, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        }
                    }
                }
            }
            item {
                SectionCard(title = "Quick actions") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onNavigate("ipoForm/-1") }, modifier = Modifier.weight(1f)) { Text("Add IPO") }
                        OutlinedButton(onClick = { onNavigate("applicationForm/-1") }, modifier = Modifier.weight(1f)) { Text("Add App") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onNavigate("transferForm/-1") }, modifier = Modifier.weight(1f)) { Text("Transfer") }
                        OutlinedButton(onClick = { onNavigate("reports") }, modifier = Modifier.weight(1f)) { Text("Reports") }
                    }
                }
            }
        }
    }

    if (showFilter) {
        DashboardFilterDialog(
            state = state,
            filter = filter,
            onApply = { filter = it; showFilter = false },
            onDismiss = { showFilter = false },
        )
    }
}

@Composable
private fun DashboardFilterDialog(
    state: AppUiState,
    filter: DashboardFilter,
    onApply: (DashboardFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(filter) }
    var picker by remember { mutableStateOf<String?>(null) }
    val years = remember(state.active.applications) {
        state.engine.applications.map { it.financialYear }.distinct().sortedDescending()
    }
    val months = listOf("Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec", "Jan", "Feb", "Mar")
        .filter { m -> state.engine.applications.any { it.month == m } }
    val ipos = state.active.ipos.sortedBy { it.code }
    val accounts = state.active.accounts.sortedBy { it.code }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dashboard filters") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Financial year", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = draft.financialYear == null, onClick = { draft = draft.copy(financialYear = null) }, label = { Text("All") })
                    years.forEach { y ->
                        FilterChip(selected = draft.financialYear == y, onClick = { draft = draft.copy(financialYear = y) }, label = { Text(y) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Month", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = draft.month == null, onClick = { draft = draft.copy(month = null) }, label = { Text("All") })
                    months.forEach { m ->
                        FilterChip(selected = draft.month == m, onClick = { draft = draft.copy(month = m) }, label = { Text(m) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                PickerField(
                    "IPO", draft.ipoCode?.let { code -> ipos.firstOrNull { it.code == code }?.let { "${it.code} | ${it.name}" } ?: code },
                    { picker = "ipo" }, supportingText = "Filter applications of one IPO",
                )
                Spacer(Modifier.height(6.dp))
                PickerField(
                    "Account holder", draft.accountHolder, { picker = "account" },
                )
                Spacer(Modifier.height(6.dp))
                Text("IPO type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = draft.ipoType == null, onClick = { draft = draft.copy(ipoType = null) }, label = { Text("All") })
                    IpoType.entries.forEach { t ->
                        FilterChip(selected = draft.ipoType == t, onClick = { draft = draft.copy(ipoType = t) }, label = { Text(enumLabel(t)) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Method", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = draft.method == null, onClick = { draft = draft.copy(method = null) }, label = { Text("All") })
                    ApplicationMethod.entries.forEach { m ->
                        FilterChip(selected = draft.method == m, onClick = { draft = draft.copy(method = m) }, label = { Text(enumLabel(m)) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Application status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = draft.status == null, onClick = { draft = draft.copy(status = null) }, label = { Text("All") })
                    ApplicationStatus.entries.forEach { st ->
                        FilterChip(selected = draft.status == st, onClick = { draft = draft.copy(status = st) }, label = { Text(enumLabel(st)) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(draft) }) { Text("Apply") } },
        dismissButton = {
            Row {
                TextButton(onClick = { draft = DashboardFilter() }) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )

    when (picker) {
        "ipo" -> SearchablePickerDialog(
            title = "Filter by IPO",
            options = ipos.map { PickerOption(it.id, "${it.code} | ${it.name}", enumLabel(it.ipoType)) },
            selectedId = null,
            onSelect = { draft = draft.copy(ipoCode = it.title.substringBefore(" | ")) },
            onDismiss = { picker = null },
            noneLabel = "All IPOs",
        )
        "account" -> SearchablePickerDialog(
            title = "Filter by account holder",
            options = accounts.map { PickerOption(it.id, it.holderName, "${it.code} · ${it.nickname}") },
            selectedId = null,
            onSelect = { draft = draft.copy(accountHolder = it.title) },
            onDismiss = { picker = null },
            noneLabel = "All accounts",
        )
    }
}
