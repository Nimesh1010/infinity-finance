package com.infinitydesigners.mode.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.infinitydesigners.mode.engine.ModeType
import com.infinitydesigners.mode.ui.theme.P
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class RadarSeries(val values: List<Float>, val color: Color, val label: String, val dashed: Boolean = false)

/** Radar chart, values 0..100. */
@Composable
fun RadarChart(labels: List<String>, series: List<RadarSeries>, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val grid = P.c.border
    val textColor = P.c.text2
    val anim = remember { Animatable(0f) }
    LaunchedEffect(series) { anim.snapTo(0f); anim.animateTo(1f, tween(900)) }
    val desc = series.joinToString("; ") { s -> s.label + ": " + labels.zip(s.values).joinToString { "${it.first} ${it.second.toInt()}" } }
    Canvas(modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "Radar chart. $desc" }) {
        val n = labels.size
        if (n < 3) return@Canvas
        val c = Offset(size.width / 2, size.height / 2)
        val r = min(size.width, size.height) / 2 * 0.68f
        fun pt(i: Int, f: Float): Offset {
            val a = -PI / 2 + 2 * PI * i / n
            return Offset(c.x + (r * f * cos(a)).toFloat(), c.y + (r * f * sin(a)).toFloat())
        }
        for (ring in 1..4) {
            val p = Path()
            for (i in 0 until n) { val o = pt(i, ring / 4f); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
            p.close()
            drawPath(p, grid, style = Stroke(1.dp.toPx()))
        }
        for (i in 0 until n) drawLine(grid, c, pt(i, 1f), 1.dp.toPx())
        for (s in series) {
            val p = Path()
            for (i in 0 until n) {
                val o = pt(i, (s.values.getOrElse(i) { 0f } / 100f).coerceIn(0.02f, 1f) * anim.value)
                if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
            }
            p.close()
            if (!s.dashed) drawPath(p, s.color.copy(alpha = 0.18f), style = Fill)
            drawPath(
                p, s.color,
                style = Stroke(2.dp.toPx(), join = StrokeJoin.Round, pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null),
            )
        }
        val style = TextStyle(color = textColor, fontSize = 10.sp)
        for (i in 0 until n) {
            val layout = measurer.measure(labels[i], style)
            val o = pt(i, 1.2f)
            drawText(layout, topLeft = Offset(o.x - layout.size.width / 2f, o.y - layout.size.height / 2f))
        }
    }
}

/** Line chart for 1..5 ratings (or any range) across days; null = no data that day. */
@Composable
fun LineChart(values: List<Float?>, min: Float, max: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 140.dp, labels: List<String> = emptyList()) {
    val grid = P.c.border
    val measurer = rememberTextMeasurer()
    val textColor = P.c.text2
    val anim = remember { Animatable(0f) }
    LaunchedEffect(values) { anim.snapTo(0f); anim.animateTo(1f, tween(800)) }
    val known = values.filterNotNull()
    val desc = if (known.isEmpty()) "No data" else "Average ${"%.1f".format(known.average())}"
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = "Trend chart. $desc" }) {
        val bottomPad = if (labels.isNotEmpty()) 18.dp.toPx() else 4.dp.toPx()
        val h = size.height - bottomPad
        for (k in 0..2) {
            val y = h * k / 2f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
        if (values.isEmpty()) return@Canvas
        val step = if (values.size > 1) size.width / (values.size - 1) else size.width
        fun y(v: Float) = h - (v - min) / (max - min) * h * anim.value
        val path = Path()
        var started = false
        values.forEachIndexed { i, v ->
            if (v == null) return@forEachIndexed
            val x = i * step
            if (!started) { path.moveTo(x, y(v)); started = true } else path.lineTo(x, y(v))
        }
        drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        values.forEachIndexed { i, v -> if (v != null) drawCircle(color, 3.dp.toPx(), Offset(i * step, y(v))) }
        if (labels.isNotEmpty()) {
            val style = TextStyle(color = textColor, fontSize = 9.sp)
            val every = (labels.size / 6).coerceAtLeast(1)
            labels.forEachIndexed { i, l ->
                if (i % every != 0 && i != labels.lastIndex) return@forEachIndexed
                val layout = measurer.measure(l, style)
                val x = (i * step - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
                drawText(layout, topLeft = Offset(x, size.height - layout.size.height))
            }
        }
    }
}

@Composable
fun BarChart(values: List<Float>, max: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 110.dp, highlightLast: Boolean = true) {
    val track = P.c.border.copy(alpha = 0.5f)
    val anim = remember { Animatable(0f) }
    LaunchedEffect(values) { anim.snapTo(0f); anim.animateTo(1f, tween(700)) }
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = "Bar chart of ${values.size} days" }) {
        if (values.isEmpty()) return@Canvas
        val gap = 4.dp.toPx()
        val w = (size.width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { i, v ->
            val x = i * (w + gap)
            drawRoundRect(track, Offset(x, 0f), Size(w, size.height), androidx.compose.ui.geometry.CornerRadius(w / 3))
            val bh = (v / max.coerceAtLeast(0.0001f)).coerceIn(0f, 1f) * size.height * anim.value
            val c = if (highlightLast && i == values.lastIndex) color else color.copy(alpha = 0.7f)
            if (bh > 0) drawRoundRect(c, Offset(x, size.height - bh), Size(w, bh), androidx.compose.ui.geometry.CornerRadius(w / 3))
        }
    }
}

@Composable
fun Legend(items: List<Pair<String, Color>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        for ((l, c) in items) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Canvas(Modifier.size(10.dp)) { drawCircle(c) }
            Spacer(Modifier.width(6.dp))
            Text(l, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
        }
    }
}

