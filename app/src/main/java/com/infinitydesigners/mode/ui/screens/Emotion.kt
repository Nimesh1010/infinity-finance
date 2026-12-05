package com.infinitydesigners.mode.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.infinitydesigners.mode.data.Clock
import com.infinitydesigners.mode.data.EmotionEntryEntity
import com.infinitydesigners.mode.engine.*
import com.infinitydesigners.mode.ui.LocalNav
import com.infinitydesigners.mode.ui.LocalRepo
import com.infinitydesigners.mode.ui.components.*
import com.infinitydesigners.mode.ui.theme.P
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** An arc on the wheel: angles in degrees (0 = top, clockwise), radii as fractions of the wheel radius. */
private data class Arc(val name: String, val start: Float, val sweep: Float, val r0: Float, val r1: Float, val color: Color, val alpha: Float)

private fun buildArcs(focus: PrimaryEmotion?): List<Arc> {
    if (focus == null) {
        val n = Emotions.wheel.size
        val sweep = 360f / n
        return Emotions.wheel.mapIndexed { i, p -> Arc(p.name, i * sweep, sweep, 0.3f, 1f, Color(p.color), 0.78f) }
    }
    val c = Color(focus.color)
    val arcs = mutableListOf<Arc>()
    val secSweep = 360f / focus.secondary.size
    focus.secondary.forEachIndexed { i, s ->
        val start = i * secSweep
        arcs += Arc(s.name, start, secSweep, 0.3f, 0.63f, c, 0.62f)
        val kids = s.children
        val ks = secSweep / kids.size.coerceAtLeast(1)
        kids.forEachIndexed { k, t -> arcs += Arc(t.name, start + k * ks, ks, 0.63f, 1f, c, 0.36f) }
    }
    return arcs
}

private fun DrawScope.drawWheel(arcs: List<Arc>, selected: Set<String>, center: String, centerColor: Color, measurer: TextMeasurer, text: Color, bg: Color, gold: Color) {
    val r = size.minDimension / 2
    val c = Offset(size.width / 2, size.height / 2)
    for (a in arcs) {
        val sel = a.name in selected
        val path = Path().apply {
            val outer = androidx.compose.ui.geometry.Rect(c.x - r * a.r1, c.y - r * a.r1, c.x + r * a.r1, c.y + r * a.r1)
            val inner = androidx.compose.ui.geometry.Rect(c.x - r * a.r0, c.y - r * a.r0, c.x + r * a.r0, c.y + r * a.r0)
            arcTo(outer, a.start - 90f, a.sweep, true)
            arcTo(inner, a.start - 90f + a.sweep, -a.sweep, false)
            close()
        }
        drawPath(path, a.color.copy(alpha = if (sel) 1f else a.alpha))
        drawPath(path, bg, style = Stroke(2.dp.toPx()))
        if (sel) drawPath(path, gold, style = Stroke(2.5.dp.toPx()))
        val mid = (a.start + a.sweep / 2 - 90f) * PI / 180
        val rr = r * (a.r0 + a.r1) / 2
        val style = TextStyle(color = if (sel) Color(0xFF0B0E13) else text, fontSize = if (a.r0 >= 0.6f) 9.5.sp else 11.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, textAlign = TextAlign.Center)
        val maxW = (if (a.r0 >= 0.6f) r * 0.36f else r * 0.5f).toInt().coerceAtLeast(10)
        val layout = measurer.measure(a.name, style, constraints = androidx.compose.ui.unit.Constraints(maxWidth = maxW))
        drawText(layout, topLeft = Offset(c.x + (rr * cos(mid)).toFloat() - layout.size.width / 2f, c.y + (rr * sin(mid)).toFloat() - layout.size.height / 2f))
    }
    drawCircle(bg, r * 0.29f, c)
    drawCircle(centerColor.copy(alpha = if (center in selected) 1f else 0.25f), r * 0.27f, c)
    val cl = measurer.measure(center, TextStyle(color = if (center in selected) Color(0xFF0B0E13) else text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center), constraints = androidx.compose.ui.unit.Constraints(maxWidth = (r * 0.5f).toInt()))
    drawText(cl, topLeft = Offset(c.x - cl.size.width / 2f, c.y - cl.size.height / 2f))
}

