package com.ipomanager.app.ui.allotment

import androidx.compose.foundation.clickable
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
import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.components.*
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
private fun BackScaffold(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    ScreenScaffold(title = title, onBack = onBack, content = content)
}

@Composable
fun AllotmentListScreen(
    state: AppUiState,
    repo: LedgerRepository,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val list = state.engine.allotments.filter {
        query.isBlank() || listOf(it.allotment.code, it.ipoName, it.app?.app?.code.orEmpty()).any { v -> v.contains(query.trim(), true) }
    }
    ScreenScaffold(
        title = "Allotments",
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Record allotment") })
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            SearchField(query, { query = it }, "Search allotment, application or IPO")
            Spacer(Modifier.height(8.dp))
            if (list.isEmpty()) {
                EmptyState("No allotments", "Record the allotment result once for each application after the allotment date.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(list, key = { it.allotment.id }) { a ->
                        SectionCard(modifier = Modifier.clickable { onEdit(a.allotment.id) }) {
                            Row(Modifier.fillMaxWidth()) {
                                Column(Modifier.weight(1f)) {
                                    Text("${a.allotment.code} · ${a.app?.app?.code ?: "Unknown app"}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${a.ipoName} · ${formatDate(a.allotment.allotmentDate)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    StatusPill(enumLabel(a.allotment.result), if (a.allotment.result == AllotmentResult.ALLOTTED) "allotted" else "mismatch")
                                    Text("${a.allotment.sharesAllotted} shares", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            KeyValueMoneyRow("Allotment amount", a.allotmentAmount)
                            KeyValueMoneyRow("Amount debited", a.amountDebited)
                            KeyValueMoneyRow("Should be unblocked", a.shouldBeUnblocked)
                            KeyValueMoneyRow("Refund still pending", a.refundStillPending)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CheckPill(a.check)
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { onEdit(a.allotment.id) }) { Text("Edit") }
                                TextButton(onClick = {
                                    scope.launch {
                                        try { repo.deleteAllotment(a.allotment.id) }
                                        catch (e: LedgerException) { message = e.message }
                                    }
                                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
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
            title = { Text("Cannot delete allotment") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}

@Composable
fun AllotmentFormScreen(
    state: AppUiState,
    allotmentId: Long?,
    presetAppId: Long?,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val existing = allotmentId?.let { id -> state.engine.allotments.firstOrNull { it.allotment.id == id } }
    val apps = state.engine.applications.filter { existing == null || it.app.id == existing.allotment.applicationId }
    var appId by remember(allotmentId) { mutableStateOf(existing?.allotment?.applicationId ?: presetAppId ?: apps.firstOrNull()?.app?.id) }
    var date by remember(allotmentId) { mutableStateOf(existing?.allotment?.allotmentDate ?: state.today) }
    var result by remember(allotmentId) { mutableStateOf(existing?.allotment?.result ?: AllotmentResult.ALLOTTED) }
    var shares by remember(allotmentId) { mutableStateOf(existing?.allotment?.sharesAllotted?.toString().orEmpty()) }
    var priceOverride by remember(allotmentId) { mutableStateOf(existing?.allotment?.allotmentPriceOverride?.toPlainString().orEmpty()) }
    var debitOverride by remember(allotmentId) { mutableStateOf(existing?.allotment?.debitOverride?.toPlainString().orEmpty()) }
    var remarks by remember(allotmentId) { mutableStateOf(existing?.allotment?.remarks.orEmpty()) }
    var picker by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val appComp = appId?.let { state.engine.applicationsById[it] }
    val sharesInt = if (result == AllotmentResult.NOT_ALLOTTED) 0 else (shares.trim().toIntOrNull() ?: 0)
    val price = parseMoneyInput(priceOverride) ?: appComp?.ipoPrice
    val allotmentAmount = if (result == AllotmentResult.ALLOTTED && price != null) Money.round2(Money.of(sharesInt) * price) else BigDecimal.ZERO
    val debit = if (result == AllotmentResult.ALLOTTED) (parseMoneyInput(debitOverride) ?: allotmentAmount) else BigDecimal.ZERO
    val shouldUnblock = Money.max0(Money.round2((appComp?.moneyCommitted ?: BigDecimal.ZERO) - debit))
    val unblocked = appComp?.released ?: BigDecimal.ZERO
    val stillPending = Money.max0(Money.round2(shouldUnblock - unblocked))

    fun save() {
        if (saving) return
        if (appId == null) { error = "Select an application"; return }
        saving = true
        scope.launch {
            try {
                val app = state.engine.appById[appId!!]
                val draft = Allotment(
                    id = existing?.allotment?.id ?: 0, code = existing?.allotment?.code.orEmpty(),
                    applicationId = appId!!, allotmentDate = date, result = result,
                    sharesAllotted = sharesInt,
                    allotmentPriceOverride = parseMoneyInput(priceOverride),
                    debitOverride = parseMoneyInput(debitOverride),
                    remarks = remarks,
                )
                val saved = if (existing == null) repo.createAllotment(draft) else repo.updateAllotment(draft)
                onSaved(saved.id)
                @Suppress("UNUSED_VARIABLE") val unused = app
            } catch (e: Exception) {
                error = e.message ?: "Could not save allotment"
            } finally { saving = false }
        }
    }

    FormScaffold(
        title = if (existing == null) "Record Allotment" else "Edit ${existing.allotment.code}",
        onBack = onBack, onSave = { save() },
        onClear = if (existing == null) ({
            appId = presetAppId ?: apps.firstOrNull()?.app?.id; date = state.today
            result = AllotmentResult.ALLOTTED; shares = ""; priceOverride = ""; debitOverride = ""; remarks = ""
        }) else null,
        saving = saving,
    ) {
        SectionCard(title = "Allotment") {
            PickerField(
                "Application *",
                appComp?.let { "${it.app.code} | ${it.ipoName}" },
                { picker = true },
                supportingText = appComp?.let {
                    "${it.accountHolder} · ${enumLabel(it.app.applicationMethod)} · applied ${it.sharesApplied} sh · amount ${Money.formatIndian(it.applicationAmount, true)} · committed ${Money.formatIndian(it.moneyCommitted, true)}"
                },
                enabled = existing == null,
            )
            Spacer(Modifier.height(8.dp))
            AppDateField("Allotment date *", date, { if (it != null) date = it })
            Spacer(Modifier.height(8.dp))
            Text("Result", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                AllotmentResult.entries.forEach { r ->
                    FilterChip(selected = result == r, onClick = { result = r }, label = { Text(enumLabel(r)) })
                }
            }
            if (result == AllotmentResult.ALLOTTED) {
                AppTextField(shares, { value -> shares = value.filter { it.isDigit() } }, "Shares allotted *", keyboardType = KeyboardType.Number,
                    supportingText = appComp?.let { "Must be 1 – ${it.sharesApplied} (applied shares)" })
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppTextField(priceOverride, { priceOverride = it }, "Allotment price override", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
                    AppTextField(debitOverride, { debitOverride = it }, "Debit override", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
                }
            } else {
                Text("Not Allotted stores zero shares. Any committed money becomes refundable.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            AppTextField(remarks, { remarks = it }, "Remarks", singleLine = false)
        }
        CalculatedCard {
            KeyValueRow("Allotment price", price?.let { Money.formatIndian(it, true) } ?: "—")
            KeyValueMoneyRow("Allotment amount", allotmentAmount)
            KeyValueMoneyRow("Amount debited", debit)
            KeyValueMoneyRow("Should be unblocked", shouldUnblock)
            KeyValueMoneyRow("Unblocked so far (refunds)", unblocked)
            KeyValueMoneyRow("Refund still pending", stillPending)
        }
        if (existing != null) {
            Text("Editing an allotment with existing sales cannot reduce shares below sold shares or switch to Not Allotted.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (picker) {
        SearchablePickerDialog(
            title = "Select application",
            options = apps.map { a ->
                PickerOption(a.app.id, "${a.app.code} | ${a.ipoName}", "${a.accountHolder} · ${enumLabel(a.status)} · applied ${a.sharesApplied} sh · ${Money.formatIndian(a.applicationAmount, true)}")
            },
            selectedId = appId,
            onSelect = { appId = it.id },
            onDismiss = { picker = false },
        )
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Cannot save allotment") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}

@Composable
fun SaleListScreen(
    state: AppUiState,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    repo: LedgerRepository,
    onBack: (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val sourceSales = if (showArchived) state.archived.sales else state.active.sales
    val computed = state.engine.sales.associateBy { it.sale.id }
    val activeApps = state.active.applications.associateBy { it.id }
    val list = sourceSales.filter { s ->
        val c = computed[s.id]
        query.isBlank() || listOf(s.code, c?.ipoName.orEmpty(), activeApps[s.applicationId]?.code.orEmpty()).any { it.contains(query.trim(), true) }
    }.sortedBy { it.code }
    ScreenScaffold(
        title = "Share Sales",
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Record sale") })
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            SearchField(query, { query = it }, "Search sale, application or IPO")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = showArchived, onCheckedChange = { showArchived = it })
                Spacer(Modifier.width(8.dp))
                Text("Show archived only", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(6.dp))
            if (list.isEmpty()) {
                EmptyState(if (showArchived) "No archived sales" else "No share sales", "Record a sale after an Allotted allotment. Profit/loss is recognised on the sale date.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(list, key = { it.id }) { s ->
                        val c = computed[s.id]
                        val archived = s.archivedAt != null
                        SectionCard(modifier = Modifier.clickable { if (!archived) onEdit(s.id) }) {
                            Row(Modifier.fillMaxWidth()) {
                                Column(Modifier.weight(1f)) {
                                    Text("${s.code} · ${c?.ipoName ?: "Unknown IPO"}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${formatDate(s.saleDate)} · ${s.sharesSold} sh @ ${Money.formatIndian(s.sellingPrice, true)} · charges ${Money.formatIndian(s.charges, true)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    if (archived) StatusPill("Archived") else c?.let {
                                        StatusPill("Credit ${enumLabel(it.creditStatus)}", if (it.creditStatus == CreditStatus.RECEIVED) "ok" else if (it.creditStatus == CreditStatus.MISMATCH) "mismatch" else "pending")
                                    }
                                }
                            }
                            if (c != null && !archived) {
                                Spacer(Modifier.height(6.dp))
                                KeyValueMoneyRow("Gross sale", c.grossSaleValue)
                                KeyValueMoneyRow("Net sale", c.netSaleAmount)
                                KeyValueMoneyRow("Cost of shares sold", c.costOfSharesSold)
                                KeyValueMoneyRow("Net realised P/L", c.netRealisedPnl, signed = true)
                                KeyValueMoneyRow("Bank credited", c.actuallyCredited)
                                KeyValueMoneyRow("Credit pending", c.creditPending)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { onEdit(s.id) }) { Text("Edit") }
                                    TextButton(onClick = {
                                        scope.launch {
                                            try { repo.archiveSale(s.id) } catch (e: LedgerException) { message = e.message }
                                        }
                                    }) { Text("Archive") }
                                }
                            } else if (archived) {
                                TextButton(onClick = { scope.launch { runCatching { repo.restoreSale(s.id) }.onFailure { message = it.message } } }) { Text("Restore") }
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
fun SaleFormScreen(
    state: AppUiState,
    saleId: Long?,
    presetAppId: Long?,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val existing = saleId?.let { id -> state.engine.sales.firstOrNull { it.sale.id == id } }
    val eligibleApps = state.engine.applications.filter {
        it.app.id == existing?.sale?.applicationId || (it.allotmentResult == AllotmentResult.ALLOTTED && it.sharesHeld > 0 || it.allotmentResult == AllotmentResult.ALLOTTED)
    }
    var appId by remember(saleId) { mutableStateOf(existing?.sale?.applicationId ?: presetAppId ?: eligibleApps.firstOrNull()?.app?.id) }
    var date by remember(saleId) { mutableStateOf(existing?.sale?.saleDate ?: state.today) }
    var shares by remember(saleId) { mutableStateOf(existing?.sale?.sharesSold?.toString().orEmpty()) }
    var price by remember(saleId) { mutableStateOf(existing?.sale?.sellingPrice?.toPlainString().orEmpty()) }
    var charges by remember(saleId) { mutableStateOf(existing?.sale?.charges?.toPlainString().orEmpty()) }
    var remarks by remember(saleId) { mutableStateOf(existing?.sale?.remarks.orEmpty()) }
    var picker by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val appComp = appId?.let { state.engine.applicationsById[it] }
    val alreadySold = state.engine.sales.filter { it.sale.applicationId == appId && it.sale.id != existing?.sale?.id }.sumOf { it.sale.sharesSold }
    val sharesHeld = (appComp?.sharesAllotted ?: 0) - alreadySold
    val sharesInt = shares.trim().toIntOrNull() ?: 0
    val parsedPrice = parseMoneyInput(price) ?: BigDecimal.ZERO
    val parsedCharges = parseMoneyInput(charges) ?: BigDecimal.ZERO
    val gross = Money.round2(Money.of(sharesInt) * parsedPrice)
    val net = Money.round2(gross - parsedCharges)
    val totalAllotted = appComp?.sharesAllotted ?: 0
    val costPerShare = if (totalAllotted > 0) (appComp?.actualDebit ?: BigDecimal.ZERO).divide(BigDecimal.valueOf(totalAllotted.toLong()), 10, RoundingMode.HALF_UP) else BigDecimal.ZERO
    val costSold = if (totalAllotted > 0) Money.round2((appComp?.actualDebit ?: BigDecimal.ZERO).multiply(BigDecimal.valueOf(sharesInt.toLong())).divide(BigDecimal.valueOf(totalAllotted.toLong()), 10, RoundingMode.HALF_UP)) else BigDecimal.ZERO
    val netPnl = Money.round2(net - costSold)
    val remainingAfter = sharesHeld - sharesInt
    val costHeldAfter = if (totalAllotted > 0) Money.round2((appComp?.actualDebit ?: BigDecimal.ZERO).multiply(BigDecimal.valueOf(remainingAfter.coerceAtLeast(0).toLong())).divide(BigDecimal.valueOf(totalAllotted.toLong()), 10, RoundingMode.HALF_UP)) else BigDecimal.ZERO
    val cmp = appComp?.ipo?.currentMarketPrice
    val unrealised = if (cmp != null && remainingAfter >= 0) Money.round2(Money.of(remainingAfter) * cmp - costHeldAfter) else null

    fun save() {
        if (saving) return
        if (appId == null) { error = "Select an application"; return }
        saving = true
        scope.launch {
            try {
                val draft = Sale(
                    id = existing?.sale?.id ?: 0, code = existing?.sale?.code.orEmpty(),
                    applicationId = appId!!, saleDate = date, sharesSold = sharesInt,
                    sellingPrice = parsedPrice, charges = parsedCharges, remarks = remarks,
                )
                val saved = if (existing == null) repo.createSale(draft) else repo.updateSale(draft)
                onSaved(saved.id)
            } catch (e: Exception) {
                error = e.message ?: "Could not save sale"
            } finally { saving = false }
        }
    }

    FormScaffold(
        title = if (existing == null) "Record Share Sale" else "Edit ${existing.sale.code}",
        onBack = onBack, onSave = { save() },
        onClear = if (existing == null) ({
            appId = presetAppId ?: eligibleApps.firstOrNull()?.app?.id
            date = state.today; shares = ""; price = ""; charges = ""; remarks = ""
        }) else null,
        saving = saving,
    ) {
        SectionCard(title = "Sale details") {
            PickerField(
                "Application *", appComp?.let { "${it.app.code} | ${it.ipoName}" }, { picker = true },
                supportingText = appComp?.let { "${it.accountHolder} · allotted ${it.sharesAllotted} sh · held ${sharesHeld} sh · actual debit ${Money.formatIndian(it.actualDebit, true)}" },
                enabled = existing == null,
            )
            Spacer(Modifier.height(8.dp))
            AppDateField("Sale date *", date, { if (it != null) date = it })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(shares, { v -> shares = v.filter { it.isDigit() } }, "Shares sold *", Modifier.weight(1f), KeyboardType.Number, supportingText = "Max held: $sharesHeld")
                AppTextField(price, { price = it }, "Selling price *", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
            }
            Spacer(Modifier.height(8.dp))
            AppTextField(charges, { charges = it }, "Brokerage / charges", keyboardType = KeyboardType.Decimal, prefix = "₹")
            Spacer(Modifier.height(8.dp))
            AppTextField(remarks, { remarks = it }, "Remarks", singleLine = false)
        }
        CalculatedCard {
            if (appComp != null) {
                KeyValueRow("IPO / CMP", "${appComp.ipoName} · ${appComp.ipo?.currentMarketPrice?.let { Money.formatIndian(it, true) } ?: "CMP not set"}")
                KeyValueRow("Shares allotted / sold earlier / held", "${appComp.sharesAllotted} / $alreadySold / $sharesHeld")
                KeyValueRow("Cost per share", Money.formatIndian(costPerShare, true))
                KeyValueMoneyRow("Gross sale value", gross)
                KeyValueMoneyRow("Charges", parsedCharges)
                KeyValueMoneyRow("Net sale amount", net)
                KeyValueMoneyRow("Cost of shares sold", costSold)
                KeyValueMoneyRow("Net realised P/L", netPnl, signed = true)
                KeyValueMoneyRow("Cost of remaining shares", costHeldAfter)
                KeyValueMoneyRow("Unrealised P/L at CMP", unrealised ?: BigDecimal.ZERO, signed = true)
                if (remainingAfter < 0) Text("Shares sold exceed shares held — save will be blocked.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (unrealised == null) Text("Set an IPO current market price to see unrealised P/L.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (picker) {
        SearchablePickerDialog(
            title = "Select application",
            options = eligibleApps.map { a ->
                PickerOption(a.app.id, "${a.app.code} | ${a.ipoName}", "${a.accountHolder} · allotted ${a.sharesAllotted} sh · held ${a.sharesHeld} sh · debit ${Money.formatIndian(a.actualDebit, true)}")
            },
            selectedId = appId, onSelect = { appId = it.id }, onDismiss = { picker = false },
        )
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Cannot save sale") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}

@Composable
fun CreditListScreen(
    state: AppUiState,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    repo: LedgerRepository,
    onBack: (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val source = if (showArchived) state.archived.bankCredits else state.active.bankCredits
    val computed = state.engine.bankCredits.associateBy { it.credit.id }
    val sales = state.active.sales.associateBy { it.id }
    val list = source.filter { c ->
        val cc = computed[c.id]
        query.isBlank() || listOf(c.code, c.utrReference.orEmpty(), cc?.ipoName.orEmpty(), sales[c.saleId]?.code.orEmpty()).any { it.contains(query.trim(), true) }
    }.sortedBy { it.code }
    ScreenScaffold(
        title = "Bank Credits",
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Record credit") })
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            SearchField(query, { query = it }, "Search credit, UTR, sale or IPO")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = showArchived, onCheckedChange = { showArchived = it })
                Spacer(Modifier.width(8.dp))
                Text("Show archived only", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(6.dp))
            if (list.isEmpty()) {
                EmptyState(if (showArchived) "No archived credits" else "No bank credits", "Record each actual credit received against a share sale. Credits to friend-owned accounts feed the friend pool.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(list, key = { it.id }) { c ->
                        val cc = computed[c.id]
                        val archived = c.archivedAt != null
                        val sale = sales[c.saleId]
                        SectionCard(modifier = Modifier.clickable { if (!archived) onEdit(c.id) }) {
                            Row(Modifier.fillMaxWidth()) {
                                Column(Modifier.weight(1f)) {
                                    Text("${c.code} · ${cc?.ipoName ?: "Unknown IPO"}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("Sale ${sale?.code ?: "—"} · ${formatDate(c.creditDate)} · ${if (cc?.ownerType == OwnerType.FRIEND) "Friend account" else "Self/Other account"}${if (!c.utrReference.isNullOrBlank()) " · ${c.utrReference}" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(Money.formatIndian(c.amountCredited, true), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    if (archived) StatusPill("Archived")
                                }
                            }
                            if (!archived) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { onEdit(c.id) }) { Text("Edit") }
                                    TextButton(onClick = { scope.launch { runCatching { repo.archiveBankCredit(c.id) }.onFailure { message = it.message } } }) { Text("Archive") }
                                }
                            } else {
                                TextButton(onClick = { scope.launch { runCatching { repo.restoreBankCredit(c.id) }.onFailure { message = it.message } } }) { Text("Restore") }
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
fun CreditFormScreen(
    state: AppUiState,
    creditId: Long?,
    presetSaleId: Long?,
    repo: LedgerRepository,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val existing = creditId?.let { id -> state.active.bankCredits.firstOrNull { it.id == id } }
    val sales = state.engine.sales.filter { s -> existing == null || s.sale.id == existing.saleId }.sortedBy { it.sale.code }
    val accounts = state.active.accounts.sortedBy { it.code }
    var saleId by remember(creditId) { mutableStateOf(existing?.saleId ?: presetSaleId ?: sales.firstOrNull { it.creditPending.signum() > 0 }?.sale?.id ?: sales.firstOrNull()?.sale?.id) }
    var date by remember(creditId) { mutableStateOf(existing?.creditDate ?: state.today) }
    var amount by remember(creditId) { mutableStateOf(existing?.amountCredited?.toPlainString().orEmpty()) }
    var accountId by remember(creditId) { mutableStateOf(existing?.accountId ?: accounts.firstOrNull()?.id) }
    var utr by remember(creditId) { mutableStateOf(existing?.utrReference.orEmpty()) }
    var remarks by remember(creditId) { mutableStateOf(existing?.remarks.orEmpty()) }
    var picker by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val saleComp = saleId?.let { id -> state.engine.sales.firstOrNull { it.sale.id == id } }
    val account = accounts.firstOrNull { it.id == accountId }
    val parsedAmount = parseMoneyInput(amount) ?: BigDecimal.ZERO
    val creditedOther = state.engine.sales.filter { it.sale.id == saleId }.flatMap { s ->
        state.active.bankCredits.filter { it.saleId == s.sale.id && it.id != existing?.id }
    }.fold(BigDecimal.ZERO) { acc, c -> acc + c.amountCredited }
    val pendingAfter = saleComp?.let { Money.round2(it.netSaleAmount - creditedOther - parsedAmount) } ?: BigDecimal.ZERO

    fun save() {
        if (saving) return
        if (saleId == null || accountId == null) { error = "Select a sale and credited account"; return }
        saving = true
        scope.launch {
            try {
                val draft = BankCredit(
                    id = existing?.id ?: 0, code = existing?.code.orEmpty(),
                    saleId = saleId!!, creditDate = date, amountCredited = parsedAmount,
                    accountId = accountId!!, utrReference = utr.takeIf { it.isNotBlank() }, remarks = remarks,
                )
                val saved = if (existing == null) repo.createBankCredit(draft) else repo.updateBankCredit(draft)
                onSaved(saved.id)
            } catch (e: Exception) {
                error = e.message ?: "Could not save bank credit"
            } finally { saving = false }
        }
    }

    FormScaffold(
        title = if (existing == null) "Record Bank Credit" else "Edit ${existing.code}",
        onBack = onBack, onSave = { save() },
        onClear = if (existing == null) ({
            saleId = presetSaleId ?: sales.firstOrNull { it.creditPending.signum() > 0 }?.sale?.id ?: sales.firstOrNull()?.sale?.id
            date = state.today; amount = ""; accountId = accounts.firstOrNull()?.id; utr = ""; remarks = ""
        }) else null,
        saving = saving,
    ) {
        SectionCard(title = "Credit details") {
            PickerField(
                "Sale *", saleComp?.let { "${it.sale.code} · ${it.ipoName}" }, { picker = "sale" },
                supportingText = saleComp?.let { "Net sale ${Money.formatIndian(it.netSaleAmount, true)} · credited ${Money.formatIndian(it.actuallyCredited, true)} · pending ${Money.formatIndian(it.creditPending, true)}" },
                enabled = existing == null,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(amount, { amount = it }, "Amount credited *", Modifier.weight(1f), KeyboardType.Decimal, prefix = "₹")
                AppDateField("Credit date *", date, { if (it != null) date = it }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            PickerField(
                "Credited account *", account?.let { "${it.code} | ${it.holderName} (${enumLabel(it.ownerType)})" }, { picker = "account" },
                supportingText = if (account?.ownerType == OwnerType.FRIEND) "Friend-owned account: this credit immediately increases the friend pool." else "Self/Other account: does not affect the friend pool.",
            )
            Spacer(Modifier.height(8.dp))
            AppTextField(utr, { utr = it }, "UTR / reference")
            Spacer(Modifier.height(8.dp))
            AppTextField(remarks, { remarks = it }, "Remarks", singleLine = false)
        }
        CalculatedCard {
            if (saleComp != null) {
                KeyValueMoneyRow("Net sale amount", saleComp.netSaleAmount)
                KeyValueMoneyRow("Already credited (other rows)", creditedOther)
                KeyValueMoneyRow("Credit pending after this", pendingAfter)
                if (pendingAfter < BigDecimal.ZERO) Text("Credits would exceed the net sale amount — save will be blocked.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            KeyValueRow("Effect on friend pool", if (account?.ownerType == OwnerType.FRIEND) "Increases by ${Money.formatIndian(parsedAmount, true)}" else "No effect")
            KeyValueRow("Effect on P/L", "No effect — P/L is recognised on the sale date")
        }
    }
    if (picker != null) {
        when (picker) {
            "sale" -> SearchablePickerDialog(
                title = "Select sale",
                options = sales.map { s ->
                    PickerOption(s.sale.id, "${s.sale.code} · ${s.ipoName}", "Net ${Money.formatIndian(s.netSaleAmount, true)} · credited ${Money.formatIndian(s.actuallyCredited, true)} · pending ${Money.formatIndian(s.creditPending, true)}")
                },
                selectedId = saleId, onSelect = { saleId = it.id }, onDismiss = { picker = null },
            )
            "account" -> SearchablePickerDialog(
                title = "Credited account",
                options = accounts.map { PickerOption(it.id, "${it.code} | ${it.holderName}", "${it.nickname} · ${enumLabel(it.ownerType)}") },
                selectedId = accountId, onSelect = { accountId = it.id }, onDismiss = { picker = null },
            )
        }
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Cannot save bank credit") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}
