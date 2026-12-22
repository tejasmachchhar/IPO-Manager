package com.ipomanager.app.ui.reconciliation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.ui.AppUiState
import com.ipomanager.app.ui.components.*
import com.ipomanager.app.ui.theme.GainGreen
import com.ipomanager.app.ui.theme.LossRed

@Composable
fun ReconciliationScreen(
    state: AppUiState,
    onBack: () -> Unit,
) {
    var statedText by remember { mutableStateOf("") }
    val stated = parseMoneyInput(statedText)
    val rec = remember(state.active, stated) { state.engine.reconciliation(stated) }
    val tone = if (rec.status == "Reconciled") "reconciled" else "mismatch"

    ScreenScaffold(title = "Reconciliation", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
        ) {
            item {
                SectionCard(
                    title = "Friend fund pool reconciliation",
                    trailing = { StatusPill(rec.status, tone) },
                ) {
                    Text(
                        "One-to-many in both directions: a transfer can fund many applications and an application can use many transfers. Refunds release each allocation proportionally.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile(
                            "Available free balance",
                            Money.formatIndian(rec.availableForNewIpo, false),
                            Modifier.weight(1f),
                            tone = if (rec.availableForNewIpo.signum() < 0) LossRed else GainGreen,
                            sub = "With friend, free for new IPOs",
                        )
                        MetricTile(
                            "Unexplained difference",
                            Money.formatIndian(rec.unexplainedDifference, true),
                            Modifier.weight(1f),
                            tone = if (rec.unexplainedDifference.signum() != 0) LossRed else GainGreen,
                            sub = if (rec.unexplainedDifference.signum() == 0) "Balanced" else "Needs review",
                        )
                    }
                }
            }
            item {
                SectionCard(title = "Flow of friend funds") {
                    KeyValueMoneyRow("Transferred by me", rec.transferredByMe)
                    KeyValueMoneyRow("Sale proceeds credited into friend accounts", rec.saleProceedsInFriendAccounts)
                    KeyValueMoneyRow("Total reached friend", rec.totalReachedFriend)
                    Spacer(Modifier.height(6.dp))
                    KeyValueMoneyRow("Invested in allotted shares (allocated, not released)", rec.investedInAllottedShares)
                    KeyValueMoneyRow("Blocked in active applications", rec.blockedInActiveIpos)
                    KeyValueMoneyRow("Refund pending but not yet released", rec.pendingRefundNotReleased)
                    KeyValueMoneyRow("Returned to me (actually received)", rec.returnedToMeActuallyReceived)
                    Spacer(Modifier.height(6.dp))
                    KeyValueMoneyRow("Total accounted for", rec.totalAccountedFor)
                    KeyValueMoneyRow("Unexplained difference", rec.unexplainedDifference, signed = true)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Invested in shares", Money.formatIndian(rec.investedInAllottedShares, false), Modifier.weight(1f))
                        MetricTile("Blocked in IPOs", Money.formatIndian(rec.blockedInActiveIpos, false), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Refund pending", Money.formatIndian(rec.pendingRefundNotReleased, false), Modifier.weight(1f))
                        MetricTile("Returned to me", Money.formatIndian(rec.returnedToMeActuallyReceived, false), Modifier.weight(1f))
                    }
                }
            }
            item {
                SectionCard(title = "Pending items & checks") {
                    KeyValueMoneyRow("Returns requested but not received (no balance effect)", rec.returnRequestedNotReceived)
                    KeyValueMoneyRow("Friend should return if not reused", rec.friendShouldReturnIfNotReused)
                    KeyValueMoneyRow("Used but source unknown", rec.usedButSourceUnknown)
                    KeyValueMoneyRow("Friend applications still needing funds", rec.friendAppsStillNeedingFunds)
                    KeyValueMoneyRow("Total pending reconciliation", rec.totalPendingReconciliation)
                    KeyValueMoneyRow("Refunds released cumulatively", rec.releasedByRefundsCumulative)
                }
            }
            item {
                SectionCard(title = "Compare with friend's stated balance") {
                    AppTextField(
                        value = statedText,
                        onValueChange = { statedText = it },
                        label = "Friend's stated free balance",
                        keyboardType = KeyboardType.Decimal,
                        prefix = "₹",
                        supportingText = "Optional. Enter the figure your friend reports; the difference is shown below.",
                    )
                    if (stated != null) {
                        Spacer(Modifier.height(8.dp))
                        KeyValueMoneyRow("Ledger free balance", rec.availableForNewIpo)
                        KeyValueMoneyRow("Friend's stated balance", stated)
                        KeyValueMoneyRow("Difference", Money.round2(stated - rec.availableForNewIpo), signed = true)
                        Spacer(Modifier.height(6.dp))
                        StatusPill(
                            if (rec.status == "Reconciled") "Reconciled — matches ledger" else "Mismatch — explain the difference",
                            if (rec.status == "Reconciled") "reconciled" else "mismatch",
                        )
                    }
                }
            }
            item {
                SectionCard(title = "Self-side funds") {
                    KeyValueMoneyRow("Self money blocked in own applications", rec.selfBlockedInOwnApplications)
                    KeyValueMoneyRow("Self refunds pending", rec.selfRefundPending)
                    KeyValueMoneyRow("Self invested through own accounts", rec.selfInvestedThroughOwnAccounts)
                    KeyValueMoneyRow("Sale proceeds to my / other accounts", rec.saleProceedsToMyOrOther)
                    KeyValueMoneyRow("Sale proceeds awaiting bank credit", rec.saleProceedsAwaitingBankCredit)
                }
            }
            item {
                SectionCard(title = "Integrity checks (${rec.integrityChecks.size})") {
                    Text(
                        "Checks run automatically over the live ledger. Counts show affected records.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    rec.integrityChecks.forEach { check ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(check.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("${check.count} record(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(
                                check.status,
                                when (check.status) {
                                    "Reconciled" -> "reconciled"
                                    "Mismatch" -> "mismatch"
                                    "Pending" -> "pending"
                                    else -> "action"
                                },
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                    if (rec.integrityChecks.isEmpty()) {
                        Text("All checks reconciled.", color = GainGreen, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item {
                SectionCard(title = "Formulas used") {
                    Text(
                        "Friend fund pool:\n" +
                            "• Total reached friend = Transfers sent by me + Sale proceeds credited into friend-owned accounts\n" +
                            "• Accounted for = Invested in allotted shares + Blocked in active applications + Refunds pending not yet released + Returns actually received\n" +
                            "• Free balance = Total reached friend − Accounted for\n" +
                            "• Refunds release linked allocations proportionally; requested (unreceived) returns affect nothing until received.\n\n" +
                            "Application level:\n" +
                            "• Friend funds invested = max(0, min(Actual debit, Linked − Released))\n" +
                            "• Cost of shares held = round2(Actual debit × Shares held ÷ Shares allotted)\n" +
                            "• Net realised P/L = Net sale value − (Actual debit × Shares sold ÷ Shares allotted)\n" +
                            "• Refund pending = max(0, Committed − Actual debit − Released)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
