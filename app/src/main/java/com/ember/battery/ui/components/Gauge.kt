package com.ember.battery.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ember.battery.data.AodCatalog

/** Battery gauge in solid, dashed or dotted strokes, drawn as a 270° arc or a full ring. */
@Composable
fun BatteryGauge(
    level: Int,
    style: AodCatalog.GaugeStyle,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val progress by animateFloatAsState(level.coerceIn(0, 100) / 100f, tween(700), label = "gauge")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokePx = this.size.minDimension * (if (style.large) 0.09f else 0.055f)
            val (start, sweep) = when (style.shape) {
                AodCatalog.Shape.ARC -> 135f to 270f
                AodCatalog.Shape.RING -> -90f to 360f
            }
            drawGaugeArc(start, sweep, trackColor, strokePx, style.stroke)
            if (progress > 0f) drawGaugeArc(start, sweep * progress, color, strokePx, style.stroke)
        }
        content()
    }
}

private fun DrawScope.drawGaugeArc(
    start: Float,
    sweep: Float,
    color: Color,
    strokePx: Float,
    stroke: AodCatalog.Stroke,
) {
    val inset = strokePx / 2f
    val arcSize = Size(size.width - strokePx, size.height - strokePx)
    val effect = when (stroke) {
        AodCatalog.Stroke.SOLID -> null
        AodCatalog.Stroke.DASHED -> PathEffect.dashPathEffect(floatArrayOf(strokePx * 0.9f, strokePx * 0.6f))
        AodCatalog.Stroke.DOTTED -> PathEffect.dashPathEffect(floatArrayOf(0.1f, strokePx * 1.6f))
    }
    val cap = when (stroke) {
        AodCatalog.Stroke.DASHED -> StrokeCap.Butt
        else -> StrokeCap.Round
    }
    drawArc(
        color = color,
        startAngle = start,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = strokePx, cap = cap, pathEffect = effect),
    )
}
