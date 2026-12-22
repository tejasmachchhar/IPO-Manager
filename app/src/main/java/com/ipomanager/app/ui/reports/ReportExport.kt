package com.ipomanager.app.ui.reports

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ipomanager.app.data.report.PdfExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream

data class PdfSpec(
    val title: String,
    val subtitle: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val footerNote: String? = null,
)

private suspend fun writeUri(context: Context, uri: android.net.Uri, block: (OutputStream) -> Unit): Result<Unit> =
    withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("Could not open destination for writing")
            out.use(block)
        }
    }

@Composable
fun ReportExportBar(
    fileBase: String,
    csv: () -> String,
    pdf: () -> PdfSpec,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCsv by remember { mutableStateOf<String?>(null) }
    var pendingPdf by remember { mutableStateOf<PdfSpec?>(null) }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val text = pendingCsv
        pendingCsv = null
        if (uri == null || text == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = writeUri(context, uri) { out -> out.write(text.toByteArray(Charsets.UTF_8)) }
            onMessage(result.fold({ "CSV exported" }, { "CSV export failed: ${it.message}" }))
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val spec = pendingPdf
        pendingPdf = null
        if (uri == null || spec == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = writeUri(context, uri) { out ->
                PdfExporter.export(out, spec.title, spec.subtitle, spec.headers, spec.rows, spec.footerNote)
            }
            onMessage(result.fold({ "PDF exported" }, { "PDF export failed: ${it.message}" }))
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = {
                pendingCsv = csv()
                csvLauncher.launch("$fileBase.csv")
            },
            modifier = Modifier.weight(1f),
        ) { Text("Export CSV") }
        OutlinedButton(
            onClick = {
                pendingPdf = pdf()
                pdfLauncher.launch("$fileBase.pdf")
            },
            modifier = Modifier.weight(1f),
        ) { Text("Export PDF") }
    }
}
