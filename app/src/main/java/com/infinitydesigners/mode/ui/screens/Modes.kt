package com.infinitydesigners.mode.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.infinitydesigners.mode.data.ProgramEntity
import com.infinitydesigners.mode.engine.*
import com.infinitydesigners.mode.ui.LocalNav
import com.infinitydesigners.mode.ui.LocalRepo
import com.infinitydesigners.mode.ui.Route
import com.infinitydesigners.mode.ui.Tab
import com.infinitydesigners.mode.ui.components.*
import com.infinitydesigners.mode.ui.theme.P
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun ModesScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val state by repo.programStateFlow.collectAsState(initial = null)
    val programs by repo.dao.programsFlow().collectAsState(initial = emptyList())
    var suggested by remember { mutableStateOf<List<ModeType>>(emptyList()) }
    LaunchedEffect(Unit) { suggested = repo.profile()?.suggestedModes ?: emptyList() }

    LazyColumn(
        Modifier.fillMaxSize().background(P.c.bg).statusBarsPadding(),
        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        block { Heading("Modes", "Choose the direction you want to grow in. Switching keeps all your history.") }
        state?.let { st ->
            block {
                val color = Color(st.mix.color)
                ModeCard(border = color.copy(alpha = 0.6f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ModeSymbol(if (st.mix.isHybrid) null else st.mix.primary, color, 44.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Label("Active", color = color)
                            Text("${st.mix.title} Mode", style = MaterialTheme.typography.headlineSmall, color = P.c.text)
                            if (st.mix.isHybrid) Text(st.mix.subtitle, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row {
                        Column(Modifier.weight(1f)) { Label("Stage"); Text(st.stage.label, style = MaterialTheme.typography.titleMedium, color = P.c.text) }
                        Column(Modifier.weight(1f)) { Label("Day"); Text(if (st.complete) "Complete" else "${st.dayNumber} / ${st.program.durationDays}", style = MaterialTheme.typography.titleMedium, color = P.c.text) }
                        Column(Modifier.weight(1f)) { Label("Intensity"); Text(Program.intensityLabel(st.program.intensity), style = MaterialTheme.typography.titleMedium, color = P.c.text) }
                    }
                    Spacer(Modifier.height(12.dp))
                    StageTrack(st.stage, color)
                    Spacer(Modifier.height(8.dp))
                    Text(st.stage.description, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    Spacer(Modifier.height(14.dp))
                    SecondaryButton("Programme settings", Modifier.fillMaxWidth()) { nav.push(Route.ProgramSettings) }
                }
            }
            if (st.complete) block {
                ModeCard {
                    Text("Programme complete", style = MaterialTheme.typography.titleMedium, color = P.c.success)
                    Text("You finished your ${st.program.durationDays}-day programme. Your routine continues in Maintenance. You can restart the programme or choose a new direction any time.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                }
            }
        }
        block { Label("All modes") }
        block { ModeGrid(state?.mix?.weights?.keys ?: emptySet(), suggested) { nav.push(Route.ModeDetail(it)) } }
        block {
            ModeCard(onClick = { nav.push(Route.Hybrid) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ModeSymbol(null, P.c.accent, 34.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Hybrid Mode", style = MaterialTheme.typography.titleMedium, color = P.c.text)
                        Text("Combine characteristics from up to three modes into your own identity.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                }
            }
        }
        val history = programs.filter { it.status != "ACTIVE" }
        if (history.isNotEmpty()) {
            block { Label("Previous programmes") }
            for (p in history.take(8)) block { HistoryProgram(p) }
        }
        block { Text("Modes are lifestyle frameworks for personal development, not scientifically established personality categories.", style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
    }
}

@Composable
private fun HistoryProgram(p: ProgramEntity) {
    val mix = ModeMix.decode(p.modes)
    ModeCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ModeSymbol(if (mix.isHybrid) null else mix.primary, Color(mix.color), 26.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (mix.isHybrid) "Hybrid · ${mix.subtitle}" else "${mix.title} Mode", style = MaterialTheme.typography.titleSmall, color = P.c.text)
                Text("Started ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(p.createdAt))} · ${p.accumulatedDays} days · ${if (p.status == "PAUSED") "Paused" else "Ended"}", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            }
        }
    }
}

@Composable
fun StageTrack(stage: Stage, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (s in Stage.entries) {
            val reached = s.ordinal <= stage.ordinal
            Column(Modifier.weight(1f)) {
                LinearBar(if (reached) 1f else 0f, color, 4.dp)
                Spacer(Modifier.height(4.dp))
                Text(s.label, style = MaterialTheme.typography.bodySmall, color = if (s == stage) P.c.text else P.c.text2)
            }
        }
    }
}

@Composable
fun ModeDetailScreen(mode: ModeType) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val state by repo.programStateFlow.collectAsState(initial = null)
    val color = Color(mode.color)
    val isActive = state?.mix?.weights?.keys == setOf(mode)
    var duration by remember { mutableIntStateOf(state?.program?.durationDays ?: 30) }
    var intensity by remember { mutableIntStateOf(state?.program?.intensity ?: 2) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val examples = remember(mode) { TaskLibrary.all.filter { mode in it.modes }.take(6) }

    Screen("${mode.title} Mode", nav::pop) {
        block {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                ModeSymbol(mode, color, 72.dp)
                Spacer(Modifier.height(14.dp))
                Text(mode.tagline, style = MaterialTheme.typography.titleMedium, color = color)
                Spacer(Modifier.height(8.dp))
                Text(mode.description, style = MaterialTheme.typography.bodyMedium, color = P.c.text2)
            }
        }
        block {
            ModeCard {
                Label("Focus areas")
                Spacer(Modifier.height(8.dp))
                for (f in mode.focus) Bullet(f, color)
            }
        }
        block {
            ModeCard {
                Label("Develops")
                Spacer(Modifier.height(8.dp))
                for ((t, w) in mode.traits.entries.sortedByDescending { it.value }) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(t.label, style = MaterialTheme.typography.bodyMedium, color = P.c.text, modifier = Modifier.weight(1f))
                        LinearBar(w / 0.45f, color, 4.dp, Modifier.width(100.dp))
                    }
                }
            }
        }
        if (examples.isNotEmpty()) block {
            ModeCard {
                Label("Example activities")
                Spacer(Modifier.height(8.dp))
                for (e in examples) Bullet("${e.title} — ${e.minutes} min", color)
                Spacer(Modifier.height(6.dp))
                Text("Your actual routine is personalised to your profile, schedule and check-ins.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            }
        }
        if (!isActive) {
            block { ProgramOptions(duration, { duration = it }, intensity, { intensity = it }) }
            block { PrimaryButton(if (busy) "Switching…" else "Activate ${mode.title} Mode", Modifier.fillMaxWidth(), enabled = !busy) { confirm = true } }
        } else block { Pill("Currently active", color) }
    }
    if (confirm) ConfirmDialog(
        "Switch to ${mode.title} Mode?",
        "Your current programme will be paused, not deleted. All habits, check-ins and history are kept, and you can switch back any time. Today's pending tasks will be regenerated.",
        "Switch", onDismiss = { confirm = false },
    ) {
        confirm = false; busy = true
        scope.launch { repo.startProgram(ModeMix.single(mode), intensity, duration); busy = false; nav.home(Tab.TODAY) }
    }
}

@Composable
fun HybridScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val state by repo.programStateFlow.collectAsState(initial = null)
    var weights by remember { mutableStateOf(state?.mix?.takeIf { it.isHybrid }?.weights ?: emptyMap()) }
    var duration by remember { mutableIntStateOf(state?.program?.durationDays ?: 30) }
    var intensity by remember { mutableIntStateOf(state?.program?.intensity ?: 2) }
    var busy by remember { mutableStateOf(false) }
    val mix = ModeMix(weights)

    Screen("Hybrid Mode", nav::pop) {
        block { Text("Choose two or three modes and set how much each one shapes your programme.", style = MaterialTheme.typography.bodyMedium, color = P.c.text2) }
        block {
            ModeGrid(weights.keys, emptyList()) { m ->
                weights = if (m in weights) weights - m else if (weights.size < 3) weights + (m to 1f) else weights
            }
        }
        if (weights.isNotEmpty()) block {
            ModeCard {
                Label("Balance")
                for ((m, w) in weights) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ModeSymbol(m, Color(m.color), 22.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(m.title, style = MaterialTheme.typography.titleSmall, color = P.c.text, modifier = Modifier.weight(1f))
                        Text(when { w >= 1.5f -> "Primary"; w <= 0.6f -> "Light"; else -> "Equal" }, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                    Slider(
                        value = w, onValueChange = { v -> weights = weights + (m to v) }, valueRange = 0.5f..2f, steps = 5,
                        colors = SliderDefaults.colors(thumbColor = Color(m.color), activeTrackColor = Color(m.color), inactiveTrackColor = P.c.border),
                    )
                }
            }
        }
        if (weights.size >= 2) block {
            ModeCard {
                Label("Your hybrid develops")
                Spacer(Modifier.height(8.dp))
                for ((t, w) in mix.traitWeights().entries.sortedByDescending { it.value }.take(6)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(t.label, style = MaterialTheme.typography.bodyMedium, color = P.c.text, modifier = Modifier.weight(1f))
                        LinearBar(w / 0.35f, P.c.accent, 4.dp, Modifier.width(100.dp))
                    }
                }
            }
        }
        block { ProgramOptions(duration, { duration = it }, intensity, { intensity = it }) }
        block {
            PrimaryButton(if (busy) "Building…" else "Activate hybrid", Modifier.fillMaxWidth(), enabled = weights.size >= 2 && !busy) {
                busy = true
                scope.launch { repo.startProgram(mix, intensity, duration); nav.home(Tab.TODAY) }
            }
            if (weights.size < 2) { Spacer(Modifier.height(6.dp)); Text("Select at least two modes.", style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
        }
    }
}

@Composable
fun ProgramSettingsScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val state by repo.programStateFlow.collectAsState(initial = null)
    val st = state
    if (st == null) { Screen("Programme", nav::pop) { block { Empty("No active programme.") } }; return }
    var duration by remember(st.program.id) { mutableIntStateOf(st.program.durationDays) }
    var intensity by remember(st.program.id) { mutableIntStateOf(st.program.intensity) }
    var restart by remember { mutableStateOf(false) }
    Screen("Programme settings", nav::pop) {
        block { ProgramOptions(duration, { duration = it }, intensity, { intensity = it }) }
        block {
            PrimaryButton("Save changes", Modifier.fillMaxWidth(), enabled = duration != st.program.durationDays || intensity != st.program.intensity) {
                scope.launch { repo.updateProgramSettings(intensity, duration); nav.pop() }
            }
        }
        block { SecondaryButton("Restart from day 1", Modifier.fillMaxWidth()) { restart = true } }
    }
    if (restart) ConfirmDialog("Restart programme?", "You'll begin again at the Foundation stage. Your history is kept.", "Restart", onDismiss = { restart = false }) {
        restart = false
        scope.launch { repo.restartProgram(); nav.home(Tab.TODAY) }
    }
}
