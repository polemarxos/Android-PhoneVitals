package com.polemarxos.phonevitals.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.polemarxos.phonevitals.core.Analysis
import kotlin.math.max
import kotlin.math.min

data class Series(val name: String, val points: List<Pair<Long, Float>>, val color: Color)

/**
 * Line chart over time. Gaps in the data (logger off) break the line. Touch and drag to read values.
 */
@Composable
fun LineChart(
    series: List<Series>,
    from: Long,
    to: Long,
    format: (Float) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    yMin: Float? = null,
    yMax: Float? = null,
    xLabel: (Long) -> String = ::timeText,
    zeroLine: Boolean = false,
    /** Points further apart than this are not joined; null = the logger's gap rule. */
    joinGapMs: Long? = null,
) {
    val buckets = 240
    val shown = remember(series, from, to) { series.map { it.copy(points = Analysis.downsample(it.points, from, to, buckets)) } }
    val gap = joinGapMs ?: max(Analysis.MAX_GAP_MS, ((to - from) / buckets * 2.5).toLong())
    val measurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    var touchX by remember { mutableStateOf<Float?>(null) }

    val all = shown.flatMap { s -> s.points.map { it.second } }
    if (all.isEmpty() || to <= from) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text("No data yet for this time", style = MaterialTheme.typography.bodySmall, color = labelColor)
        }
        return
    }
    var lo = all.min(); var hi = all.max()
    if (yMin != null) lo = min(lo, yMin)
    if (yMax != null) hi = max(hi, yMax)
    if (zeroLine) { lo = min(lo, 0f); hi = max(hi, 0f) }
    if (hi - lo < 1e-3f) { hi += 1f; lo -= 1f }
    val pad = (hi - lo) * 0.08f
    if (yMin == null || lo < yMin) lo -= pad
    if (yMax == null || hi > yMax) hi += pad

    val textStyle = TextStyle(color = labelColor, fontSize = 10.sp)

    Column(modifier.fillMaxWidth()) {
        if (series.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                series.forEach { Text("● " + it.name, color = it.color, style = MaterialTheme.typography.labelSmall) }
            }
        }
        Canvas(
            // Only sideways drags (and a finger held still) read values; up/down swipes scroll the page.
            Modifier.fillMaxWidth().height(height)
                .pointerInput(from, to) {
                    detectTapGestures(onPress = { o -> touchX = o.x; tryAwaitRelease(); touchX = null })
                }
                .pointerInput(from, to) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> touchX = o.x },
                        onDragEnd = { touchX = null },
                        onDragCancel = { touchX = null },
                    ) { c, _ -> touchX = c.position.x; c.consume() }
                }
        ) {
            val left = 40.dp.toPx(); val bottom = 16.dp.toPx(); val top = 4.dp.toPx()
            val w = size.width - left; val h = size.height - bottom - top
            fun x(t: Long) = left + (t - from).toFloat() / (to - from) * w
            fun y(v: Float) = top + (1 - (v - lo) / (hi - lo)) * h

            for (k in 0..3) {
                val v = lo + (hi - lo) * k / 3
                val yy = y(v)
                drawLine(gridColor, Offset(left, yy), Offset(size.width, yy), 1f)
                val tl = measurer.measure(format(v), textStyle)
                drawText(tl, topLeft = Offset(left - tl.size.width - 4.dp.toPx(), (yy - tl.size.height / 2).coerceIn(0f, size.height - bottom - tl.size.height)))
            }
            if (zeroLine && lo < 0 && hi > 0) drawLine(labelColor.copy(alpha = 0.6f), Offset(left, y(0f)), Offset(size.width, y(0f)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            for (k in 0..2) {
                val t = from + (to - from) * k / 2
                val tl = measurer.measure(xLabel(t), textStyle)
                val xx = (x(t) - tl.size.width / 2).coerceIn(left, size.width - tl.size.width)
                drawText(tl, topLeft = Offset(xx, size.height - bottom + 2.dp.toPx()))
            }
            for (s in shown) {
                val path = Path()
                var prevT: Long? = null
                var single: Offset? = null
                for ((t, v) in s.points) {
                    val p = Offset(x(t), y(v))
                    if (prevT == null || t - prevT > gap) {
                        single?.let { drawCircle(s.color, 2.dp.toPx(), it) }
                        path.moveTo(p.x, p.y); single = p
                    } else { path.lineTo(p.x, p.y); single = null }
                    prevT = t
                }
                single?.let { drawCircle(s.color, 2.dp.toPx(), it) }
                drawPath(path, s.color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            touchX?.let { tx ->
                val xx = tx.coerceIn(left, size.width)
                val t = from + ((xx - left) / w * (to - from)).toLong()
                drawLine(labelColor, Offset(xx, top), Offset(xx, top + h), 1f)
                val parts = shown.mapNotNull { s ->
                    val near = s.points.minByOrNull { kotlin.math.abs(it.first - t) } ?: return@mapNotNull null
                    if (kotlin.math.abs(near.first - t) > gap) return@mapNotNull null
                    drawCircle(s.color, 4.dp.toPx(), Offset(x(near.first), y(near.second)))
                    format(near.second)
                }
                val label = measurer.measure(xLabel(t) + "  " + parts.joinToString("  "), TextStyle(color = Color.White, fontSize = 11.sp))
                val bx = (xx - label.size.width / 2).coerceIn(left, max(left, size.width - label.size.width - 8.dp.toPx()))
                drawRoundRect(Color(0xE0141A2B), Offset(bx - 4.dp.toPx(), top), androidx.compose.ui.geometry.Size(label.size.width + 8.dp.toPx(), label.size.height + 4.dp.toPx()),
                    androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                drawText(label, topLeft = Offset(bx, top + 2.dp.toPx()))
            }
        }
    }
}

/** A thin bar (0..1) used in lists. */
@Composable
fun MiniBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.fillMaxWidth().height(6.dp)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        drawRoundRect(color, size = androidx.compose.ui.geometry.Size(size.width * fraction.coerceIn(0f, 1f), size.height), cornerRadius = r)
    }
}

/** Simple bar chart: one bar per label. */
@Composable
fun BarChart(bars: List<Pair<String, Float>>, color: Color, height: Dp = 140.dp, format: (Float) -> String) {
    val measurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val max = (bars.maxOfOrNull { it.second } ?: 0f).coerceAtLeast(0.1f)
    val style = TextStyle(color = labelColor, fontSize = 10.sp)
    Canvas(Modifier.fillMaxWidth().height(height)) {
        if (bars.isEmpty()) return@Canvas
        val bottom = 16.dp.toPx(); val top = 14.dp.toPx()
        val h = size.height - bottom - top
        val slot = size.width / bars.size
        val bw = (slot * 0.6f).coerceAtMost(28.dp.toPx())
        val every = if (bars.size > 10) 5 else 1
        bars.forEachIndexed { i, (label, v) ->
            val x = i * slot + (slot - bw) / 2
            val bh = h * (v / max)
            if (v > 0) drawRoundRect(color, Offset(x, top + h - bh), androidx.compose.ui.geometry.Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
            if (i % every == 0 || i == bars.lastIndex) {
                val tl = measurer.measure(label, style)
                drawText(tl, topLeft = Offset((i * slot + slot / 2 - tl.size.width / 2).coerceIn(0f, size.width - tl.size.width), size.height - bottom + 2.dp.toPx()))
            }
        }
        val best = bars.withIndex().maxBy { it.value.second }
        if (best.value.second > 0) {
            val tl = measurer.measure(format(best.value.second), style)
            val x = (best.index * slot + slot / 2 - tl.size.width / 2).coerceIn(0f, size.width - tl.size.width)
            drawText(tl, topLeft = Offset(x, (top + h - h * (best.value.second / max) - tl.size.height).coerceAtLeast(0f)))
        }
    }
}
