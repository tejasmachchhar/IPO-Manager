package com.ipomanager.app.data.report

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Simple A4 portrait table PDF renderer using android.graphics.pdf.PdfDocument. */
object PdfExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    fun export(
        output: OutputStream,
        title: String,
        subtitle: String,
        headers: List<String>,
        rows: List<List<String>>,
        footerNote: String? = null,
    ) {
        val doc = PdfDocument()
        val titlePaint = Paint().apply {
            color = Color.rgb(20, 33, 61); textSize = 18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subPaint = Paint().apply {
            color = Color.rgb(70, 80, 95); textSize = 9f; isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.WHITE; textSize = 8.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val cellPaint = Paint().apply {
            color = Color.rgb(30, 30, 30); textSize = 8.5f; isAntiAlias = true
        }
        val linePaint = Paint().apply { color = Color.rgb(205, 210, 218); strokeWidth = 0.5f }
        val headerBg = Paint().apply { color = Color.rgb(31, 78, 121) }

        val generated = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US).format(Date())
        var pageNumber = 0
        var y = 0f
        var page: PdfDocument.Page? = null
        val colWidth = (PAGE_WIDTH - 2 * MARGIN) / headers.size.coerceAtLeast(1)

        fun startPage() {
            pageNumber++
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            val p = doc.startPage(pageInfo)
            val canvas = p.canvas
            canvas.drawColor(Color.WHITE)
            if (pageNumber == 1) {
                canvas.drawText(title, MARGIN, 54f, titlePaint)
                var sy = 72f
                for (line in (subtitle + "\nGenerated " + generated).split("\n")) {
                    canvas.drawText(line.take(110), MARGIN, sy, subPaint)
                    sy += 13f
                }
                y = sy + 8f
            } else {
                canvas.drawText("$title (continued)", MARGIN, 48f, titlePaint)
                y = 66f
            }
            // header row
            val rowHeight = 22f
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowHeight, headerBg)
            headers.forEachIndexed { idx, h ->
                canvas.drawText(ellipsize(h, colWidth, headerPaint), MARGIN + idx * colWidth + 4f, y + 15f, headerPaint)
            }
            y += rowHeight
            page = p
        }

        fun finishPage() {
            page?.let { p ->
                p.canvas.drawText("Page $pageNumber", PAGE_WIDTH - MARGIN - 42f, PAGE_HEIGHT - 20f, subPaint)
                if (footerNote != null && pageNumber == 1) {
                    p.canvas.drawText(footerNote.take(110), MARGIN, PAGE_HEIGHT - 20f, subPaint)
                }
                doc.finishPage(p)
            }
            page = null
        }

        startPage()
        for (row in rows) {
            if (y > PAGE_HEIGHT - 58f) {
                finishPage()
                startPage()
            }
            row.forEachIndexed { idx, value ->
                val text = ellipsize(value, colWidth, cellPaint)
                // right-align monetary/numeric-looking values
                val numeric = value.trim().matches(Regex("^-?₹?[0-9,]+(\\.\\d+)?%?$"))
                val x = if (numeric) {
                    MARGIN + (idx + 1) * colWidth - 4f - cellPaint.measureText(text)
                } else MARGIN + idx * colWidth + 4f
                page?.canvas?.drawText(text, x, y + 15f, cellPaint)
            }
            y += 22f
            page?.canvas?.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        }
        if (rows.isEmpty()) {
            page?.canvas?.drawText("No records match the current filters.", MARGIN + 4f, y + 18f, cellPaint)
        }
        finishPage()
        doc.writeTo(output)
        doc.close()
    }

    private fun ellipsize(text: String, maxWidth: Float, paint: Paint): String {
        if (paint.measureText(text) <= maxWidth - 6f) return text
        var t = text
        while (t.length > 1 && paint.measureText("$t…") > maxWidth - 6f) t = t.dropLast(1)
        return "$t…"
    }
}
