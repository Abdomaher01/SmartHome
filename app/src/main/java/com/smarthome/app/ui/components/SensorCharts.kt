package com.smarthome.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.smarthome.app.ui.theme.StatusWarning
import kotlin.math.roundToInt

/**
 * Interactive futuristic Compose Canvas line chart synchronized with the
 * authoritative live value from the centralized repository.
 */
@Composable
fun InteractiveSensorChart(
    title: String,
    values: List<Pair<Long, Double>>,
    unitSuffix: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    liveValue: Double? = values.lastOrNull()?.second,
    threshold: Double? = null,
    errorMessage: String? = null
) {
    var selectedIndex by remember(values.size) { mutableStateOf<Int?>(null) }
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            val inspected = selectedIndex?.let { values.getOrNull(it) }
            val readout = when {
                inspected != null -> "${inspected.second.roundToInt()}$unitSuffix • ${formatClockTime(inspected.first)}"
                liveValue != null -> "Latest ${liveValue.roundToInt()}$unitSuffix"
                else -> "No data"
            }
            Text(
                text = readout,
                style = MaterialTheme.typography.labelLarge,
                color = if (liveValue != null || inspected != null) accentColor else secondaryText
            )
        }
        Spacer(Modifier.height(10.dp))

        if (errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            return
        }

        if (values.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Waiting for live ESP32 samples…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = secondaryText
                )
            }
            return
        }

        val allVals = values.map { it.second } + listOfNotNull(threshold)
        val rawMin = allVals.minOrNull() ?: 0.0
        val rawMax = allVals.maxOrNull() ?: 1.0
        val minVal = rawMin - 2.0
        val maxVal = rawMax + 2.0
        val range = (maxVal - minVal).coerceAtLeast(1.0)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .pointerInput(values) {
                    detectTapGestures { offset ->
                        val step = size.width.toFloat() / (values.size - 1).coerceAtLeast(1)
                        selectedIndex = (offset.x / step).roundToInt().coerceIn(0, values.lastIndex)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val padY = 12.dp.toPx()
            val chartH = h - padY * 2

            fun yFor(v: Double): Float {
                val frac = ((v - minVal) / range).toFloat().coerceIn(0f, 1f)
                return padY + chartH * (1f - frac)
            }

            val gridColor = Color.White.copy(alpha = 0.08f)
            repeat(4) { i ->
                val y = padY + chartH * (i / 3f)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }

            if (threshold != null) {
                val ty = yFor(threshold)
                drawLine(
                    color = StatusWarning.copy(alpha = 0.85f),
                    start = Offset(0f, ty),
                    end = Offset(w, ty),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                )
            }

            val stepX = w / (values.size - 1).coerceAtLeast(1)
            val points = values.mapIndexed { idx, (_, v) ->
                Offset(idx * stepX, yFor(v))
            }

            val linePath = Path().apply {
                points.forEachIndexed { idx, pt ->
                    if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(points.last().x, h)
                lineTo(points.first().x, h)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accentColor.copy(alpha = 0.30f), accentColor.copy(alpha = 0.0f))
                )
            )
            drawPath(
                path = linePath,
                color = accentColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            val activeIdx = selectedIndex ?: points.lastIndex
            val activePt = points[activeIdx]
            drawCircle(accentColor.copy(alpha = 0.28f), radius = 10.dp.toPx(), center = activePt)
            drawCircle(accentColor, radius = 4.5.dp.toPx(), center = activePt)
            drawCircle(Color.White, radius = 2.dp.toPx(), center = activePt)
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Min ${values.minOf { it.second }.roundToInt()}$unitSuffix",
                style = MaterialTheme.typography.labelSmall,
                color = secondaryText
            )
            Text(
                "${formatClockTime(values.first().first)} – ${formatClockTime(values.last().first)}",
                style = MaterialTheme.typography.labelSmall,
                color = secondaryText
            )
            Text(
                "Max ${values.maxOf { it.second }.roundToInt()}$unitSuffix",
                style = MaterialTheme.typography.labelSmall,
                color = secondaryText
            )
        }
    }
}
