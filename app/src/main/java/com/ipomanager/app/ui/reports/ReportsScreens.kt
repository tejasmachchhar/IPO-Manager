package com.ipomanager.app.ui.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ipomanager.app.data.csv.Csv
import com.ipomanager.app.domain.calc.AllTimeSummary
import com.ipomanager.app.domain.calc.ApplicationComputed
import com.ipomanager.app.domain.calc.FinancialCalendar
import com.ipomanager.app.domain.calc.FinancialYearPnl
import com.ipomanager.app.domain.calc.HistoryFilter
import com.ipomanager.app.domain.model.*
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.components.*
import com.ipomanager.app.ui.theme.GainGreen
import com.ipomanager.app.ui.theme.LossRed
import java.math.BigDecimal

private fun plain(amount: BigDecimal) = amount.toPlainString()
private fun signed(amount: BigDecimal) = (if (amount.signum() > 0) "+" else "") + Money.formatIndian(amount, true)

private fun ipoCsv(state: AppUiState): String {
    val headers = listOf("IPO Code", "Name", "Type", "Applications", "Successful", "Unsuccessful", "Shares Allotted", "Shares Sold", "Allotment Investment", "Net Sale Value", "Bank Credits", "Net Realised P/L", "Unrealised P/L", "Status")
    val rows = state.engine.ipos.sortedBy { it.ipo.code }.map { c ->
        listOf(
            c.ipo.code, c.ipo.name, enumLabel(c.ipo.ipoType), c.applications.toString(), c.successfulApps.toString(),
            c.unsuccessfulApps.toString(), c.sharesAllotted.toString(), c.sharesSold.toString(),
            plain(c.allotmentInvestment), plain(c.netSaleValue), plain(c.bankCredits), plain(c.netRealisedPnl),
            c.unrealisedPnl?.let { plain(it) }.orEmpty(), enumLabel(c.ipo.statusOverride ?: c.currentStatus ?: IpoStatus.UPCOMING),
        )
    }
    return Csv.serialize(headers, rows)
}

private fun ipoPdf(state: AppUiState): PdfSpec {
    val rows = state.engine.ipos.sortedBy { it.ipo.code }.map { c ->
        listOf(
            c.ipo.code, c.ipo.name, c.applications.toString(), "${c.sharesAllotted}/${c.sharesSold}",
            Money.formatIndian(c.allotmentInvestment, true), Money.formatIndian(c.netSaleValue, true),
            Money.formatIndian(c.netRealisedPnl, true),
        )
    }
    return PdfSpec(
        title = "IPO-wise Report",
        subtitle = "All active IPOs · amounts in INR",
        headers = listOf("Code", "IPO", "Apps", "Allotted/Sold", "Investment", "Net Sale", "Net P/L"),
        rows = rows,
        footerNote = "IPO Manager — offline report",
    )
}

private fun accountCsv(state: AppUiState): String {
    val headers = listOf("Account Code", "Holder", "Type", "Nickname", "Applications", "Successful", "Unsuccessful", "Allotment Ratio %", "Investment", "Still Blocked", "Actual Debit", "Refunds Released", "Bank Credits", "Net Realised P/L")
    val rows = state.engine.accountReports().map { r ->
        listOf(
            r.account.code, r.account.holderName, enumLabel(r.account.ownerType), r.account.nickname,
            r.applications.toString(), r.successful.toString(), r.unsuccessful.toString(),
            r.allotmentRatio?.multiply(BigDecimal(100))?.setScale(2, java.math.RoundingMode.HALF_UP)?.toPlainString().orEmpty(),
            plain(r.investment), plain(r.stillBlocked), plain(r.actualDebit), plain(r.released), plain(r.bankCredits), plain(r.netRealisedPnl),
        )
    }
    return Csv.serialize(headers, rows)
}

private fun accountPdf(state: AppUiState): PdfSpec {
    val rows = state.engine.accountReports().map { r ->
        listOf(
            r.account.code, r.account.holderName, enumLabel(r.account.ownerType), r.applications.toString(),
            r.allotmentRatio?.multiply(BigDecimal(100))?.setScale(1, java.math.RoundingMode.HALF_UP)?.toPlainString()?.plus("%") ?: "—",
            Money.formatIndian(r.investment, true), Money.formatIndian(r.actualDebit, true),
            Money.formatIndian(r.netRealisedPnl, true),
        )
    }
    return PdfSpec(
        title = "Account-wise Report",
        subtitle = "Active accounts · amounts in INR",
        headers = listOf("Code", "Holder", "Type", "Apps", "Allot %", "Investment", "Debit", "Net P/L"),
        rows = rows,
    )
}

