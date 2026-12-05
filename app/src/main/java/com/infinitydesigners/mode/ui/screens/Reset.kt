package com.infinitydesigners.mode.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.infinitydesigners.mode.data.Clock
import com.infinitydesigners.mode.data.Settings
import com.infinitydesigners.mode.engine.*
import com.infinitydesigners.mode.notify.Scheduler
import com.infinitydesigners.mode.ui.LocalNav
import com.infinitydesigners.mode.ui.LocalRepo
import com.infinitydesigners.mode.ui.Route
import com.infinitydesigners.mode.ui.components.*
import com.infinitydesigners.mode.ui.theme.P
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class ToolItem(val title: String, val sub: String, val icon: ImageVector, val route: Route)

@Composable
fun ResetScreen() {
    val nav = LocalNav.current
    val tools = listOf(
        ToolItem("Breathing", "Guided breath pacing", Icons.Outlined.Air, Route.Breathing("coherent")),
        ToolItem("Grounding", "5-4-3-2-1 senses", Icons.Outlined.Landscape, Route.Grounding()),
        ToolItem("Muscle relaxation", "Release tension", Icons.Outlined.SelfImprovement, Route.GuidedSession("pmr")),
        ToolItem("Brain dump", "Empty your mind", Icons.Outlined.EditNote, Route.BrainDump()),
        ToolItem("Mindfulness", "Short guided session", Icons.Outlined.Spa, Route.GuidedSession("mindful")),
        ToolItem("Attention", "Gentle focus training", Icons.Outlined.CenterFocusStrong, Route.GuidedSession("attention")),
        ToolItem("Sleep preparation", "Wind down for bed", Icons.Outlined.Bedtime, Route.GuidedSession("sleep")),
        ToolItem("Screen-free break", "Step away for a while", Icons.Outlined.PhonelinkOff, Route.ScreenFree()),
        ToolItem("Restore", "Restorative activities", Icons.Outlined.LocalCafe, Route.Restore()),
        ToolItem("Focus timer", "Deep-work session", Icons.Outlined.Timer, Route.Focus()),
    )
    LazyColumn(
        Modifier.fillMaxSize().background(P.c.bg).statusBarsPadding(),
        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        block { Heading("Reset", "Tools to manage everyday stress, steady your emotions and clear your head.") }
        block {
            ModeCard(onClick = { nav.push(Route.EmotionWheel()) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniWheel(Modifier.size(64.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("How are you feeling?", style = MaterialTheme.typography.titleMedium, color = P.c.text)
                        Text("Name your emotions on the wheel and reflect on what you need.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                }
            }
        }
        block {
            ModeCard(onClick = { nav.push(Route.Thinking) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Psychology, null, tint = P.c.accent, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Thinking patterns", style = MaterialTheme.typography.titleMedium, color = P.c.text)
                        Text("Recognise and reframe overthinking, self-doubt, perfectionism and more.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                }
            }
        }
        block { Label("Toolkit") }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (row in tools.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (t in row) ModeCard(Modifier.weight(1f), onClick = { nav.push(t.route) }, padding = 14.dp) {
                        Icon(t.icon, null, tint = P.c.accent)
                        Spacer(Modifier.height(10.dp))
                        Text(t.title, style = MaterialTheme.typography.titleSmall, color = P.c.text)
                        Text(t.sub, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        block { Label("Your reflections") }
        block {
            ModeCard(padding = 6.dp) {
                InfoRow("   Emotion journal", "View  ") { nav.push(Route.History("emotions")) }
                InfoRow("   Thought records", "View  ") { nav.push(Route.History("thoughts")) }
                InfoRow("   Journal & brain dumps", "View  ") { nav.push(Route.History("journal")) }
            }
        }
        block {
            Text(
                "These tools support everyday stress management. They are not a treatment for medical or mental health conditions.",
                style = MaterialTheme.typography.bodySmall, color = P.c.text2,
            )
            TextButton(onClick = { nav.push(Route.Support) }) { Text("Find support", color = P.c.accent) }
        }
    }
}

@Composable
private fun MiniWheel(modifier: Modifier) {
    val colors = Emotions.wheel.map { Color(it.color) }
    Canvas(modifier) {
        val sweep = 360f / colors.size
        colors.forEachIndexed { i, c -> drawArc(c.copy(alpha = 0.85f), -90f + i * sweep, sweep - 2f, true) }
        drawCircle(Color(0xFF1C2330), size.minDimension * 0.22f)
    }
}

// ---------------------------------------------------------------- shared session helpers

/** Wall-clock based timer that survives recomposition and pauses correctly. */
class SessionClock {
    var startedAt by mutableLongStateOf(0L)
    var pausedAt by mutableLongStateOf(0L)
    var pausedTotal by mutableLongStateOf(0L)
    var now by mutableLongStateOf(System.currentTimeMillis())
    val running get() = startedAt > 0 && pausedAt == 0L
    val started get() = startedAt > 0
    val elapsedMs: Long get() = if (startedAt == 0L) 0 else ((if (pausedAt > 0) pausedAt else now) - startedAt - pausedTotal).coerceAtLeast(0)
    fun start() { startedAt = System.currentTimeMillis(); pausedAt = 0; pausedTotal = 0; now = startedAt }
    fun pause() { if (running) pausedAt = System.currentTimeMillis() }
    fun resume() { if (pausedAt > 0) { pausedTotal += System.currentTimeMillis() - pausedAt; pausedAt = 0 } }
    fun reset() { startedAt = 0; pausedAt = 0; pausedTotal = 0 }
}

@Composable
fun rememberSessionClock(): SessionClock {
    val c = remember { SessionClock() }
    LaunchedEffect(c) { while (true) { c.now = System.currentTimeMillis(); delay(100) } }
    return c
}

@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
}

fun fmtClock(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

@Composable
fun DurationChips(selected: Int, options: List<Int> = Guided.durations, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in options) SelectChip("$m min", m == selected, Modifier.weight(1f)) { onSelect(m) }
    }
}

@Composable
fun SessionDone(title: String, message: String, taskId: Long?, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ProgressRing(1f, 96.dp, color = P.c.success) { Icon(Icons.Outlined.Check, null, tint = P.c.success, modifier = Modifier.size(40.dp)) }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = P.c.text)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = P.c.text2, textAlign = TextAlign.Center)
        if (taskId != null) { Spacer(Modifier.height(8.dp)); Text("Task marked complete.", style = MaterialTheme.typography.bodySmall, color = P.c.success) }
        Spacer(Modifier.height(28.dp))
        PrimaryButton("Done", Modifier.fillMaxWidth(), onClick = onClose)
    }
}

@Composable
private fun SessionControls(clock: SessionClock, onEnd: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton(if (clock.running) "Pause" else "Resume", Modifier.weight(1f)) { if (clock.running) clock.pause() else clock.resume() }
        SecondaryButton("End", Modifier.weight(1f), onClick = onEnd)
    }
}

// ---------------------------------------------------------------- Breathing

@Composable
fun BreathingScreen(initial: String, taskId: Long?) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    var patternId by rememberSaveable { mutableStateOf(initial) }
    var minutes by rememberSaveable { mutableIntStateOf(3) }
    var finished by remember { mutableStateOf(false) }
    val pattern = Breathing.byId(patternId)
    val clock = rememberSessionClock()
    val totalMs = minutes * 60_000L
    val cycleMs = pattern.phases.sumOf { it.seconds } * 1000L

    fun finish(full: Boolean) {
        val secs = (clock.elapsedMs / 1000).toInt()
        clock.reset()
        scope.launch { repo.addSession("BREATHING", pattern.id, secs); if (full) repo.completeTask(taskId) }
        if (full || secs >= 30) finished = true else nav.pop()
    }

    // Phase calculation.
    val t = clock.elapsedMs % cycleMs.coerceAtLeast(1)
    var acc = 0L
    var phaseIndex = 0
    for ((i, ph) in pattern.phases.withIndex()) { if (t < acc + ph.seconds * 1000) { phaseIndex = i; break }; acc += ph.seconds * 1000 }
    val phase = pattern.phases[phaseIndex]
    val prev = pattern.phases[(phaseIndex - 1 + pattern.phases.size) % pattern.phases.size]
    val within = ((t - acc).toFloat() / (phase.seconds * 1000)).coerceIn(0f, 1f)
    val eased = FastOutSlowInEasing.transform(within)
    val scale = 0.45f + 0.55f * (prev.scale + (phase.scale - prev.scale) * eased)
    LaunchedEffect(phaseIndex, clock.running) { if (clock.running) haptic() }
    LaunchedEffect(clock.elapsedMs >= totalMs, clock.running) { if (clock.running && clock.elapsedMs >= totalMs) finish(true) }
    if (clock.started) KeepScreenOn()

    Screen("Breathing", { if (clock.started) finish(false) else nav.pop() }) {
        if (finished) { block { SessionDone("Well done", "You completed $minutes minute${if (minutes > 1) "s" else ""} of ${pattern.title.lowercase()}.", taskId) { nav.pop() } }; return@Screen }
        if (!clock.started) {
            block {
                Label("Technique")
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (p in Breathing.patterns) ModeCard(onClick = { patternId = p.id }, border = if (p.id == patternId) P.c.accent else null, padding = 14.dp) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, color = if (p.id == patternId) P.c.accent else P.c.text)
                        Text(p.description, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                }
            }
            block { Label("Duration"); Spacer(Modifier.height(8.dp)); DurationChips(minutes) { minutes = it } }
            if (pattern.note.isNotBlank()) block { Text(pattern.note, style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
            block { PrimaryButton("Begin", Modifier.fillMaxWidth()) { clock.start() } }
        } else {
            block {
                Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                    val accent = P.c.accent
                    Canvas(Modifier.fillMaxSize(0.92f)) {
                        drawCircle(accent.copy(alpha = 0.08f), size.minDimension / 2)
                        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.12f))), size.minDimension / 2 * scale)
                        drawCircle(accent, size.minDimension / 2 * scale, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(phase.label, style = MaterialTheme.typography.headlineSmall, color = P.c.text)
                        Text("${(phase.seconds - (within * phase.seconds).toInt()).coerceAtLeast(1)}", style = MaterialTheme.typography.titleLarge, color = P.c.text2)
                    }
                }
            }
            block {
                Text("${fmtClock(totalMs - clock.elapsedMs)} remaining", style = MaterialTheme.typography.bodyMedium, color = P.c.text2, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                SessionControls(clock) { finish(false) }
            }
        }
    }
}

