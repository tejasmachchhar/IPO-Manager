package com.ipomanager.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ipomanager.app.domain.calc.CheckResult
import com.ipomanager.app.domain.calc.CheckSeverity
import com.ipomanager.app.domain.money.Money
import com.ipomanager.app.ui.theme.GainGreen
import com.ipomanager.app.ui.theme.LossRed
import com.ipomanager.app.ui.theme.WarnAmber
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatDate(date: LocalDate?): String =
    date?.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)) ?: "—"

fun formatDateTime(ts: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale.ENGLISH)
        .withZone(java.time.ZoneId.systemDefault()).format(Instant.ofEpochMilli(ts))

fun BigDecimal.inr(): String = Money.formatIndian(this, true)
fun BigDecimal.inrPlain(): String = Money.formatIndian(this, false)

fun enumLabel(e: Enum<*>): String = e.name.split('_').joinToString(" ") { part ->
    part.lowercase().replaceFirstChar { it.uppercase() }
}

@Composable
fun MoneyText(
    amount: BigDecimal,
    modifier: Modifier = Modifier,
    signed: Boolean = false,
    compact: Boolean = false,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
) {
    val color = when {
        signed && amount.signum() > 0 -> GainGreen
        signed && amount.signum() < 0 -> LossRed
        else -> MaterialTheme.colorScheme.onSurface
    }
    val text = if (compact) Money.formatIndian(amount, false) else Money.formatIndian(amount, true)
    Text(
        text = (if (signed && amount.signum() > 0) "+" else "") + text,
        modifier = modifier,
        color = color,
        fontWeight = if (compact) FontWeight.SemiBold else null,
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun StatusPill(text: String, tone: String = "neutral", modifier: Modifier = Modifier) {
    val (bg, fg) = when (tone.lowercase()) {
        "ok", "reconciled", "allotted", "received", "completed" -> Color(0xFFDDF2E4) to GainGreen
        "pending", "requested", "partial", "draft" -> Color(0xFFFFF0CC) to WarnAmber
        "action", "action required", "upcoming" -> Color(0xFFDCE9F7) to Color(0xFF1F4E79)
        "mismatch", "error", "rejected", "loss" -> Color(0xFFFADAD7) to LossRed
        else -> Color(0xFFE8EAEE) to Color(0xFF4A4F57)
    }
    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(text, color = fg, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
fun CheckPill(check: CheckResult, modifier: Modifier = Modifier) {
    val tone = when (check.severity) {
        CheckSeverity.OK -> if (check.message == "Reconciled") "reconciled" else "ok"
        CheckSeverity.PENDING -> "pending"
        CheckSeverity.ACTION_REQUIRED -> "action"
        CheckSeverity.MISMATCH -> "mismatch"
    }
    StatusPill(check.message, tone, modifier)
}

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(14.dp)) {
            if (title != null) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    trailing?.invoke()
                }
            }
            content()
        }
    }
}

@Composable
fun CalculatedCard(title: String = "Calculated — not editable", content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                title, style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
fun KeyValueRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = valueColor, modifier = Modifier.weight(1.1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
fun KeyValueMoneyRow(label: String, amount: BigDecimal, signed: Boolean = false) {
    val color = when {
        signed && amount.signum() > 0 -> GainGreen
        signed && amount.signum() < 0 -> LossRed
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        MoneyText(amount, Modifier.weight(1.1f), signed = signed, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    tone: Color? = null,
    sub: String? = null,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            Spacer(Modifier.height(3.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tone ?: MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (value.isNotEmpty()) {
            { IconButton(onClick = { onValueChange("") }) { Icon(Icons.Default.Close, contentDescription = "Clear search") } }
        } else null,
        shape = RoundedCornerShape(12.dp),
    )
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    prefix: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth().testTag(label),
        singleLine = singleLine,
        enabled = enabled,
        isError = isError,
        prefix = prefix?.let { { Text(it) } },
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(10.dp),
    )
}

@Composable
fun PickerField(
    label: String,
    selectedText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Select",
    supportingText: String? = null,
    enabled: Boolean = true,
) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Text(
                selectedText ?: placeholder,
                modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (selectedText == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose $label")
        }
        if (supportingText != null) {
            Text(supportingText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

data class PickerOption(val id: Long, val title: String, val subtitle: String = "")

@Composable
fun SearchablePickerDialog(
    title: String,
    options: List<PickerOption>,
    selectedId: Long?,
    onSelect: (PickerOption) -> Unit,
    onDismiss: () -> Unit,
    noneLabel: String? = null,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, options) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) options else options.filter {
            it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 440.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search") },
                    shape = RoundedCornerShape(10.dp),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.fillMaxWidth()) {
                    if (noneLabel != null) {
                        item {
                            ListItem(
                                headlineContent = { Text(noneLabel) },
                                modifier = Modifier.clickable {
                                    onSelect(PickerOption(-1L, noneLabel))
                                    onDismiss()
                                },
                            )
                        }
                    }
                    items(filtered, key = { it.id }) { opt ->
                        ListItem(
                            headlineContent = { Text(opt.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = if (opt.subtitle.isNotBlank()) {
                                { Text(opt.subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                            } else null,
                            trailingContent = if (opt.id == selectedId) {
                                { Text("Selected", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
                            } else null,
                            modifier = Modifier.clickable {
                                onSelect(opt)
                                onDismiss()
                            },
                        )
                    }
                    if (filtered.isEmpty()) {
                        item { EmptyState("No matches", "Try a different search term.") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDateField(
    label: String,
    date: LocalDate?,
    onDateChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    required: Boolean = true,
    supportingText: String? = null,
) {
    var show by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Column(modifier) {
        OutlinedButton(
            onClick = { show = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("$label${if (required) " *" else " (optional)"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatDate(date), style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (supportingText != null) {
            Text(supportingText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
        }
    }
    if (show) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onDateChange(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    show = false
                }) { Text("OK") }
            },
            dismissButton = {
                if (!required && date != null) {
                    TextButton(onClick = { onDateChange(null); show = false }) { Text("Clear") }
                } else {
                    TextButton(onClick = { show = false }) { Text("Cancel") }
                }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirm",
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun OverrideReasonDialog(
    title: String,
    reasons: List<String>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text("This entry breaks a normal guideline. Saving requires an explicit override reason, which is stored in the audit log and the record stays flagged as mismatch:", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = reason, onValueChange = { reason = it },
                    label = { Text("Override reason *") }, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Required — minimum 3 characters") },
                    shape = RoundedCornerShape(10.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(reason.trim()) },
                enabled = reason.trim().length >= 3,
            ) { Text("Override & Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormScaffold(
    title: String,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onClear: (() -> Unit)? = null,
    saveEnabled: Boolean = true,
    saving: Boolean = false,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (onClear != null) {
                        TextButton(onClick = onClear, enabled = !saving) { Text("Clear") }
                    }
                    Button(
                        onClick = onSave,
                        enabled = saveEnabled && !saving,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        if (saving) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else Text("Save")
                    }
                },
            )
        },
        bottomBar = { bottomBar?.invoke() },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    }
                },
                actions = actions,
            )
        },
        floatingActionButton = floatingActionButton,
        bottomBar = bottomBar,
        content = content,
    )
}

fun parseMoneyInput(input: String): BigDecimal? =
    input.trim().replace("₹", "").replace(",", "").takeIf { it.isNotEmpty() }?.toBigDecimalOrNull()
