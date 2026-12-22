package com.ipomanager.app.ui.help

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ipomanager.app.ui.components.ScreenScaffold
import com.ipomanager.app.ui.components.SectionCard

private data class HelpTopic(val title: String, val body: String)

private val guideTopics = listOf(
    HelpTopic(
        "Quick start",
        "1. Add an Account for yourself (Owner type Self) and, if a friend funds your IPO applications, an account for the friend (Owner type Friend).\n" +
            "2. Add an IPO with its price band, lot size and dates. Final issue price is used when set; otherwise price max applies.\n" +
            "3. Add an Application choosing the IPO, account, method (Self funded or Friend funded), lots and stage.\n" +
            "4. If friend money funds the application, record a Fund Transfer from your Self account to the friend, then allocate that transfer to the application (Funds → Allocations).\n" +
            "5. After the allotment date, record the Allotment result (Allotted with shares, or Not Allotted).\n" +
            "6. Record refunds actually released (Funds → Refunds) when money comes back.\n" +
            "7. For allotted shares sold, record a Sale (cost and P/L are recognised on the sale date), then record the Bank Credit actually received.",
    ),
    HelpTopic(
        "How friend funds work",
        "Transfers and allocations are many-to-many: one transfer can fund several applications and one application can draw from several transfers.\n\n" +
            "Friend free balance = Transfers sent by me + Sale proceeds credited into friend-owned accounts − (invested in allotted shares + blocked in active applications + refunds pending release + returns actually received).\n\n" +
            "A refund reduces the application's linked funds and releases each linked allocation proportionally (paise-exact largest remainder), restoring friend free balance. A return is separate: Requested returns do not change any balance; only Received returns with a received date reduce the amount owed by the friend.",
    ),
    HelpTopic(
        "Money and dates",
        "All amounts are stored as exact two-decimal rupees and formatted in Indian style (₹1,23,456.78). Percentages are ratios × 100 with two decimals.\n\n" +
            "Application amount = lots × IPO lot size × price used (or price override). Mandate amount = application amount when mandate is Approved, else zero. Total investment on the dashboard sums application amounts of the filtered applications, including drafts unless the status filter excludes them.",
    ),
    HelpTopic(
        "Profit and loss",
        "Allotment investment counts on the allotment date. Net sale value = shares sold × selling price − charges. Cost of shares sold = actual debit × shares sold ÷ shares allotted (rounded to 2 decimals). Net realised P/L = net sale value − cost of shares sold; it is recognised on the sale date, not the bank credit date.\n\n" +
            "Cost of shares held = actual debit × shares held ÷ shares allotted. Unrealised P/L uses the IPO current market price where set. Bank credits affect cash and the friend pool, never P/L timing or amount.",
    ),
    HelpTopic(
        "Refunds, statuses and overrides",
        "Refund pending = max(0, committed money − actual debit − refunds released). Committed money is linked friend funds for Friend applications, or approved mandate amount for Self applications.\n\n" +
            "Derived application status: Rejected with refund pending shows Refund Pending; after the allotment date with no result shows Allotment Pending; refunds pending shows Refund Pending; Not Allotted shows Not Allotted or Refund Received; a fully allotted and fully sold application with all credits received shows Completed.\n\n" +
            "Unusual entries (allocating to a Self application, allocating above the application or source transfer, refunding above eligible, transferring from a non-Self account) are allowed only with a written override reason, which is stored in the audit log and the row stays flagged.",
    ),
    HelpTopic(
        "Archive, restore and delete",
        "Archiving hides a record from lists, calculations and new links. Archiving an IPO is blocked while active applications reference it; an account while active applications, transfers, refunds, returns or credits reference it; an application while active allocations, refunds, an allotment or active sales exist; a transfer while allocations or active received returns exist; a sale while active credits exist. Restore brings the record back immediately.\n\n" +
            "Allotments are the only hard-deleted record: deleting is blocked while active sales exist, and the deletion is recorded in the append-only audit log.",
    ),
    HelpTopic(
        "Backup, restore and CSV import",
        "Backup & Import → Create backup writes a single self-contained file with the SQLite database and a checksummed manifest. Keep it in a location you control (for example Documents or a USB drive). Restore validates the checksum, schema version, SQLite integrity, foreign keys and row counts, writes a safety copy of the current database to app cache, then swaps the database.\n\n" +
            "CSV export exports each dataset with stable headers and codes. CSV import previews every row before changing anything. Error rows (invalid fields, missing references, duplicate code/application number/allotment, overselling, shares allotted above applied, etc.) are never imported. Warning rows are inconsistent but parseable: they are imported only when you confirm Apply import and remain flagged by validation. Cross-row checks accumulate sales, credits, allocations and refunds inside the same file. Import runs in one transaction, so any failure leaves the database unchanged. Existing codes — including Allotment rows — can be updated only when you enable 'Update matching codes', which still enforces one allotment per application.",
    ),
    HelpTopic(
        "Privacy and offline use",
        "IPO Manager works fully offline. It has no INTERNET permission, no login, no cloud sync and no analytics. Never store bank passwords, UPI PINs, OTPs, card numbers or full account numbers; only a masked Demat ID is supported. Use Settings to change the theme (Light / Dark / System), manage dropdown lists, schedule optional local backups and delete all data while keeping the audit trail.",
    ),
)