private fun pnlCsv(pnl: FinancialYearPnl): String {
    val headers = listOf("Month", "Investment", "Net Sale Value", "Cost of Shares Sold", "Net Realised P/L", "Bank Credits")
    val rows = pnl.rows.map { r ->
        listOf(r.monthLabel, plain(r.investment), plain(r.netSaleValue), plain(r.costOfSharesSold), plain(r.netRealisedPnl), plain(r.bankCredits))
    } + listOf(
        listOf("TOTAL", plain(pnl.totalInvestment), plain(pnl.totalNetSaleValue), plain(pnl.totalCostOfSharesSold), plain(pnl.totalNetRealisedPnl), plain(pnl.totalBankCredits)),
    )
    return Csv.serialize(headers, rows)
}

private fun pnlPdf(pnl: FinancialYearPnl): PdfSpec {
    val rows = pnl.rows.map { r ->
        listOf(
            r.monthLabel, Money.formatIndian(r.investment, true), Money.formatIndian(r.netSaleValue, true),
            Money.formatIndian(r.costOfSharesSold, true), Money.formatIndian(r.netRealisedPnl, true), Money.formatIndian(r.bankCredits, true),
        )
    } + listOf(
        listOf(
            "TOTAL", Money.formatIndian(pnl.totalInvestment, true), Money.formatIndian(pnl.totalNetSaleValue, true),
            Money.formatIndian(pnl.totalCostOfSharesSold, true), Money.formatIndian(pnl.totalNetRealisedPnl, true), Money.formatIndian(pnl.totalBankCredits, true),
        ),
    )
    return PdfSpec(
        title = "Profit & Loss — ${pnl.fyLabel}",
        subtitle = "Recognised on sale date · investment on allotment date · monthly",
        headers = listOf("Month", "Investment", "Net Sale", "Cost Sold", "Net P/L", "Bank Credits"),
        rows = rows,
        footerNote = "P/L is recognised on the sale date, not on the bank credit date.",
    )
}

private fun historyCsv(rows: List<ApplicationComputed>): String {
    val headers = listOf("Application", "IPO", "Account", "Method", "Date", "Stage", "Status", "Application Amount", "Actual Debit", "Refunds Released", "Shares Allotted", "Shares Sold", "Net Sale", "Net Realised P/L", "Refund Pending", "Credit Pending")
    val data = rows.map { c ->
        listOf(
            c.app.code, c.ipoLabel, c.accountHolder, enumLabel(c.app.applicationMethod), c.app.applicationDate.toString(),
            enumLabel(c.app.applicationStage), enumLabel(c.status), plain(c.applicationAmount), plain(c.actualDebit),
            plain(c.released), c.sharesAllotted.toString(), c.sharesSold.toString(), plain(c.netSaleValue),
            plain(c.netRealisedPnl), plain(c.refundPending), plain(c.saleCreditPending),
        )
    }
    return Csv.serialize(headers, data)
}