@Composable
private fun Wheel(focus: PrimaryEmotion?, selected: Set<String>, onFocus: (PrimaryEmotion?) -> Unit, onToggle: (String) -> Unit) {
    val measurer = rememberTextMeasurer()
    val arcs = remember(focus) { buildArcs(focus) }
    val anim = remember { Animatable(1f) }
    LaunchedEffect(focus) { anim.snapTo(0.82f); anim.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
    val text = P.c.text
    val bg = P.c.bg
    val gold = P.c.accent
    val haptic = rememberHaptic()
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f)
            .graphicsLayer { scaleX = anim.value; scaleY = anim.value; alpha = 0.4f + 0.6f * ((anim.value - 0.82f) / 0.18f).coerceIn(0f, 1f) }
            .semantics { contentDescription = if (focus == null) "Emotion wheel. Tap an emotion to explore it." else "${focus.name} emotions. Tap to select." }
            .pointerInput(focus) {
                detectTapGestures { pos ->
                    val r = min(size.width, size.height) / 2f
                    val dx = pos.x - size.width / 2f
                    val dy = pos.y - size.height / 2f
                    val dist = sqrt(dx * dx + dy * dy) / r
                    if (dist > 1f) return@detectTapGestures
                    haptic()
                    if (dist < 0.3f) {
                        if (focus != null) onToggle(focus.name)
                        return@detectTapGestures
                    }
                    var deg = (atan2(dy, dx) * 180f / PI.toFloat()) + 90f
                    if (deg < 0) deg += 360f
                    val hit = arcs.firstOrNull { dist >= it.r0 && dist <= it.r1 && deg >= it.start && deg < it.start + it.sweep } ?: return@detectTapGestures
                    if (focus == null) onFocus(Emotions.wheel.first { it.name == hit.name }) else onToggle(hit.name)
                }
            },
    ) {
        drawWheel(arcs, selected, focus?.name ?: "How are\nyou feeling?", focus?.let { Color(it.color) } ?: gold, measurer, text, bg, gold)
    }
}

