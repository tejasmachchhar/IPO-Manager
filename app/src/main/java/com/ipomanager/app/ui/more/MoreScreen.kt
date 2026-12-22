package com.ipomanager.app.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.components.*

private data class MoreEntry(
    val title: String,
    val subtitle: String,
    val route: String,
    val icon: ImageVector,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(
    state: AppUiState,
    onNavigate: (String) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val rec = state.engine.reconciliation()
    val mismatchCount = state.issues.count { it.severity.name == "MISMATCH" }
    val entries = listOf(
        MoreEntry("Accounts", "${state.active.accounts.size} active account(s) — Self, Friend and Other", "accounts", Icons.Default.AccountBalance),
        MoreEntry("Allotments", "${state.active.allotments.size} allotment record(s)", "allotments", Icons.Default.AssignmentTurnedIn),
        MoreEntry("Share Sales", "${state.active.sales.size} sale(s) — P/L recognised on sale date", "sales", Icons.Default.Sell),
        MoreEntry("Bank Credits", "${state.active.bankCredits.size} credit(s) received against sales", "credits", Icons.Default.AccountBalanceWallet),
        MoreEntry("Reports", "Overview, P&L, IPO-wise, Account-wise, History — CSV & PDF", "reports", Icons.Default.BarChart),
        MoreEntry("Reconciliation", "Friend ${rec.status} · ${Money.formatIndian(rec.availableForNewIpo, true)} free · $mismatchCount mismatch(es)", "reconciliation", Icons.Default.Balance),
        MoreEntry("Audit Log", "${state.auditLogs.size} append-only event(s)", "audit", Icons.Default.History),
        MoreEntry("Backup & Import", "Local .ipobak backup, validated restore, CSV export/import", "backup", Icons.Default.Save),
        MoreEntry("Settings", "Theme, scheduled backup, lookups, sample data, delete all", "settings", Icons.Default.Settings),
        MoreEntry("Help & Data Dictionary", "User guide, calculation notes and field dictionary", "help", Icons.Default.Help),
    )
    ScreenScaffold(
        title = "More",
        bottomBar = bottomBar,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
        ) {
            item {
                SectionCard(title = "Health check") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (mismatchCount == 0 && rec.status == "Reconciled") "All checks reconciled"
                                else "$mismatchCount mismatch(es) · friend pool ${rec.status}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text("${state.issues.size} validation finding(s) across active records", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(
                            if (mismatchCount == 0 && rec.status == "Reconciled") "Reconciled" else "Mismatch",
                            if (mismatchCount == 0 && rec.status == "Reconciled") "reconciled" else "mismatch",
                        )
                    }
                }
            }
            items(entries.size) { idx ->
                val entry = entries[idx]
                SectionCard(modifier = Modifier.clickable { onNavigate(entry.route) }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(entry.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
