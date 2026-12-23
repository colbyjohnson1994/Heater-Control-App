package com.colby.garageheater.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Draw a small axis label via the native canvas paint.
 * (Compose's drawText in this version requires a TextMeasurer, which is
 * heavyweight for chart labels; native Canvas.drawText is simple and stable.)
 */
private fun DrawScope.drawLabel(
    text: String,
    x: Float,
    yTop: Float,
    color: Color,
    fontSizeSp: Float
) {
    val px = fontSizeSp * density // DrawScope extends Density, so `density` is the Float scale
    val paint = Paint()
    paint.color = AndroidColor.argb(
        (color.alpha * 255f).toInt().coerceIn(0, 255),
        (color.red * 255f).toInt().coerceIn(0, 255),
        (color.green * 255f).toInt().coerceIn(0, 255),
        (color.blue * 255f).toInt().coerceIn(0, 255)
    )
    paint.textSize = px
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawText(text, x, yTop + px * 0.8f, paint)
    }
}

/** One plotted series. Null values create gaps in the line. */
data class ChartSeries(
    val name: String,
    val values: List<Float?>,
    val color: Color,
    val filled: Boolean = false
)

/**
 * Animated line chart drawn on a Canvas: gridlines, axis labels, gradient fill,
 * and a left-to-right reveal animation whenever the data changes.
 */
@Composable
fun LineChart(
    series: List<ChartSeries>,
    timeLabels: List<String?>,
    modifier: Modifier = Modifier,
    heightDp: Float = 220f,
    pointGlyphs: List<String?> = emptyList()
) {
    // Data signature: when it changes, replay the reveal animation.
    val sig = series.joinToString("|") { s ->
        "${s.name}:${s.values.size}:${s.values.hashCode()}"
    }

    var reveal by remember(sig) { mutableStateOf(0f) }
    LaunchedEffect(sig) {
        var p = 0f
        while (p < 1f) {
            p += 0.035f
            reveal = if (p > 1f) 1f else p
            delay(16)
        }
    }

    // Touch scrubbing: press or drag marks the nearest sample; the marker and
    // its readout stay pinned until the next touch.
    val pointCount = series.firstOrNull()?.values?.size ?: 0
    var selectedIdx by remember { mutableStateOf<Int?>(null) }

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    // Compute vertical range across all series
    var minV = Float.MAX_VALUE
    var maxV = -Float.MAX_VALUE
    for (s in series) for (v in s.values) {
        if (v != null) {
            if (v < minV) minV = v
            if (v > maxV) maxV = v
        }
    }
    if (minV == Float.MAX_VALUE) { minV = 0f; maxV = 1f }
    val pad = (maxV - minV) * 0.08f + 1f
    minV -= pad
    maxV += pad

    val leftPadDp = 34f
    val bottomPadDp = 20f
    val topPadDp = 10f
    val rightPadDp = 8f

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .pointerInput(pointCount) {
                val left = leftPadDp.dp.toPx()
                val plotW = size.width - rightPadDp.dp.toPx() - left
                val lastIndex = (pointCount - 1).coerceAtLeast(0)
                fun indexAt(x: Float): Int =
                    ((x - left) / plotW * lastIndex).toInt().coerceIn(0, lastIndex)
                // Restart the event scope after every release: a scope that
                // has ended never receives the next touch, which left the
                // pinned marker frozen after the first tap.
                while (true) {
                    awaitPointerEventScope {
                        var tracking = false
                        var idx = 0
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val pressed = event.changes.firstOrNull { it.pressed }
                            if (pressed == null) {
                                if (tracking) break
                            } else {
                                val next = indexAt(pressed.position.x)
                                if (!tracking || next != idx) {
                                    tracking = true
                                    idx = next
                                    selectedIdx = idx
                                }
                            }
                        }
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val left = leftPadDp.dp.toPx()
        val right = w - rightPadDp.dp.toPx()
        val top = topPadDp.dp.toPx()
        val bottom = h - bottomPadDp.dp.toPx()
        val plotW = right - left
        val plotH = bottom - top

        // Horizontal gridlines + temperature labels (5 lines)
        val gridLines = 4
        for (i in 0..gridLines) {
            val frac = i.toFloat() / gridLines
            val y = bottom - frac * plotH
            drawLine(
                start = androidx.compose.ui.geometry.Offset(left, y),
                end = androidx.compose.ui.geometry.Offset(right, y),
                color = gridColor,
                strokeWidth = 1f
            )
            val value = minV + frac * (maxV - minV)
            drawLabel(String.format("%.0f°", value), 2f, y - 6f, labelColor, 10f)
        }

        // Time labels: first / middle / last
        val n = series.firstOrNull()?.values?.size ?: 0
        if (n > 0 && timeLabels.size >= n) {
            val idxs = listOf(0, n / 2, n - 1).filter { it < n }
            for (idx in idxs) {
                val label = timeLabels.getOrNull(idx) ?: continue
                val x = left + (idx.toFloat() / (n - 1).coerceAtLeast(1)) * plotW
                drawLabel(label, x - 16f, bottom + 4f, labelColor, 10f)
            }
        }

        // Clip to the reveal fraction so the line "draws itself"
        val clipRight = left + plotW * reveal
        clipRect(right = clipRight) {
            for (s in series) {
                val path = Path()
                var started = false
                var firstX = left
                var lastX = left
                var firstY = bottom
                var lastY = bottom
                val count = s.values.size
                for (i in 0 until count) {
                    val v = s.values[i]
                    val x = left + (if (count > 1) i.toFloat() / (count - 1) else 0f) * plotW
                    if (v == null) {
                        started = false
                        continue
                    }
                    val y = bottom - ((v - minV) / (maxV - minV)) * plotH
                    if (!started) {
                        path.moveTo(x, y)
                        started = true
                        firstX = x; firstY = y
                    } else {
                        path.lineTo(x, y)
                    }
                    lastX = x; lastY = y
                }
                if (s.filled && started) {
                    val fillPath = Path().apply {
                        addPath(path)
                        lineTo(lastX, bottom)
                        lineTo(firstX, bottom)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            0f to s.color.copy(alpha = 0.35f),
                            1f to s.color.copy(alpha = 0.02f),
                            startY = top,
                            endY = bottom
                        )
                    )
                }
                drawPath(
                    path = path,
                    color = s.color,
                    style = Stroke(width = 2.5f)
                )
            }
        }

        // Optional glyphs pinned above each sample point (e.g. the forecast
        // chart's per-hour weather emoji), drawn outside the reveal clip so
        // they show immediately.
        for (i in 0 until minOf(pointGlyphs.size, n)) {
            val g = pointGlyphs.getOrNull(i) ?: continue
            val v = series.mapNotNull { it.values.getOrNull(i) }.firstOrNull() ?: continue
            val x = left + (if (n > 1) i.toFloat() / (n - 1) else 0f) * plotW
            val y = bottom - ((v - minV) / (maxV - minV)) * plotH
            drawLabel(g, x - 14f, y - 26f, labelColor, 12f)
        }

        // Touch marker: pinned vertical guide, per-series dots and readouts.
        val sel = selectedIdx
        if (sel != null && pointCount > 0) {
            val idx = sel.coerceIn(0, pointCount - 1)
            val mx = left + (idx.toFloat() / (pointCount - 1).coerceAtLeast(1)) * plotW
            drawLine(color = labelColor, start = Offset(mx, top), end = Offset(mx, bottom), strokeWidth = 1.5f)
            var labelY = top + 4f
            val step = 12f * density
            for (s in series) {
                val v = s.values.getOrNull(idx)
                if (v != null) {
                    val vy = bottom - ((v - minV) / (maxV - minV)) * plotH
                    drawCircle(color = s.color, radius = 4f * density, center = Offset(mx, vy))
                    val tx = if (mx > w * 0.6f) mx - 110f else mx + 12f
                    drawLabel("${s.name}: ${String.format("%.1f°", v)}", tx, labelY, s.color, 10f)
                    labelY += step
                }
            }
            val t = timeLabels.getOrNull(idx)
            if (t != null) {
                drawLabel(t, (mx - 20f).coerceAtLeast(0f), bottom + 3f, labelColor, 9f)
            }
        }
    }
}