@Composable
fun EmotionWheelScreen(taskId: Long?) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var focus by remember { mutableStateOf<PrimaryEmotion?>(null) }
    var selected by remember { mutableStateOf(linkedMapOf<String, Int>()) }
    var step by remember { mutableIntStateOf(0) }
    var describe by remember { mutableStateOf("") }
    var happened by remember { mutableStateOf("") }
    var thoughts by remember { mutableStateOf("") }
    var contributors by remember { mutableStateOf(setOf<String>()) }
    var contribOther by remember { mutableStateOf("") }
    var needs by remember { mutableStateOf(setOf<String>()) }
    var needOther by remember { mutableStateOf("") }
    var actions by remember { mutableStateOf(setOf<String>()) }
    var actionOther by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }

    val primaries = selected.keys.mapNotNull { Emotions.primaryOf(it) }.distinct()
    val totalSteps = 6

    fun toggle(name: String) {
        selected = LinkedHashMap(selected).apply { if (containsKey(name)) remove(name) else put(name, 5) }
    }

    Screen(if (step == 0) "Emotion wheel" else "Reflect", { if (step > 0 && !saved) step-- else nav.pop() }) {
        if (saved) {
            block { SessionDone("Reflection saved", "Naming and understanding emotions is a skill. Every reflection makes it easier.", taskId) { nav.pop() } }
            val tools = primaries.flatMap { it.tools }.filter { it != RecAction.NONE }.distinct()
            if (tools.isNotEmpty()) {
                block { Label("Helpful next steps") }
                for (t in tools) block { SecondaryButton(Emotions.toolLabels[t] ?: "Open", Modifier.fillMaxWidth()) { nav.pop(); nav.openAction(t) } }
            }
            return@Screen
        }
        if (step == 0) {
            block {
                Text(
                    if (focus == null) "Tap the emotion closest to how you feel." else "Tap any words that fit — you can choose several, including from other emotions.",
                    style = MaterialTheme.typography.bodyMedium, color = P.c.text2,
                )
            }
            block { Wheel(focus, selected.keys, { focus = it }, ::toggle) }
            if (focus != null) block {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("All emotions", Modifier.weight(1f)) { focus = null }
                }
            }
            if (selected.isNotEmpty()) {
                block { Label("Selected · how intense?") }
                for ((name, v) in selected) block(key = "sel_$name") {
                    ModeCard(padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, style = MaterialTheme.typography.titleSmall, color = P.c.text, modifier = Modifier.weight(1f))
                            Text("$v / 10", style = MaterialTheme.typography.bodySmall, color = Color(Emotions.colorOf(name)))
                            TextButton(onClick = { toggle(name) }) { Text("Remove", color = P.c.text2) }
                        }
                        Slider(
                            value = v.toFloat(), onValueChange = { nv -> selected = LinkedHashMap(selected).apply { put(name, nv.toInt().coerceIn(1, 10)) } },
                            valueRange = 1f..10f, steps = 8,
                            colors = SliderDefaults.colors(thumbColor = Color(Emotions.colorOf(name)), activeTrackColor = Color(Emotions.colorOf(name)), inactiveTrackColor = P.c.border),
                        )
                    }
                }
            }
            block { PrimaryButton("Reflect on this", Modifier.fillMaxWidth(), enabled = selected.isNotEmpty()) { step = 1 } }
            return@Screen
        }

        block { LinearBar(step.toFloat() / totalSteps); Spacer(Modifier.height(4.dp)); Text("Step $step of $totalSteps", style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
        when (step) {
            1 -> {
                block { Text("What am I feeling?", style = MaterialTheme.typography.headlineSmall, color = P.c.text) }
                block {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((n, v) in selected) Pill("$n · $v", Color(Emotions.colorOf(n)))
                    }
                }
                block { ModeTextField(describe, { describe = it.take(1000) }, "Describe it in your own words (optional)", minLines = 3) }
            }
            2 -> {
                block { Text("What happened before I felt this?", style = MaterialTheme.typography.headlineSmall, color = P.c.text) }
                block { Text("Describe the situation as factually as you can — where, when, who.", style = MaterialTheme.typography.bodyMedium, color = P.c.text2) }
                block { ModeTextField(happened, { happened = it.take(1000) }, "What happened", minLines = 4) }
            }
            3 -> {
                block { Text("What thoughts came with it?", style = MaterialTheme.typography.headlineSmall, color = P.c.text) }
                block { Text("Write the thoughts as they appeared, even if they seem extreme.", style = MaterialTheme.typography.bodyMedium, color = P.c.text2) }
                block { ModeTextField(thoughts, { thoughts = it.take(1000) }, "My thoughts were…", minLines = 4) }
            }
            4 -> {
                block { Text("What might be contributing?", style = MaterialTheme.typography.headlineSmall, color = P.c.text) }
                block {
                    ModeCard(padding = 14.dp) {
                        Text("These are possibilities to consider, not conclusions. Emotions usually have several influences, and a feeling on its own doesn't prove any particular cause.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                }
                block {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in primaries.flatMap { it.contributors }.distinct() + listOf("Tiredness or hunger", "Something I'm not sure about yet")) {
                            SelectChip(c, c in contributors) { contributors = if (c in contributors) contributors - c else contributors + c }
                        }
                    }
                }
                block { ModeTextField(contribOther, { contribOther = it.take(500) }, "Anything else that might play a part?", minLines = 2) }
            }
            5 -> {
                block { Text("What do I need right now?", style = MaterialTheme.typography.headlineSmall, color = P.c.text) }
                block {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (n in Emotions.needs) SelectChip(n, n in needs) { needs = if (n in needs) needs - n else needs + n }
                    }
                }
                block { ModeTextField(needOther, { needOther = it.take(500) }, "In my own words…", minLines = 2) }
            }
            6 -> {
                block { Text("What constructive action can I take?", style = MaterialTheme.typography.headlineSmall, color = P.c.text) }
                block { Text("Choose something small and kind to yourself and others. Feelings are welcome; actions are a choice.", style = MaterialTheme.typography.bodyMedium, color = P.c.text2) }
                block {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (a in primaries.flatMap { it.actions }.distinct()) SelectChip(a, a in actions) { actions = if (a in actions) actions - a else actions + a }
                    }
                }
                block { ModeTextField(actionOther, { actionOther = it.take(500) }, "My next step will be…", minLines = 2) }
            }
        }
        block {
            PrimaryButton(if (step == totalSteps) "Save reflection" else "Next", Modifier.fillMaxWidth()) {
                if (step < totalSteps) step++ else scope.launch {
                    val primary = selected.maxByOrNull { it.value }?.key?.let { Emotions.primaryOf(it)?.name } ?: ""
                    repo.dao.insertEmotion(
                        EmotionEntryEntity(
                            timestamp = Clock.now(), epochDay = Clock.todayEpoch(), emotions = Emotions.encode(selected), primaryEmotion = primary,
                            happened = listOf(describe, happened).filter { it.isNotBlank() }.joinToString("\n\n"), thoughts = thoughts.trim(),
                            contributors = (contributors.toList() + listOf(contribOther).filter { it.isNotBlank() }).joinToString("; "),
                            needs = (needs.toList() + listOf(needOther).filter { it.isNotBlank() }).joinToString("; "),
                            action = (actions.toList() + listOf(actionOther).filter { it.isNotBlank() }).joinToString("; "),
                        )
                    )
                    repo.completeTask(taskId)
                    saved = true
                }
            }
            if (step in 2..5) TextButton(onClick = { step++ }, modifier = Modifier.fillMaxWidth()) { Text("Skip this step", color = P.c.text2) }
        }
    }
}