private data class DictionaryRow(val field: String, val meaning: String)
private data class DictionaryEntity(val name: String, val codePrefix: String, val purpose: String, val fields: List<DictionaryRow>)

private val dictionary = listOf(
    DictionaryEntity(
        "IPO", "IPO", "An issue being tracked.",
        listOf(
            DictionaryRow("code", "System-generated business code (IPO0001, …)"),
            DictionaryRow("name / company_name", "Issue name and company name"),
            DictionaryRow("ipo_type", "MAINBOARD or SME"),
            DictionaryRow("open/close/allotment/listing dates", "Issue timeline; used for bidding window warnings and allotment-pending status"),
            DictionaryRow("price_min / price_max / final_issue_price", "Price band; final price is used when set, otherwise price max"),
            DictionaryRow("lot_size", "Shares per lot; application shares = lots × lot_size"),
            DictionaryRow("max_investment", "Optional maximum investment for one application"),
            DictionaryRow("listing_price / current_market_price", "Listing price and CMP for unrealised P/L"),
            DictionaryRow("status_override", "Optional manual status overriding the derived status"),
        ),
    ),
    DictionaryEntity(
        "Account", "ACC", "Your or a friend's bank/demat account.",
        listOf(
            DictionaryRow("code", "Business code (ACC0001, …)"),
            DictionaryRow("holder_name / nickname / bank_name", "Identification details"),
            DictionaryRow("owner_type", "SELF, FRIEND or OTHER — drives friend pool and debit source"),
            DictionaryRow("demat_id_masked", "Only masked Demat ID, e.g. XXXX1234"),
            DictionaryRow("upi_id / application_platform", "Optional payment and platform details"),
            DictionaryRow("status", "ACTIVE, INACTIVE or CLOSED"),
        ),
    ),
    DictionaryEntity(
        "Application", "APP", "One IPO application.",
        listOf(
            DictionaryRow("code", "Business code (APP0001, …)"),
            DictionaryRow("ipo_id / account_id", "Linked IPO and bank account"),
            DictionaryRow("application_date", "Date applied; out-of-window dates warn but are allowed"),
            DictionaryRow("application_method", "SELF (own money) or FRIEND (friend funds)"),
            DictionaryRow("application_number / upi_payment_ref", "Optional identifiers; duplicate application numbers are flagged"),
            DictionaryRow("category / applied_through", "Lookup-driven metadata"),
            DictionaryRow("lots / price_override", "Number of lots and optional application price override"),
            DictionaryRow("application_stage", "DRAFT, SUBMITTED, PAYMENT_PENDING, MANDATE_APPROVED, APPLICATION_CONFIRMED, REJECTED"),
            DictionaryRow("mandate_status", "PENDING, APPROVED, REJECTED, NOT_REQUIRED"),
        ),
    ),
    DictionaryEntity(
        "Fund Transfer", "TRF", "Money sent to a friend (or another account).",
        listOf(
            DictionaryRow("code", "Business code (TRF0001, …)"),
            DictionaryRow("transaction_date / transaction_time", "When money was sent"),
            DictionaryRow("amount", "Amount transferred"),
            DictionaryRow("transfer_mode", "Lookup (UPI, Bank Transfer, Cash, Other)"),
            DictionaryRow("sender_account_id / receiver / utr_reference", "Source account, receiver name and bank reference"),
            DictionaryRow("purpose", "Optional purpose note"),
        ),
    ),
    DictionaryEntity(
        "Fund Allocation", "ALC", "Links a transfer's money to an application (both sides optional for pool use).",
        listOf(
            DictionaryRow("code", "Business code (ALC0001, …)"),
            DictionaryRow("transfer_id", "Source transfer; empty means unattributed pool allocation"),
            DictionaryRow("application_id", "Application that uses the funds"),
            DictionaryRow("amount_used", "Portion of transfer attributed to the application"),
            DictionaryRow("utilization_date", "Date the money is treated as used"),
        ),
    ),
    DictionaryEntity(
        "Refund", "RFD", "Actual money released back from an application.",
        listOf(
            DictionaryRow("code", "Business code (RFD0001, …)"),
            DictionaryRow("application_id / refund_date", "Application and date money was released"),
            DictionaryRow("amount_released", "Refund amount; releases linked allocations proportionally"),
            DictionaryRow("released_to_account_id", "Account that received the refund"),
            DictionaryRow("reference", "Bank/UTR reference"),
        ),
    ),
    DictionaryEntity(
        "Return", "RET", "Money returned by the friend to you.",
        listOf(
            DictionaryRow("code", "Business code (RET0001, …)"),
            DictionaryRow("request_date / amount", "Request date and requested amount"),
            DictionaryRow("status", "REQUESTED (no balance effect), RECEIVED or CANCELLED"),
            DictionaryRow("received_date", "Required only when status is RECEIVED"),
            DictionaryRow("transfer_id / received_in_account_id", "Optional source transfer and receiving account"),
            DictionaryRow("utr_reference", "Bank reference"),
        ),
    ),
    DictionaryEntity(
        "Allotment", "ALT", "Allotment result for an application (one per application).",
        listOf(
            DictionaryRow("code", "Business code (ALT0001, …)"),
            DictionaryRow("application_id", "Application; unique — only one allotment per application"),
            DictionaryRow("allotment_date", "Allotment date; drives P&L period for investment"),
            DictionaryRow("result", "ALLOTTED or NOT_ALLOTTED"),
            DictionaryRow("shares_allotted", "Shares allotted (zero when not allotted)"),
            DictionaryRow("allotment_price_override / debit_override", "Optional price or actual debit overrides"),
        ),
    ),
    DictionaryEntity(
        "Sale", "SAL", "Sale of allotted shares.",
        listOf(
            DictionaryRow("code", "Business code (SAL0001, …)"),
            DictionaryRow("application_id / sale_date", "Application and sale date (P&L recognition date)"),
            DictionaryRow("shares_sold", "Shares sold; cannot exceed shares held"),
            DictionaryRow("selling_price / charges", "Price per share and brokerage/charges"),
            DictionaryRow("net_sale_amount (calc)", "shares_sold × selling_price − charges"),
        ),
    ),
    DictionaryEntity(
        "Bank Credit", "CRD", "Actual bank credit received against a sale.",
        listOf(
            DictionaryRow("code", "Business code (CRD0001, …)"),
            DictionaryRow("sale_id / credit_date", "Linked sale and credit date"),
            DictionaryRow("amount_credited", "Amount credited; total credits cannot exceed net sale amount"),
            DictionaryRow("account_id", "Receiving account; FRIEND accounts feed the friend pool"),
            DictionaryRow("utr_reference", "Bank reference"),
        ),
    ),
    DictionaryEntity(
        "Audit Log", "append-only", "Immutable history of all changes.",
        listOf(
            DictionaryRow("timestamp / action", "When and what (CREATED, UPDATED, ARCHIVED, RESTORED, DELETED, OVERRIDE, IMPORT, BACKUP, RESTORE, DATABASE_CLEARED)"),
            DictionaryRow("entity_type / record_code", "Record affected"),
            DictionaryRow("previous_values / new_values", "JSON snapshots of changed record"),
            DictionaryRow("reason", "Override or action reason"),
        ),
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(onBack: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    ScreenScaffold(title = "Help & Data Dictionary", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("User Guide") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Data Dictionary") })
            }
            Spacer(Modifier.height(8.dp))
            when (tab) {
                0 -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    items(guideTopics.size) { idx ->
                        val topic = guideTopics[idx]
                        SectionCard(title = topic.title) {
                            Text(topic.body, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    item {
                        SectionCard(title = "How records link") {
                            Text(
                                "IPO ← Application → Account\n" +
                                    "Application → Allotment (unique) → Sale → Bank Credit\n" +
                                    "Application → Fund Allocation → Fund Transfer → Account (sender)\n" +
                                    "Application → Refund → Account (released to)\n" +
                                    "Fund Transfer → Return (optional)\n\n" +
                                    "Codes are sequential per entity (prefix + 4 digits). Deleting/importing never reuses a code; deleting all data resets sequences to 0001. Archived records keep their codes and links but are excluded from calculations. All dates are ISO yyyy-MM-dd, amounts are exact two-decimal text, and enums are uppercase names.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    items(dictionary) { entity ->
                        SectionCard(title = "${entity.name} · ${entity.codePrefix}") {
                            Text(entity.purpose, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            entity.fields.forEach { f ->
                                Column(Modifier.padding(vertical = 3.dp)) {
                                    Text(f.field, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(f.meaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
