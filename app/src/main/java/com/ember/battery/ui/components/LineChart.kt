package com.ember.battery.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Simple time-series line chart with a soft gradient fill and a zero line when values cross zero. */
@Composable
fun LineChart(
    xs: List<Long>,
    ys: List<Float>,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    minY: Float? = null,
    maxY: Float? = null,
    emptyText: String = "Not enough data yet",
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    if (xs.size < 2 || ys.size != xs.size) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val lo0 = minY ?: ys.min()
    val hi0 = maxY ?: ys.max()
    val pad = ((hi0 - lo0) * 0.1f).takeIf { it > 0f } ?: 1f
    val lo = if (minY != null) lo0 else lo0 - pad
    val hi = if (maxY != null) hi0 else hi0 + pad
    val x0 = xs.first()
    val xSpan = (xs.last() - x0).coerceAtLeast(1)

    Canvas(modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val h = size.height
        fun px(i: Int) = (xs[i] - x0).toFloat() / xSpan * w
        fun py(v: Float) = h - (v - lo) / (hi - lo) * h

        for (k in 0..3) {
            val y = h * k / 3f
            drawLine(grid, Offset(0f, y), Offset(w, y), strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
        }
        if (lo < 0f && hi > 0f) {
            drawLine(grid, Offset(0f, py(0f)), Offset(w, py(0f)), strokeWidth = 2f)
        }

        val line = Path()
        ys.forEachIndexed { i, v -> if (i == 0) line.moveTo(px(i), py(v)) else line.lineTo(px(i), py(v)) }
        val fill = Path().apply {
            addPath(line)
            lineTo(px(ys.lastIndex), h)
            lineTo(px(0), h)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.02f))))
        drawPath(line, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, radius = 4.dp.toPx(), center = Offset(px(ys.lastIndex), py(ys.last())))
    }
}

/** Vertical bars, one per item; used for session-based trend history. */
@Composable
fun BarChart(
    values: List<Float>,
    modifier: Modifier = Modifier,
    height: Dp = 160.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    emptyText: String = "Not enough data yet",
) {
    if (values.isEmpty()) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val hi = (values.maxOrNull() ?: 1f).coerceAtLeast(0.1f) * 1.1f
    Canvas(modifier.fillMaxWidth().height(height)) {
        val n = values.size
        val slot = size.width / n
        val barW = (slot * 0.6f).coerceAtMost(28.dp.toPx())
        values.forEachIndexed { i, v ->
            val cx = slot * i + slot / 2f
            val top = size.height - (v / hi) * size.height
            drawLine(track, Offset(cx, size.height), Offset(cx, 0f), strokeWidth = barW, cap = StrokeCap.Round)
            drawLine(color, Offset(cx, size.height), Offset(cx, top.coerceAtMost(size.height - 1f)),
                strokeWidth = barW, cap = StrokeCap.Round)
        }
    }
}