/** Minimal geometric symbol for each mode. mode == null draws the Hybrid symbol. */
@Composable
fun ModeSymbol(mode: ModeType?, color: Color, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size).semantics { contentDescription = "${mode?.title ?: "Hybrid"} symbol" }) {
        drawModeSymbol(mode, color)
    }
}

fun DrawScope.drawModeSymbol(mode: ModeType?, color: Color) {
    val s = size.minDimension
    val c = Offset(size.width / 2, size.height / 2)
    val sw = s * 0.06f
    val st = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val r = s * 0.36f
    fun p(x: Float, y: Float) = Offset(c.x + x * r, c.y + y * r)
    when (mode) {
        ModeType.MONK -> drawArc(color, -70f, 320f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = st)
        ModeType.BEAST -> {
            val path = Path().apply { moveTo(p(-0.9f, 0.6f).x, p(-0.9f, 0.6f).y); lineTo(p(0f, -0.4f).x, p(0f, -0.4f).y); lineTo(p(0.9f, 0.6f).x, p(0.9f, 0.6f).y) }
            drawPath(path, color, style = st)
            val path2 = Path().apply { moveTo(p(-0.55f, 0.95f).x, p(-0.55f, 0.95f).y); lineTo(p(0f, 0.35f).x, p(0f, 0.35f).y); lineTo(p(0.55f, 0.95f).x, p(0.55f, 0.95f).y) }
            drawPath(path2, color.copy(alpha = 0.6f), style = st)
        }
        ModeType.SIGMA -> {
            val path = Path().apply {
                moveTo(p(0.7f, -0.8f).x, p(0.7f, -0.8f).y); lineTo(p(-0.7f, -0.8f).x, p(-0.7f, -0.8f).y)
                lineTo(p(0.15f, 0f).x, p(0.15f, 0f).y); lineTo(p(-0.7f, 0.8f).x, p(-0.7f, 0.8f).y); lineTo(p(0.7f, 0.8f).x, p(0.7f, 0.8f).y)
            }
            drawPath(path, color, style = st)
        }
        ModeType.ALPHA -> {
            val path = Path().apply { moveTo(p(-0.8f, 0.85f).x, p(-0.8f, 0.85f).y); lineTo(p(0f, -0.85f).x, p(0f, -0.85f).y); lineTo(p(0.8f, 0.85f).x, p(0.8f, 0.85f).y) }
            drawPath(path, color, style = st)
            drawLine(color, p(-0.42f, 0.25f), p(0.42f, 0.25f), sw, StrokeCap.Round)
        }
        ModeType.STOIC -> {
            drawLine(color, p(-0.8f, -0.8f), p(0.8f, -0.8f), sw, StrokeCap.Round)
            drawLine(color, p(-0.8f, 0.8f), p(0.8f, 0.8f), sw, StrokeCap.Round)
            for (x in listOf(-0.45f, 0f, 0.45f)) drawLine(color, p(x, -0.55f), p(x, 0.55f), sw, StrokeCap.Round)
        }
        ModeType.FLOW -> {
            for (k in 0..1) {
                val dy = if (k == 0) -0.25f else 0.3f
                val path = Path()
                for (i in 0..40) {
                    val t = i / 40f
                    val x = -0.9f + 1.8f * t
                    val y = dy + 0.22f * sin(t * 2 * PI.toFloat() * 1.5f)
                    if (i == 0) path.moveTo(p(x, y).x, p(x, y).y) else path.lineTo(p(x, y).x, p(x, y).y)
                }
                drawPath(path, if (k == 0) color else color.copy(alpha = 0.55f), style = st)
            }
        }
        ModeType.STRATEGIST -> {
            val path = Path().apply { moveTo(p(0f, -0.9f).x, p(0f, -0.9f).y); lineTo(p(0.9f, 0f).x, p(0.9f, 0f).y); lineTo(p(0f, 0.9f).x, p(0f, 0.9f).y); lineTo(p(-0.9f, 0f).x, p(-0.9f, 0f).y); close() }
            drawPath(path, color, style = st)
            drawCircle(color, sw * 1.2f, c)
        }
        ModeType.GHOST -> {
            drawCircle(color, r, c, style = Stroke(sw, pathEffect = PathEffect.dashPathEffect(floatArrayOf(sw * 1.5f, sw * 2.2f))))
            drawCircle(color.copy(alpha = 0.5f), r * 0.45f, c, style = st)
        }
        ModeType.WARRIOR -> {
            val path = Path().apply {
                moveTo(p(0f, -0.9f).x, p(0f, -0.9f).y); lineTo(p(0.8f, -0.55f).x, p(0.8f, -0.55f).y)
                quadraticBezierTo(p(0.75f, 0.5f).x, p(0.75f, 0.5f).y, p(0f, 0.95f).x, p(0f, 0.95f).y)
                quadraticBezierTo(p(-0.75f, 0.5f).x, p(-0.75f, 0.5f).y, p(-0.8f, -0.55f).x, p(-0.8f, -0.55f).y); close()
            }
            drawPath(path, color, style = st)
            drawLine(color, p(0f, -0.45f), p(0f, 0.5f), sw, StrokeCap.Round)
        }
        ModeType.RECOVERY -> {
            drawArc(color, 50f, 260f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = st)
            drawArc(color, 70f, 220f, false, Offset(c.x - r * 0.45f, c.y - r * 0.75f), Size(1.5f * r, 1.5f * r), style = Stroke(sw * 0.7f, cap = StrokeCap.Round))
        }
        null -> {
            drawCircle(color, r * 0.7f, p(-0.3f, 0f), style = st)
            drawCircle(color.copy(alpha = 0.6f), r * 0.7f, p(0.3f, 0f), style = st)
        }
    }
}
