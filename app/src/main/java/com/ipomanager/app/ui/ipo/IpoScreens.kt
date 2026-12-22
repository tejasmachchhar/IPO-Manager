package com.ipomanager.app.ui.ipo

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ipomanager.app.data.repository.DependencyBlockedException
import com.ipomanager.app.data.repository.LedgerException
import com.ipomanager.app.data.repository.LedgerRepository
import com.ipomanager.app.domain.calc.CheckSeverity
import com.ipomanager.app.domain.calc.IpoComputed
import com.ipomanager.app.domain.model.Ipo
import com.ipomanager.app.domain.model.IpoStatus
import com.ipomanager.app.domain.model.IpoType
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.components.*
import com.ipomanager.app.ui.theme.GainGreen
import com.ipomanager.app.ui.theme.LossRed
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun IpoListScreen(
    state: AppUiState,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var typeFilter by remember { mutableStateOf<IpoType?>(null) }
    val source = if (showArchived) state.archived.ipos else state.active.ipos
    val computedById = state.engine.ipos.associateBy { it.ipo.id }
    val filtered = source.filter { ipo ->
        (typeFilter == null || ipo.ipoType == typeFilter) &&
            (query.isBlank() || listOf(ipo.code, ipo.name, ipo.companyName).any { it.contains(query.trim(), true) })
    }.sortedBy { it.code }
    ScreenScaffold(
        title = "IPOs",
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add IPO") },
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            SearchField(query, { query = it }, "Search IPO code, name or company")
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = typeFilter == null, onClick = { typeFilter = null }, label = { Text("All types") })
                FilterChip(selected = typeFilter == IpoType.MAINBOARD, onClick = { typeFilter = IpoType.MAINBOARD }, label = { Text("Mainboard") })
                FilterChip(selected = typeFilter == IpoType.SME, onClick = { typeFilter = IpoType.SME }, label = { Text("SME") })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = showArchived, onCheckedChange = { showArchived = it })
                Spacer(Modifier.width(8.dp))
                Text("Show archived only", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Text("${filtered.size} IPO(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            if (filtered.isEmpty()) {
                EmptyState(
                    if (showArchived) "No archived IPOs" else "No IPOs yet",
                    if (showArchived) "Archived IPOs appear here and can be restored from their detail screen."
                    else "Tap Add IPO to track an issue, its price band, lot size and dates.",
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(filtered, key = { it.id }) { ipo ->
                        val comp = computedById[ipo.id]
                        IpoCard(ipo, comp, onClick = { onOpen(ipo.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun IpoCard(ipo: Ipo, comp: IpoComputed?, onClick: () -> Unit) {
    SectionCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(ipo.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("${ipo.code} · ${enumLabel(ipo.ipoType)} · Lot ${ipo.lotSize}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                StatusPill(enumLabel(ipo.statusOverride ?: comp?.currentStatus ?: IpoStatus.UPCOMING))
                if (ipo.archivedAt != null) {
                    Spacer(Modifier.height(4.dp))
                    StatusPill("Archived", "neutral")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Issue price", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Money.formatIndian(ipo.finalIssuePrice ?: ipo.priceMax, true), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
            Column {
                Text("Applications", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${comp?.applications ?: 0}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
            Column {
                Text("Net P/L", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(comp?.netRealisedPnl ?: java.math.BigDecimal.ZERO, signed = true, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Open ${formatDate(ipo.openDate)} · Close ${formatDate(ipo.closeDate)} · Allotment ${formatDate(ipo.allotmentDate)}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun IpoDetailScreen(
    state: AppUiState,
    ipoId: Long,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenApplication: (Long) -> Unit,
) {
    val active = state.engine.ipos.firstOrNull { it.ipo.id == ipoId }
    val archived = state.archived.ipos.firstOrNull { it.id == ipoId }
    val ipo = active?.ipo ?: archived
    val comp = active
    var confirmArchive by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    if (ipo == null) {
        ScreenScaffold(title = "IPO", onBack = onBack) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState("IPO not found", "It may have been removed or is unavailable.")
            }
        }
        return
    }
    ScreenScaffold(
        title = ipo.name,
        onBack = onBack,
        actions = {
            if (archived == null) {
                IconButton(onClick = { onEdit(ipo.id) }) { Icon(Icons.Default.Edit, contentDescription = "Edit IPO") }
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
            if (archived != null) {
                StatusPill("Archived — excluded from calculations", "neutral")
            }
            SectionCard(title = "Overview") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${ipo.code} · ${enumLabel(ipo.ipoType)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (ipo.companyName.isNotBlank()) Text(ipo.companyName, style = MaterialTheme.typography.bodyMedium)
                    }
                    StatusPill(enumLabel(ipo.statusOverride ?: comp?.currentStatus ?: IpoStatus.UPCOMING))
                }
                Spacer(Modifier.height(8.dp))
                KeyValueRow("Issue price used", Money.formatIndian(comp?.issuePriceUsed ?: (ipo.finalIssuePrice ?: ipo.priceMax), true))
                KeyValueRow("Price band", "${ipo.priceMin?.let { Money.formatIndian(it, true) } ?: "—"} – ${Money.formatIndian(ipo.priceMax, true)}")
                KeyValueRow("Lot size", ipo.lotSize.toString())
                KeyValueRow("Minimum investment", Money.formatIndian(comp?.minimumInvestment ?: java.math.BigDecimal.ZERO, true))
                KeyValueRow("Open date", formatDate(ipo.openDate))
                KeyValueRow("Close date", formatDate(ipo.closeDate))
                KeyValueRow("Allotment date", formatDate(ipo.allotmentDate))
                KeyValueRow("Listing date", formatDate(ipo.listingDate))
                KeyValueRow("Listing price", ipo.listingPrice?.let { Money.formatIndian(it, true) } ?: "—")
                KeyValueRow("Current market price", ipo.currentMarketPrice?.let { Money.formatIndian(it, true) } ?: "—")
                if (ipo.remarks.isNotBlank()) KeyValueRow("Remarks", ipo.remarks)
            }
            if (comp != null) {
                SectionCard(title = "Results & P/L") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Applications", comp.applications.toString(), Modifier.weight(1f), sub = "${comp.successfulApps} allotted · ${comp.unsuccessfulApps} not")
                        MetricTile("Shares", "${comp.sharesAllotted} allotted", Modifier.weight(1f), sub = "${comp.sharesSold} sold")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Allotment investment", Money.formatIndian(comp.allotmentInvestment, false), Modifier.weight(1f))
                        MetricTile("Refund pending", Money.formatIndian(comp.refundPending, false), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    KeyValueMoneyRow("Net sale value", comp.netSaleValue)
                    KeyValueMoneyRow("Bank credits received", comp.bankCredits)
                    KeyValueMoneyRow("Cost of shares sold", comp.costOfSharesSold)
                    KeyValueMoneyRow("Net realised P/L", comp.netRealisedPnl, signed = true)
                    KeyValueMoneyRow("Unrealised P/L (at CMP)", comp.unrealisedPnl ?: java.math.BigDecimal.ZERO, signed = true)
                    comp.returnOnCostRatio?.let {
                        KeyValueRow("Return on cost sold", Money.formatIndian(it.multiply(java.math.BigDecimal("100")), false) + "%")
                    }
                }
                val apps = state.engine.applications.filter { it.app.ipoId == ipo.id }
                SectionCard(title = "Applications (${apps.size})") {
                    if (apps.isEmpty()) {
                        Text("No applications recorded for this IPO.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        apps.forEach { a ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onOpenApplication(a.app.id) }.padding(vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${a.app.code} · ${a.accountHolder}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("${enumLabel(a.app.applicationMethod)} · ${Money.formatIndian(a.applicationAmount, true)} · ${a.sharesApplied} sh", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(enumLabel(a.status), a.rowCheck.severity.name.lowercase())
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        }
                    }
                }
                val sales = state.engine.sales.filter { s -> apps.any { it.app.id == s.sale.applicationId } }
                if (sales.isNotEmpty()) {
                    SectionCard(title = "Share sales (${sales.size})") {
                        sales.forEach { s ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${s.sale.code} · ${s.sale.sharesSold} sh @ ${Money.formatIndian(s.sale.sellingPrice, true)}", style = MaterialTheme.typography.bodyMedium)
                                    Text("${formatDate(s.sale.saleDate)} · Net ${Money.formatIndian(s.netSaleAmount, true)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                MoneyText(s.netRealisedPnl, signed = true)
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmArchive) {
        ConfirmDialog(
            title = "Archive IPO?",
            message = "Archiving ${ipo.code} removes it from active lists and calculations. It is blocked if active applications reference it. You can restore it later.",
            confirmLabel = "Archive",
            destructive = true,
            onConfirm = {
                scope.launch {
                    try {
                        repo.archiveIpo(ipo.id)
                    } catch (e: DependencyBlockedException) {
                        error = e.message
                    } catch (e: LedgerException) {
                        error = e.message
                    }
                }
            },
            onDismiss = { confirmArchive = false },
        )
    }
    if (confirmRestore) {
        ConfirmDialog(
            title = "Restore IPO?",
            message = "Restoring ${ipo.code} makes it active again and includes it in calculations.",
            confirmLabel = "Restore",
            onConfirm = { scope.launch { runCatching { repo.restoreIpo(ipo.id) }.onFailure { error = it.message } }; },
            onDismiss = { confirmRestore = false },
        )
    }
    error?.let { msg ->
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Action blocked") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}

@Composable
fun IpoFormScreen(
    state: AppUiState,
    ipoId: Long?,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val existing = ipoId?.let { id -> state.active.ipos.firstOrNull { it.id == id } }
    var name by remember(ipoId) { mutableStateOf(existing?.name.orEmpty()) }
    var company by remember(ipoId) { mutableStateOf(existing?.companyName.orEmpty()) }
    var type by remember(ipoId) { mutableStateOf(existing?.ipoType ?: IpoType.MAINBOARD) }
    var openDate by remember(ipoId) { mutableStateOf(existing?.openDate) }
    var closeDate by remember(ipoId) { mutableStateOf(existing?.closeDate) }
    var allotmentDate by remember(ipoId) { mutableStateOf(existing?.allotmentDate) }
    var listingDate by remember(ipoId) { mutableStateOf(existing?.listingDate) }
    var priceMin by remember(ipoId) { mutableStateOf(existing?.priceMin?.toPlainString().orEmpty()) }
    var priceMax by remember(ipoId) { mutableStateOf(existing?.priceMax?.toPlainString().orEmpty()) }
    var finalPrice by remember(ipoId) { mutableStateOf(existing?.finalIssuePrice?.toPlainString().orEmpty()) }
    var lotSize by remember(ipoId) { mutableStateOf(existing?.lotSize?.toString().orEmpty()) }
    var maxInvestment by remember(ipoId) { mutableStateOf(existing?.maxInvestment?.toPlainString().orEmpty()) }
    var listingPrice by remember(ipoId) { mutableStateOf(existing?.listingPrice?.toPlainString().orEmpty()) }
    var cmp by remember(ipoId) { mutableStateOf(existing?.currentMarketPrice?.toPlainString().orEmpty()) }
    var overrideStatus by remember(ipoId) { mutableStateOf(existing?.statusOverride) }
    var remarks by remember(ipoId) { mutableStateOf(existing?.remarks.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val parsedPrice = parseMoneyInput(finalPrice) ?: parseMoneyInput(priceMax)
    val parsedLot = lotSize.toIntOrNull()
    val calcMin = if (parsedPrice != null && parsedLot != null && parsedLot > 0) parsedPrice.multiply(java.math.BigDecimal(parsedLot)) else null

    fun clear() {
        name = ""; company = ""; type = IpoType.MAINBOARD
        openDate = null; closeDate = null; allotmentDate = null; listingDate = null
        priceMin = ""; priceMax = ""; finalPrice = ""; lotSize = ""; maxInvestment = ""
        listingPrice = ""; cmp = ""; overrideStatus = null; remarks = ""
    }

    fun save() {
        if (saving) return
        val lot = lotSize.trim().toIntOrNull()
        val max = parseMoneyInput(priceMax)
        saving = true
        scope.launch {
            try {
                val draft = Ipo(
                    id = existing?.id ?: 0,
                    code = existing?.code.orEmpty(),
                    name = name,
                    companyName = company,
                    ipoType = type,
                    openDate = openDate,
                    closeDate = closeDate,
                    allotmentDate = allotmentDate,
                    listingDate = listingDate,
                    priceMin = parseMoneyInput(priceMin),
                    priceMax = max ?: java.math.BigDecimal.ZERO,
                    finalIssuePrice = parseMoneyInput(finalPrice),
                    lotSize = lot ?: 0,
                    maxInvestment = parseMoneyInput(maxInvestment),
                    listingPrice = parseMoneyInput(listingPrice),
                    currentMarketPrice = parseMoneyInput(cmp),
                    statusOverride = overrideStatus,
                    remarks = remarks,
                )
                val saved = if (existing == null) repo.createIpo(draft) else repo.updateIpo(draft)
                onSaved(saved.id)
            } catch (e: Exception) {
                error = e.message ?: "Could not save IPO"
            } finally {
                saving = false
            }
        }
    }

    FormScaffold(
        title = if (existing == null) "Add IPO" else "Edit ${existing.code}",
        onBack = onBack,
        onSave = { save() },
        onClear = if (existing == null) ({ clear() }) else null,
        saving = saving,
    ) {
        SectionCard(title = "Issue details") {
            AppTextField(name, { name = it }, "IPO name *")
            Spacer(Modifier.height(8.dp))
            AppTextField(company, { company = it }, "Company name")
            Spacer(Modifier.height(8.dp))
            Text("Board type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                FilterChip(selected = type == IpoType.MAINBOARD, onClick = { type = IpoType.MAINBOARD }, label = { Text("Mainboard") })
                FilterChip(selected = type == IpoType.SME, onClick = { type = IpoType.SME }, label = { Text("SME") })
            }
        }
        SectionCard(title = "Dates") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppDateField("Open", openDate, { openDate = it }, Modifier.weight(1f), required = false)
                AppDateField("Close", closeDate, { closeDate = it }, Modifier.weight(1f), required = false)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppDateField("Allotment", allotmentDate, { allotmentDate = it }, Modifier.weight(1f), required = false)
                AppDateField("Listing", listingDate, { listingDate = it }, Modifier.weight(1f), required = false)
            }
            if (openDate != null && closeDate != null && closeDate!!.isBefore(openDate)) {
                Text("Warning: closing date is before opening date.", color = LossRed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            }
        }
        SectionCard(title = "Price & lot") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(priceMin, { priceMin = it }, "Price min", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
                AppTextField(priceMax, { priceMax = it }, "Price max *", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(finalPrice, { finalPrice = it }, "Final issue price", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
                AppTextField(lotSize, { lotSize = it }, "Lot size *", Modifier.weight(1f), KeyboardType.Number)
            }
            Spacer(Modifier.height(8.dp))
            AppTextField(maxInvestment, { maxInvestment = it }, "Maximum investment (optional)", keyboardType = KeyboardType.Decimal, prefix = "₹")
        }
        SectionCard(title = "Market & status") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(listingPrice, { listingPrice = it }, "Listing price", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
                AppTextField(cmp, { cmp = it }, "Current market price", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
            }
            Spacer(Modifier.height(8.dp))
            var statusPicker by remember { mutableStateOf(false) }
            PickerField(
                "Status override",
                overrideStatus?.let { enumLabel(it) } ?: "Automatic (from dates & results)",
                onClick = { statusPicker = true },
            )
            if (statusPicker) {
                SearchablePickerDialog(
                    title = "Status override",
                    options = listOf(PickerOption(-1, "Automatic (from dates & results)")) +
                        IpoStatus.entries.map { PickerOption(it.ordinal.toLong() + 1, enumLabel(it)) },
                    selectedId = overrideStatus?.let { it.ordinal.toLong() + 1 } ?: -1L,
                    onSelect = { overrideStatus = if (it.id == -1L) null else IpoStatus.entries[(it.id - 1).toInt()] },
                    onDismiss = { statusPicker = false },
                )
            }
            Spacer(Modifier.height(8.dp))
            AppTextField(remarks, { remarks = it }, "Remarks", singleLine = false)
        }
        CalculatedCard {
            KeyValueRow("Issue price used", parsedPrice?.let { Money.formatIndian(it, true) } ?: "—")
            KeyValueRow("Minimum investment (1 lot)", calcMin?.let { Money.formatIndian(it, true) } ?: "—")
            if (openDate != null && closeDate != null) {
                val days = java.time.temporal.ChronoUnit.DAYS.between(openDate, closeDate)
                KeyValueRow("Bidding window", "${days + 1} day(s)")
            }
        }
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Cannot save IPO") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}