/**
 * Animated bar chart (e.g. seconds-on per hour of day).
 */
@Composable
fun BarChart(
    values: List<Int>,
    labelFormatter: (Int) -> String,
    modifier: Modifier = Modifier,
    heightDp: Float = 160f,
    barColor: Color = MaterialTheme.colorScheme.primary,
    valueFormatter: (Int) -> String = { it.toString() }
) {
    val sig = values.hashCode()
    var reveal by remember(sig) { mutableStateOf(0f) }
    LaunchedEffect(sig) {
        var p = 0f
        while (p < 1f) {
            p += 0.04f
            reveal = if (p > 1f) 1f else p
            delay(16)
        }
    }

    // Touch scrubbing: same press/drag pinning as LineChart.
    val barCount = values.size
    var selectedIdx by remember { mutableStateOf<Int?>(null) }

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    val maxV = (values.maxOrNull() ?: 1).coerceAtLeast(1)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .pointerInput(barCount) {
                val slot = size.width / barCount.coerceAtLeast(1)
                // Restart the event scope after every release so later taps
                // can move the marker again.
                while (true) {
                    awaitPointerEventScope {
                        var tracking = false
                        var idx = 0
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val pressed = event.changes.firstOrNull { it.pressed }
                            if (pressed == null) {
                                if (tracking) break
                            } else {
                                val next = (pressed.position.x / slot).toInt().coerceIn(0, barCount - 1)
                                if (!tracking || next != idx) {
                                    tracking = true
                                    idx = next
                                    selectedIdx = idx
                                }
                            }
                        }
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val top = 8f.dp.toPx()
        val bottom = h - 18f.dp.toPx()
        val plotH = bottom - top
        val n = values.size
        if (n == 0) return@Canvas
        val slot = w / n
        val barW = slot * 0.62f

        // baseline
        drawLine(
            start = androidx.compose.ui.geometry.Offset(0f, bottom),
            end = androidx.compose.ui.geometry.Offset(w, bottom),
            color = gridColor,
            strokeWidth = 1f
        )

        for (i in 0 until n) {
            val v = values[i]
            val frac = v.toFloat() / maxV
            val x = i * slot + (slot - barW) / 2
            val barH = plotH * frac * reveal
            if (barH > 0.5f) {
                drawRoundRect(
                    color = barColor,
                    topLeft = androidx.compose.ui.geometry.Offset(x, bottom - barH),
                    size = androidx.compose.ui.geometry.Size(barW, barH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f)
                )
            }
            // Label every 3rd bar to avoid clutter (formatter receives the index)
            if (i % 3 == 0) {
                drawLabel(labelFormatter(i), x - 4f, bottom + 3f, labelColor, 9f)
            }
        }

        // Touch marker: dot on the selected bar plus its value readout.
        val sel = selectedIdx
        if (sel != null && barCount > 0) {
            val i = sel.coerceIn(0, barCount - 1)
            val v = values[i]
            val cx = i * slot + slot / 2f
            val barH = plotH * v.toFloat() / maxV * reveal
            val yv = bottom - barH
            drawCircle(color = barColor, radius = 4f * density, center = Offset(cx, yv))
            drawLabel(valueFormatter(v), cx - 20f, yv - 14f * density, labelColor, 9f)
        }
    }
}