private fun historyPdf(rows: List<ApplicationComputed>): PdfSpec = PdfSpec(
    title = "Application History",
    subtitle = "${rows.size} application(s) · amounts in INR",
    headers = listOf("App", "IPO", "Method", "Status", "Amount", "Debit", "Sold", "Net P/L"),
    rows = rows.map { c ->
        listOf(
            c.app.code, c.ipoName, enumLabel(c.app.applicationMethod), enumLabel(c.status),
            Money.formatIndian(c.applicationAmount, true), Money.formatIndian(c.actualDebit, true),
            c.sharesSold.toString(), Money.formatIndian(c.netRealisedPnl, true),
        )
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    state: AppUiState,
    onBack: () -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val tabs = listOf("Overview", "P & L", "IPO-wise", "Account-wise", "History")
    val currentFy = FinancialCalendar.financialYearStart(state.today)
    var fyStart by remember { mutableStateOf(currentFy) }
    val pnl = remember(state.active, fyStart) { state.engine.profitAndLoss(fyStart) }
    val allTime = remember(state.active) { state.engine.allTimeSummary() }
    val historyFilterState = remember { mutableStateOf(HistoryFilter()) }
    val historyFilter = historyFilterState.value
    val historyRows = state.engine.history(historyFilter)
    val years = remember(state.active) {
        (state.engine.applications.map { FinancialCalendar.financialYearStart(it.app.applicationDate) } + currentFy)
            .distinct().sortedDescending()
    }
    val ipoChart = state.engine.ipos.sortedBy { it.ipo.code }

    ScreenScaffold(title = "Reports", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp, divider = {}) {
                tabs.forEachIndexed { idx, title ->
                    Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(title) })
                }
            }
            Spacer(Modifier.height(8.dp))
            when (tab) {
                0 -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    item {
                        ReportExportBar(
                            fileBase = "ipo_overview",
                            csv = { ipoCsv(state) },
                            pdf = { ipoPdf(state) },
                            onMessage = { message = it },
                        )
                    }
                    item { AllTimeCard(allTime) }
                    item {
                        SectionCard(title = "Net realised P/L by IPO") {
                            if (ipoChart.isEmpty()) {
                                Text("No IPO records yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            } else {
                                CanvasBarChart(
                                    labels = ipoChart.map { it.ipo.code.removePrefix("IPO") },
                                    values = ipoChart.map { it.netRealisedPnl },
                                )
                                Text(
                                    "Bars show net realised P/L (green gain, red loss). Only sales on/after allotment are recognised.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    item {
                        SectionCard(title = "Investment vs sale proceeds by IPO") {
                            if (ipoChart.isEmpty()) {
                                Text("No data.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                ipoChart.forEach { c ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${c.ipo.code} · ${c.ipo.name}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text("Investment ${Money.formatIndian(c.allotmentInvestment, true)} · Sale ${Money.formatIndian(c.netSaleValue, true)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            MoneyText(c.netRealisedPnl, signed = true)
                                            if (c.unrealisedPnl != null && c.unrealisedPnl.signum() != 0) {
                                                Text("Unrealised ${signed(c.unrealisedPnl)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                }
                            }
                        }
                    }
                }
                1 -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            years.forEach { y ->
                                FilterChip(selected = fyStart == y, onClick = { fyStart = y }, label = { Text(FinancialCalendar.fyLabel(y)) })
                            }
                        }
                    }
                    item {
                        ReportExportBar(
                            fileBase = "ipo_pnl_${pnl.fyLabel.replace(" ", "_")}",
                            csv = { pnlCsv(pnl) },
                            pdf = { pnlPdf(pnl) },
                            onMessage = { message = it },
                        )
                    }
                    item {
                        SectionCard(title = pnl.fyLabel) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricTile("Investment", Money.formatIndian(pnl.totalInvestment, false), Modifier.weight(1f), sub = "On allotment date")
                                MetricTile("Net sale", Money.formatIndian(pnl.totalNetSaleValue, false), Modifier.weight(1f), sub = "On sale date")
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricTile("Cost sold", Money.formatIndian(pnl.totalCostOfSharesSold, false), Modifier.weight(1f))
                                MetricTile(
                                    "Net P/L", (if (pnl.totalNetRealisedPnl.signum() > 0) "+" else "") + Money.formatIndian(pnl.totalNetRealisedPnl, false),
                                    Modifier.weight(1f),
                                    tone = if (pnl.totalNetRealisedPnl.signum() < 0) LossRed else GainGreen,
                                    sub = "Realised",
                                )
                            }
                        }
                    }
                    item {
                        SectionCard(title = "Monthly net realised P/L") {
                            CanvasBarChart(
                                labels = pnl.rows.map { it.monthLabel },
                                values = pnl.rows.map { it.netRealisedPnl },
                            )
                        }
                    }
                    item {
                        SectionCard(title = "Monthly breakdown") {
                            pnl.rows.forEach { r ->
                                val hasData = r.investment.signum() != 0 || r.netSaleValue.signum() != 0 || r.bankCredits.signum() != 0 || r.netRealisedPnl.signum() != 0
                                if (hasData) {
                                    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(r.monthLabel, style = MaterialTheme.typography.titleSmall)
                                            MoneyText(r.netRealisedPnl, signed = true, style = MaterialTheme.typography.titleSmall)
                                        }
                                        KeyValueMoneyRow("Investment (allotted)", r.investment)
                                        KeyValueMoneyRow("Net sale value", r.netSaleValue)
                                        KeyValueMoneyRow("Cost of shares sold", r.costOfSharesSold)
                                        KeyValueMoneyRow("Bank credits received", r.bankCredits)
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                }
                            }
                            if (pnl.rows.none { it.investment.signum() != 0 || it.netSaleValue.signum() != 0 || it.netRealisedPnl.signum() != 0 || it.bankCredits.signum() != 0 }) {
                                Text("No allotment, sale or credit activity in ${pnl.fyLabel}.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            }
                            Spacer(Modifier.height(8.dp))
                            KeyValueMoneyRow("Total investment", pnl.totalInvestment)
                            KeyValueMoneyRow("Total net sale value", pnl.totalNetSaleValue)
                            KeyValueMoneyRow("Total cost of shares sold", pnl.totalCostOfSharesSold)
                            KeyValueMoneyRow("Total net realised P/L", pnl.totalNetRealisedPnl, signed = true)
                            KeyValueMoneyRow("Total bank credits received", pnl.totalBankCredits)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Investment is counted on the allotment date; net sale and P/L on the sale date; bank credits on the credit date. Credits received in a later month never move P/L.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                2 -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    item {
                        ReportExportBar(
                            fileBase = "ipo_wise_report",
                            csv = { ipoCsv(state) },
                            pdf = { ipoPdf(state) },
                            onMessage = { message = it },
                        )
                    }
                    if (ipoChart.isEmpty()) item { EmptyState("No IPOs", "Add IPOs and applications to populate this report.") }
                    items(ipoChart, key = { it.ipo.id }) { c ->
                        SectionCard {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${c.ipo.code} · ${c.ipo.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${enumLabel(c.ipo.ipoType)} · ${c.applications} app(s) · ${c.successfulApps} allotted · ${c.unsuccessfulApps} not", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(enumLabel(c.ipo.statusOverride ?: c.currentStatus ?: IpoStatus.UPCOMING))
                            }
                            Spacer(Modifier.height(6.dp))
                            KeyValueMoneyRow("Allotment investment", c.allotmentInvestment)
                            KeyValueMoneyRow("Net sale value", c.netSaleValue)
                            KeyValueMoneyRow("Bank credits", c.bankCredits)
                            KeyValueMoneyRow("Cost of shares sold", c.costOfSharesSold)
                            KeyValueMoneyRow("Net realised P/L", c.netRealisedPnl, signed = true)
                            if (c.unrealisedPnl != null) KeyValueMoneyRow("Unrealised P/L (at CMP)", c.unrealisedPnl, signed = true)
                            KeyValueRow("Shares allotted / sold", "${c.sharesAllotted} / ${c.sharesSold}")
                            KeyValueMoneyRow("Refund pending", c.refundPending)
                        }
                    }
                }
                3 -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    item {
                        ReportExportBar(
                            fileBase = "account_wise_report",
                            csv = { accountCsv(state) },
                            pdf = { accountPdf(state) },
                            onMessage = { message = it },
                        )
                    }
                    val reportRows = state.engine.accountReports()
                    if (reportRows.isEmpty()) item { EmptyState("No accounts", "Add Self and friend accounts to see account-wise performance.") }
                    items(reportRows, key = { it.account.id }) { r ->
                        SectionCard {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${r.account.code} · ${r.account.holderName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${enumLabel(r.account.ownerType)} · ${r.account.nickname}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(
                                    r.allotmentRatio?.let { Money.formatIndian(it.multiply(BigDecimal(100)), false) + "%" } ?: "No results",
                                    if (r.successful > 0) "ok" else "neutral",
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            KeyValueRow("Applications", "${r.applications} · ${r.successful} allotted · ${r.unsuccessful} not allotted")
                            KeyValueMoneyRow("Investment (application value)", r.investment)
                            KeyValueMoneyRow("Actual debit", r.actualDebit)
                            KeyValueMoneyRow("Refunds released", r.released)
                            KeyValueMoneyRow("Still blocked", r.stillBlocked)
                            KeyValueMoneyRow("Bank credits received", r.bankCredits)
                            KeyValueMoneyRow("Net realised P/L", r.netRealisedPnl, signed = true)
                        }
                    }
                }
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    item {
                        SectionCard(title = "History filters") {
                            Text("Financial year", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = historyFilter.financialYear == null, onClick = { historyFilterState.value = historyFilter.copy(financialYear = null) }, label = { Text("All") })
                                years.forEach { y ->
                                    val label = FinancialCalendar.fyLabel(y)
                                    FilterChip(selected = historyFilter.financialYear == label, onClick = { historyFilterState.value = historyFilter.copy(financialYear = label) }, label = { Text(label) })
                                }
                            }
                            Text("Method", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = historyFilter.method == null, onClick = { historyFilterState.value = historyFilter.copy(method = null) }, label = { Text("All") })
                                ApplicationMethod.entries.forEach { m ->
                                    FilterChip(selected = historyFilter.method == m, onClick = { historyFilterState.value = historyFilter.copy(method = m) }, label = { Text(enumLabel(m)) })
                                }
                            }
                            Text("Result", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(null to "All", "Awaited" to "Awaited", "Allotted" to "Allotted", "Not Allotted" to "Not allotted").forEach { (value, label) ->
                                    FilterChip(selected = historyFilter.result == value, onClick = { historyFilterState.value = historyFilter.copy(result = value) }, label = { Text(label) })
                                }
                            }
                        }
                    }
                    item {
                        ReportExportBar(
                            fileBase = "application_history",
                            csv = { historyCsv(historyRows) },
                            pdf = { historyPdf(historyRows) },
                            onMessage = { message = it },
                        )
                    }
                    item {
                        Text("${historyRows.size} application(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (historyRows.isEmpty()) item { EmptyState("No matching records", "Adjust the history filters or add applications.") }
                    items(historyRows, key = { it.app.id }) { c ->
                        SectionCard {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${c.app.code} · ${c.ipoLabel}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${formatDate(c.app.applicationDate)} · ${enumLabel(c.app.applicationMethod)} · ${c.accountHolder}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(enumLabel(c.status), c.status.name.lowercase())
                            }
                            Spacer(Modifier.height(6.dp))
                            KeyValueMoneyRow("Application amount", c.applicationAmount)
                            KeyValueMoneyRow("Actual debit", c.actualDebit)
                            KeyValueMoneyRow("Refunds released", c.released)
                            KeyValueRow("Shares allotted / sold / held", "${c.sharesAllotted} / ${c.sharesSold} / ${c.sharesHeld}")
                            KeyValueMoneyRow("Net sale value", c.netSaleValue)
                            KeyValueMoneyRow("Net realised P/L", c.netRealisedPnl, signed = true)
                            KeyValueMoneyRow("Refund pending", c.refundPending)
                            KeyValueMoneyRow("Sale credit pending", c.saleCreditPending)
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

@Composable
private fun AllTimeCard(s: AllTimeSummary) {
    SectionCard(title = "All-time summary") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("Total investment", Money.formatIndian(s.totalAllotmentInvestment, false), Modifier.weight(1f), sub = "${s.totalSharesAllotted} shares allotted")
            MetricTile("Shares sold", s.totalSharesSold.toString(), Modifier.weight(1f), sub = "${s.sharesStillHeld} still held")
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("Net sale proceeds", Money.formatIndian(s.netSaleProceedsExpected, false), Modifier.weight(1f), sub = "Expected on sales")
            MetricTile("Bank credits received", Money.formatIndian(s.bankCreditsActuallyReceived, false), Modifier.weight(1f), sub = "Actually credited")
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile(
                "Net realised P/L",
                (if (s.netRealisedPnl.signum() > 0) "+" else "") + Money.formatIndian(s.netRealisedPnl, false),
                Modifier.weight(1f),
                tone = if (s.netRealisedPnl.signum() < 0) LossRed else GainGreen,
                sub = "Realised",
            )
            MetricTile(
                "Unrealised P/L",
                s.unrealisedPnl?.let { (if (it.signum() > 0) "+" else "") + Money.formatIndian(it, false) } ?: "—",
                Modifier.weight(1f),
                tone = s.unrealisedPnl?.let { if (it.signum() < 0) LossRed else GainGreen },
                sub = "At current market price",
            )
        }
        Spacer(Modifier.height(8.dp))
        KeyValueRow("Average selling price", Money.formatIndian(s.averageSellingPrice, true))
        KeyValueMoneyRow("Gross realised P/L", s.grossRealisedPnl, signed = true)
        KeyValueMoneyRow("Cost of shares still held", s.costOfSharesStillHeld)
        KeyValueRow(
            "Net return on cost of shares sold",
            s.netReturnOnCostOfSharesSold?.let { Money.formatIndian(it.multiply(BigDecimal(100)), false) + "%" } ?: "—",
        )
    }
}
