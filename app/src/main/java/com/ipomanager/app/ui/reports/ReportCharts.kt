package com.ipomanager.app.ui.reports

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ipomanager.app.ui.theme.GainGreen
import com.ipomanager.app.ui.theme.LossRed
import java.math.BigDecimal
import kotlin.math.ceil

/** Lightweight custom Canvas bar chart for P/L and comparison visuals. */
@Composable
fun CanvasBarChart(
    labels: List<String>,
    values: List<BigDecimal>,
    modifier: Modifier = Modifier,
    height: Dp = 190.dp,
) {
    val labelColorArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val gridArgb = MaterialTheme.colorScheme.surfaceVariant.toArgb()
    val lossArgb = LossRed.toArgb()
    val gainArgb = GainGreen.toArgb()

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val n = values.size.coerceAtLeast(1)
        val topPad = 16f
        val bottomPad = 30f
        val sidePad = 8f
        val chartH = size.height - topPad - bottomPad
        val chartW = size.width - sidePad * 2
        val maxV = values.maxOfOrNull { it.toDouble() } ?: 0.0
        val minV = values.minOfOrNull { it.toDouble() } ?: 0.0
        val hi = maxOf(maxV, 0.0)
        val lo = minOf(minV, 0.0)
        val range = (hi - lo).let { if (it <= 0.0) 1.0 else it }
        val baselineY = topPad + (hi / range * chartH).toFloat()

        drawLine(Color(gridArgb), Offset(sidePad, baselineY), Offset(size.width - sidePad, baselineY), strokeWidth = 1.5f)
        if (lo < 0 && hi > 0) {
            // zero baseline is already core; subtle top guide
            drawLine(Color(gridArgb), Offset(sidePad, topPad), Offset(size.width - sidePad, topPad), strokeWidth = 0.8f)
        }

        val slot = chartW / n
        val barW = (slot * 0.58f).coerceAtLeast(3f)
        values.forEachIndexed { idx, value ->
            val v = value.toDouble()
            val y = topPad + ((hi - v) / range * chartH).toFloat()
            val left = sidePad + idx * slot + (slot - barW) / 2f
            val top = minOf(y, baselineY)
            val h = kotlin.math.abs(baselineY - y).coerceAtLeast(1.5f)
            drawRect(
                color = if (v >= 0) Color(gainArgb) else Color(lossArgb),
                topLeft = Offset(left, top),
                size = Size(barW, h),
            )
        }

        val textPaint = Paint().apply {
            color = labelColorArgb
            textSize = 10.sp.toPx()
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
        }
        val every = ceil(n / 7.0).toInt().coerceAtLeast(1)
        labels.forEachIndexed { idx, label ->
            if (idx % every == 0) {
                val cx = sidePad + idx * slot + slot / 2f
                drawContext.canvas.nativeCanvas.drawText(
                    label.take(6),
                    cx,
                    size.height - 10f,
                    textPaint,
                )
            }
        }
    }
}