// ---------------------------------------------------------------- Grounding

@Composable
fun GroundingScreen(taskId: Long?) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val steps = listOf(
        Triple(5, "things you can see", "Look around slowly. Notice colours, shapes, light."),
        Triple(4, "things you can touch", "Feel textures: your clothes, the chair, the floor under your feet."),
        Triple(3, "things you can hear", "Near and far sounds. Let them come to you."),
        Triple(2, "things you can smell", "If nothing is obvious, notice the air, or recall a smell you like."),
        Triple(1, "thing you can taste", "Notice the taste in your mouth, or take a sip of water."),
    )
    var step by remember { mutableIntStateOf(0) }
    var count by remember { mutableIntStateOf(0) }
    var notes by remember { mutableStateOf("") }
    val started = remember { System.currentTimeMillis() }

    Screen("5-4-3-2-1 grounding", nav::pop) {
        if (step >= steps.size) {
            block { SessionDone("You're here, now", "Grounding brings attention back to the present. Notice how you feel compared with a few minutes ago.", taskId) { nav.pop() } }
            return@Screen
        }
        val (n, what, hint) = steps[step]
        block { LinearBar((step + count.toFloat() / n) / steps.size) }
        block {
            Spacer(Modifier.height(20.dp))
            Text("Notice $n $what", style = MaterialTheme.typography.headlineSmall, color = P.c.text)
            Spacer(Modifier.height(8.dp))
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = P.c.text2)
        }
        block {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp)) {
                for (i in 0 until n) {
                    val filled = i < count
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                            .background(if (filled) P.c.accent.copy(alpha = 0.8f) else Color.Transparent)
                            .border(1.5.dp, if (filled) P.c.accent else P.c.border, CircleShape)
                            .clickable { haptic(); count = if (filled) i else i + 1 },
                    )
                }
                repeat(5 - n) { Spacer(Modifier.weight(1f)) }
            }
            Text("Tap a circle for each one you notice.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
        }
        block { ModeTextField(notes, { notes = it.take(300) }, "Name them (optional)", minLines = 2) }
        block {
            PrimaryButton(if (step == steps.lastIndex) "Finish" else "Next", Modifier.fillMaxWidth(), enabled = count >= n) {
                notes = ""; count = 0; step++
                if (step >= steps.size) scope.launch {
                    repo.addSession("GROUNDING", "54321", ((System.currentTimeMillis() - started) / 1000).toInt())
                    repo.completeTask(taskId)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Guided (PMR, mindfulness, sleep, attention)

@Composable
fun GuidedSessionScreen(kind: String, taskId: Long?) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    var minutes by rememberSaveable { mutableIntStateOf(if (kind == "attention") 3 else 5) }
    var finished by remember { mutableStateOf(false) }
    val script = remember(kind, minutes) {
        when (kind) { "pmr" -> Guided.pmr(minutes); "sleep" -> Guided.sleepPrep(minutes); "attention" -> Guided.attention(minutes); else -> Guided.mindfulness(minutes) }
    }
    val clock = rememberSessionClock()
    val totalMs = script.steps.sumOf { it.seconds } * 1000L
    var acc = 0L
    var idx = script.steps.lastIndex
    for ((i, s) in script.steps.withIndex()) { if (clock.elapsedMs < acc + s.seconds * 1000) { idx = i; break }; acc += s.seconds * 1000 }
    val step = script.steps[idx]
    val stepProgress = ((clock.elapsedMs - acc).toFloat() / (step.seconds * 1000)).coerceIn(0f, 1f)

    fun finish(full: Boolean) {
        val secs = (clock.elapsedMs / 1000).toInt()
        clock.reset()
        scope.launch {
            repo.addSession(when (kind) { "pmr" -> "PMR"; "sleep" -> "SLEEP"; "attention" -> "ATTENTION"; else -> "MINDFUL" }, "${minutes}m", secs)
            if (full) repo.completeTask(taskId)
        }
        if (full || secs >= 30) finished = true else nav.pop()
    }
    LaunchedEffect(idx, clock.running) { if (clock.running && clock.elapsedMs > 500) haptic() }
    LaunchedEffect(clock.elapsedMs >= totalMs, clock.running) { if (clock.running && clock.elapsedMs >= totalMs) finish(true) }
    if (clock.started) KeepScreenOn()

    Screen(script.title, { if (clock.started) finish(false) else nav.pop() }) {
        if (finished) { block { SessionDone("Session complete", "Take a moment before moving on. Notice how your body and mind feel now.", taskId) { nav.pop() } }; return@Screen }
        if (!clock.started) {
            block { Text(script.description, style = MaterialTheme.typography.bodyLarge, color = P.c.text2) }
            block { Label("Duration"); Spacer(Modifier.height(8.dp)); DurationChips(minutes) { minutes = it } }
            block {
                ModeCard {
                    Label("Steps")
                    Spacer(Modifier.height(6.dp))
                    for (s in script.steps.distinctBy { it.text }.take(8)) Bullet(s.text)
                }
            }
            block { PrimaryButton("Begin", Modifier.fillMaxWidth()) { clock.start() } }
        } else {
            block {
                if (kind == "attention") AttentionDot(clock.elapsedMs)
                else Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    ProgressRing(clock.elapsedMs.toFloat() / totalMs, 200.dp, 3.dp) {
                        val breathe by rememberInfiniteTransition(label = "b").animateFloat(0.85f, 1f, infiniteRepeatable(tween(5000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
                        Box(Modifier.size(120.dp).scale(breathe).clip(CircleShape).background(P.c.accent.copy(alpha = 0.18f)))
                    }
                }
            }
            block {
                Text(step.text, style = MaterialTheme.typography.headlineSmall, color = P.c.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                if (step.detail.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(step.detail, style = MaterialTheme.typography.bodyLarge, color = P.c.text2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(16.dp))
                LinearBar(stepProgress, P.c.accent, 3.dp)
                Spacer(Modifier.height(8.dp))
                Text("Step ${idx + 1} of ${script.steps.size} · ${fmtClock(totalMs - clock.elapsedMs)} left", style = MaterialTheme.typography.bodySmall, color = P.c.text2, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
            block { SessionControls(clock) { finish(false) } }
        }
    }
}

@Composable
private fun AttentionDot(elapsed: Long) {
    val accent = P.c.accent
    val border = P.c.border
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
        val t = elapsed / 1000.0
        val r = size.minDimension * 0.38f
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(border, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
        val x = c.x + (r * sin(t * 0.7) * cos(t * 0.23)).toFloat()
        val y = c.y + (r * sin(t * 0.5 + PI / 3)).toFloat()
        drawCircle(accent.copy(alpha = 0.25f), 22.dp.toPx(), Offset(x, y))
        drawCircle(accent, 9.dp.toPx(), Offset(x, y))
    }
}

// ---------------------------------------------------------------- Timed (screen-free, restore, focus)

@Composable
private fun TimedSession(
    title: String, tag: String, tool: String, minutesOptions: List<Int>, initialMinutes: Int, taskId: Long?,
    intro: @Composable ColumnScope.() -> Unit, running: @Composable ColumnScope.() -> Unit,
    notifyTitle: String, notifyText: String, doneTitle: String, doneText: String, variant: () -> String,
) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var minutes by rememberSaveable { mutableIntStateOf(initialMinutes) }
    var endAt by rememberSaveable { mutableLongStateOf(0L) }
    var startedAt by rememberSaveable { mutableLongStateOf(0L) }
    var finished by rememberSaveable { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endAt) { while (endAt > 0) { now = System.currentTimeMillis(); delay(250) } }
    val remaining = (endAt - now).coerceAtLeast(0)

    fun complete(full: Boolean) {
        val secs = ((System.currentTimeMillis().coerceAtMost(endAt) - startedAt) / 1000).toInt()
        Scheduler.cancelTimer(context, tag)
        endAt = 0
        scope.launch { repo.addSession(tool, variant(), secs); if (full) repo.completeTask(taskId) }
        if (full || secs >= 60) finished = true else nav.pop()
    }
    LaunchedEffect(endAt > 0 && remaining == 0L) { if (endAt > 0 && remaining == 0L) complete(true) }

    Screen(title, { if (endAt > 0) complete(false) else nav.pop() }) {
        if (finished) { block { SessionDone(doneTitle, doneText, taskId) { nav.pop() } }; return@Screen }
        if (endAt == 0L) {
            block(content = intro)
            block { Label("Duration"); Spacer(Modifier.height(8.dp)); DurationChips(minutes, minutesOptions) { minutes = it } }
            block {
                PrimaryButton("Start", Modifier.fillMaxWidth()) {
                    startedAt = System.currentTimeMillis(); endAt = startedAt + minutes * 60_000L; now = startedAt
                    Scheduler.timer(context, tag, minutes * 60_000L, notifyTitle, notifyText)
                }
                Spacer(Modifier.height(8.dp))
                Text("You'll get a notification when time is up, so you can put your phone away.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            }
        } else {
            block {
                Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                    ProgressRing(1f - remaining.toFloat() / (minutes * 60_000L), 220.dp, 4.dp) {
                        Text(fmtClock(remaining), style = MaterialTheme.typography.displaySmall, color = P.c.text)
                    }
                }
            }
            block(content = running)
            block { SecondaryButton("End session", Modifier.fillMaxWidth()) { complete(false) } }
        }
    }
}

@Composable
fun ScreenFreeScreen(initial: Int, taskId: Long?) {
    val idea = remember { Guided.screenFreeIdeas.shuffled().take(3) }
    TimedSession(
        "Screen-free break", "screenfree", "SCREEN_FREE", listOf(5, 10, 15, 30), initial, taskId,
        intro = { Text("Step away from all screens. A real break restores attention; scrolling doesn't.", style = MaterialTheme.typography.bodyLarge, color = P.c.text2) },
        running = {
            Text("Put your phone down. Some ideas:", style = MaterialTheme.typography.titleSmall, color = P.c.text)
            Spacer(Modifier.height(8.dp))
            for (i in idea) Bullet(i)
        },
        notifyTitle = "Break complete", notifyText = "Welcome back. Notice how you feel.",
        doneTitle = "Break complete", doneText = "Screen-free time helps your attention recover.", variant = { "" },
    )
}

@Composable
fun RestoreScreen(taskId: Long?) {
    var choice by rememberSaveable { mutableStateOf(Guided.restorative.first()) }
    TimedSession(
        "Restore", "restore", "RESTORE", listOf(10, 20, 30, 45), 20, taskId,
        intro = {
            Text("Choose something that genuinely recharges you. Rest is part of growth.", style = MaterialTheme.typography.bodyLarge, color = P.c.text2)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in Guided.restorative) SelectChip(r, r == choice) { choice = r }
            }
        },
        running = { Text(choice, style = MaterialTheme.typography.titleLarge, color = P.c.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        notifyTitle = "Restore time complete", notifyText = "Hope that helped you recharge.",
        doneTitle = "Recharged", doneText = "Rest makes effort sustainable.", variant = { choice },
    )
}

@Composable
fun FocusScreen(initial: Int, taskId: Long?) {
    var intention by rememberSaveable { mutableStateOf("") }
    TimedSession(
        "Focus session", "focus", "FOCUS", listOf(15, 25, 45, 60), if (initial in listOf(15, 25, 45, 60)) initial else 25, taskId,
        intro = {
            Text("One task. No switching. Silence notifications and put your phone out of reach.", style = MaterialTheme.typography.bodyLarge, color = P.c.text2)
            Spacer(Modifier.height(12.dp))
            ModeTextField(intention, { intention = it.take(120) }, "What will you focus on?", singleLine = true)
        },
        running = {
            if (intention.isNotBlank()) {
                Label("Focusing on"); Spacer(Modifier.height(4.dp))
                Text(intention, style = MaterialTheme.typography.titleLarge, color = P.c.text)
            }
            Spacer(Modifier.height(8.dp))
            Text("If your mind drifts, note the distraction on paper and return.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
        },
        notifyTitle = "Focus session complete", notifyText = "Great work. Take a 5-minute break before the next block.",
        doneTitle = "Session complete", doneText = "Take a short break before your next block.", variant = { intention },
    )
}

// ---------------------------------------------------------------- Brain dump & journal

@Composable
fun BrainDumpScreen(taskId: Long?) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var sorting by rememberSaveable { mutableStateOf(false) }
    var choices by remember { mutableStateOf(mapOf<Int, String>()) }
    var saved by remember { mutableStateOf(false) }
    val lines = text.lines().map { it.trim().trimStart('-', '•', '*').trim() }.filter { it.isNotBlank() }

    Screen("Brain dump", nav::pop) {
        if (saved) { block { SessionDone("Mind cleared", "Your thoughts are saved. Items you chose to act on were added to your routine.", taskId) { nav.pop() } }; return@Screen }
        if (!sorting) {
            block { Text("Write everything on your mind — tasks, worries, ideas. One per line. Don't filter.", style = MaterialTheme.typography.bodyLarge, color = P.c.text2) }
            block { ModeTextField(text, { text = it.take(5000) }, "Everything on my mind…", minLines = 10) }
            block { PrimaryButton("Sort it", Modifier.fillMaxWidth(), enabled = lines.isNotEmpty()) { sorting = true } }
        } else {
            block { Text("For each item, choose what to do with it.", style = MaterialTheme.typography.bodyLarge, color = P.c.text2) }
            lines.forEachIndexed { i, l ->
                block(key = "l$i") {
                    ModeCard(padding = 14.dp) {
                        Text(l, style = MaterialTheme.typography.bodyMedium, color = P.c.text)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (opt in listOf("Today", "Tomorrow", "Let go")) SelectChip(opt, choices[i] == opt) { choices = choices + (i to opt) }
                        }
                    }
                }
            }
            block {
                PrimaryButton("Save", Modifier.fillMaxWidth()) {
                    scope.launch {
                        val today = Clock.todayEpoch()
                        val now = Clock.nowMinutes()
                        val slot = when { now < 12 * 60 -> Slot.AFTERNOON; now < 18 * 60 -> Slot.EVENING; else -> Slot.NIGHT }
                        lines.forEachIndexed { i, l ->
                            when (choices[i]) {
                                "Today" -> repo.addCustomTask(today, l.take(80), "", slot, (now + 30).coerceAtMost(23 * 60), 15, Trait.CLARITY)
                                "Tomorrow" -> repo.addCustomTask(today + 1, l.take(80), "", Slot.MORNING, 9 * 60, 15, Trait.CLARITY)
                            }
                        }
                        val body = lines.mapIndexed { i, l -> "• $l" + (choices[i]?.let { "  [$it]" } ?: "") }.joinToString("\n")
                        repo.addJournal("BRAIN_DUMP", "Brain dump", body)
                        repo.completeTask(taskId)
                        saved = true
                    }
                }
            }
        }
    }
}

@Composable
fun JournalScreen(prompt: String, taskId: Long?) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    Screen("Journal", nav::pop) {
        if (saved) { block { SessionDone("Saved", "Writing things down turns experience into insight.", taskId) { nav.pop() } }; return@Screen }
        block { Text(prompt, style = MaterialTheme.typography.headlineSmall, color = P.c.text) }
        block { ModeTextField(text, { text = it.take(5000) }, "Write here", minLines = 8) }
        block {
            PrimaryButton("Save entry", Modifier.fillMaxWidth(), enabled = text.isNotBlank()) {
                scope.launch { repo.addJournal("JOURNAL", prompt, text.trim()); repo.completeTask(taskId); saved = true }
            }
        }
    }
}
