package com.infinitydesigners.mode.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.infinitydesigners.mode.data.*
import com.infinitydesigners.mode.engine.*
import com.infinitydesigners.mode.ui.LocalNav
import com.infinitydesigners.mode.ui.LocalRepo
import com.infinitydesigners.mode.ui.Route
import com.infinitydesigners.mode.ui.components.*
import com.infinitydesigners.mode.ui.theme.P
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DAY_FMT = DateTimeFormatter.ofPattern("EEEE, d MMMM")

@Composable
fun TodayScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val today = remember { Clock.todayEpoch() }
    val settings by repo.settingsFlow.collectAsState(initial = Settings(emptyMap()))
    val state by repo.programStateFlow.collectAsState(initial = null)
    val tasks by repo.dao.tasksForDayFlow(today).collectAsState(initial = emptyList())
    val checks by repo.dao.checkInsSinceFlow(today).collectAsState(initial = emptyList())
    val habits by repo.dao.habitsFlow().collectAsState(initial = emptyList())
    val logs by repo.dao.habitLogsSinceFlow(today).collectAsState(initial = emptyList())
    var insight by remember { mutableStateOf<Insight?>(null) }

    LaunchedEffect(state?.program?.id) { repo.ensureRoutine(today) }
    LaunchedEffect(checks.size, tasks.count { it.status == "DONE" }) { insight = repo.insight(today) }

    val now = Clock.nowMinutes()
    val greeting = when { now < 12 * 60 -> "Good morning"; now < 17 * 60 -> "Good afternoon"; else -> "Good evening" }
    val done = tasks.count { it.status == "DONE" }
    val active = tasks.count { it.status != "SKIPPED" }

    LazyColumn(
        Modifier.fillMaxSize().background(P.c.bg).statusBarsPadding(),
        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        block {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(LocalDate.ofEpochDay(today).format(DAY_FMT))
                    Spacer(Modifier.height(6.dp))
                    Text(greeting + settings.name.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty(), style = MaterialTheme.typography.headlineMedium, color = P.c.text)
                }
                ProgressRing(if (active == 0) 0f else done.toFloat() / active, 58.dp) {
                    Text("$done/$active", style = MaterialTheme.typography.labelLarge, color = P.c.text)
                }
            }
        }
        state?.let { st ->
            block {
                val color = Color(st.mix.color)
                ModeCard(onClick = { nav.tab.value = com.infinitydesigners.mode.ui.Tab.MODES }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ModeSymbol(if (st.mix.isHybrid) null else st.mix.primary, color, 36.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${st.mix.title} Mode", style = MaterialTheme.typography.titleMedium, color = P.c.text)
                            Text(
                                if (st.complete) "Programme complete · ${st.stage.label}" else "Day ${st.dayNumber} of ${st.program.durationDays} · ${st.stage.label}",
                                style = MaterialTheme.typography.bodySmall, color = P.c.text2,
                            )
                        }
                        Pill(Program.intensityLabel(st.program.intensity), color)
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearBar(st.progress, color, 4.dp)
                }
            }
        }
        insight?.let { ins ->
            if (ins.showSupport) block { SupportCard { nav.push(Route.Support) } }
            if (ins.adaptation.kind != AdaptKind.STEADY) block {
                val c = when (ins.adaptation.kind) { AdaptKind.RECOVER -> P.c.success; AdaptKind.EASE -> P.c.warning; else -> P.c.accent }
                ModeCard(border = c.copy(alpha = 0.5f)) {
                    Label(ins.adaptation.headline, color = c)
                    Spacer(Modifier.height(6.dp))
                    Text(ins.adaptation.reason, style = MaterialTheme.typography.bodyMedium, color = P.c.text)
                }
            }
        }
        block { CheckInCard(checks, now) { nav.push(Route.CheckIn(it)) } }
        insight?.recommendations?.takeIf { it.isNotEmpty() }?.let { recs ->
            block {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (r in recs) RecommendationCard(r) { nav.openAction(r.action) }
                }
            }
        }
        if (state == null) block { Empty("No active programme. Choose a mode to generate your routine.") }
        for (slot in Slot.entries) {
            val list = tasks.filter { it.slot == slot.name }
            if (list.isEmpty()) continue
            block(key = "h_${slot.name}") {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(slot.label, style = MaterialTheme.typography.titleLarge, color = P.c.text, modifier = Modifier.weight(1f))
                    Text("${list.count { it.status == "DONE" }}/${list.size}", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                }
            }
            items(list, key = { it.id }) { t ->
                TaskRow(t, onToggle = {
                    haptic()
                    scope.launch { repo.setTaskStatus(t.id, if (t.status == "DONE") "PENDING" else "DONE") }
                }) { nav.push(Route.TaskDetail(t.id)) }
            }
        }
        block {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Add task", Modifier.weight(1f)) { nav.push(Route.AddTask(today)) }
                SecondaryButton("Refresh routine", Modifier.weight(1f), enabled = state != null) { scope.launch { repo.regenerate(today) } }
            }
        }
        if (habits.isNotEmpty()) {
            block {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Habits", style = MaterialTheme.typography.titleLarge, color = P.c.text, modifier = Modifier.weight(1f))
                    TextButton(onClick = { nav.push(Route.Habits) }) { Text("Manage", color = P.c.accent) }
                }
            }
            items(habits, key = { "habit_${it.id}" }) { h ->
                val hl = logs.filter { it.habitId == h.id && it.epochDay == today }
                HabitQuickRow(h, hl, onLog = { haptic(); scope.launch { repo.logHabit(h.id, if (h.kind == "BUILD") "DONE" else "RESISTED") } }) { nav.push(Route.HabitDetail(h.id)) }
            }
        } else block {
            ModeCard(onClick = { nav.push(Route.HabitEdit(null)) }) {
                Text("Track a habit", style = MaterialTheme.typography.titleMedium, color = P.c.text)
                Text("Add habits to build or reduce, with flexible targets and reminders.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            }
        }
    }
}

@Composable
fun SupportCard(onOpen: () -> Unit) {
    ModeCard(border = P.c.accent.copy(alpha = 0.6f), onClick = onOpen) {
        Label("You don't have to handle this alone", color = P.c.accent)
        Spacer(Modifier.height(6.dp))
        Text(
            "Your recent check-ins suggest things have been hard for a while. Talking with someone you trust, or a doctor or counsellor, can really help. Tap for support options.",
            style = MaterialTheme.typography.bodyMedium, color = P.c.text,
        )
    }
}

@Composable
private fun CheckInCard(checks: List<CheckInEntity>, now: Int, onOpen: (String) -> Unit) {
    val hasMorning = checks.any { it.kind == "MORNING" }
    val hasEvening = checks.any { it.kind == "EVENING" }
    val kind = when {
        !hasMorning && now < 15 * 60 -> "MORNING"
        !hasEvening && now >= 17 * 60 -> "EVENING"
        checks.isEmpty() -> "QUICK"
        else -> null
    }
    if (kind == null) {
        val last = checks.last()
        ModeCard(padding = 14.dp, onClick = { onOpen("QUICK") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Check, null, tint = P.c.success)
                Spacer(Modifier.width(10.dp))
                Text("Checked in · mood ${last.mood}/5 · energy ${last.energy}/5", style = MaterialTheme.typography.bodyMedium, color = P.c.text2, modifier = Modifier.weight(1f))
                Text("Again", style = MaterialTheme.typography.labelLarge, color = P.c.accent)
            }
        }
        return
    }
    val (title, sub) = when (kind) {
        "MORNING" -> "Morning check-in" to "Sleep, mood and energy — 30 seconds to tune today's routine."
        "EVENING" -> "Evening check-in" to "How did today go? It helps MODE adapt tomorrow."
        else -> "Quick check-in" to "How are you right now?"
    }
    ModeCard(border = P.c.accent.copy(alpha = 0.5f), onClick = { onOpen(kind) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = P.c.text)
                Spacer(Modifier.height(2.dp))
                Text(sub, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            }
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Outlined.ChevronRight, null, tint = P.c.accent)
        }
    }
}

@Composable
fun RecommendationCard(r: Recommendation, onAction: () -> Unit) {
    ModeCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.title, style = MaterialTheme.typography.titleSmall, color = P.c.text)
                Text(r.body, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            }
            if (r.action != RecAction.NONE) {
                Spacer(Modifier.width(10.dp))
                TextButton(onClick = onAction) { Text(r.actionLabel, color = P.c.accent) }
            }
        }
    }
}

@Composable
fun TaskRow(t: TaskEntity, onToggle: () -> Unit, onOpen: () -> Unit) {
    val done = t.status == "DONE"
    val skipped = t.status == "SKIPPED"
    val traitColor = P.c.accent
    val bg by animateColorAsState(if (done) P.c.success.copy(alpha = 0.08f) else P.c.card, label = "taskbg")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg)
            .border(1.dp, P.c.border.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen).padding(14.dp).animateContentSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape)
                .background(if (done) P.c.success else Color.Transparent)
                .border(1.5.dp, if (done) P.c.success else P.c.border, CircleShape)
                .clickable(role = Role.Checkbox, onClick = onToggle)
                .semantics { contentDescription = if (done) "Mark ${t.title} not done" else "Mark ${t.title} done" },
            contentAlignment = Alignment.Center,
        ) { if (done) Icon(Icons.Filled.Check, null, tint = P.c.onAccent, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                t.title, style = MaterialTheme.typography.titleSmall,
                color = if (done || skipped) P.c.text2 else P.c.text,
                textDecoration = if (skipped) TextDecoration.LineThrough else null,
            )
            Spacer(Modifier.height(2.dp))
            val trait = Trait.of(t.trait)?.short ?: ""
            Text(
                "${Settings.fmtTime(t.timeMinutes)} · ${t.minutes} min · $trait" + if (skipped) " · Skipped" else "",
                style = MaterialTheme.typography.bodySmall, color = P.c.text2,
            )
        }
        if (t.tool.isNotBlank() && !done) Icon(Icons.Outlined.PlayCircleOutline, "Has a guided tool", tint = traitColor.copy(alpha = 0.8f), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun HabitQuickRow(h: HabitEntity, logs: List<HabitLogEntity>, onLog: () -> Unit, onOpen: () -> Unit) {
    val build = h.kind == "BUILD"
    val done = logs.filter { it.type == "DONE" }.sumOf { it.amount }
    val slips = logs.filter { it.type == "SLIP" }.sumOf { it.amount }
    val resisted = logs.count { it.type == "RESISTED" }
    ModeCard(onClick = onOpen, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(h.name, style = MaterialTheme.typography.titleSmall, color = P.c.text)
                Text(
                    if (build) "$done / ${h.dailyTarget} ${h.unit} today" else "Limit ${h.dailyTarget} · ${slips} today · $resisted urges resisted",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (build && done >= h.dailyTarget) P.c.success else if (!build && slips > h.dailyTarget) P.c.warning else P.c.text2,
                )
            }
            TextButton(onClick = onLog) { Text(if (build) "+1" else "Resisted", color = P.c.accent) }
        }
        if (build) { Spacer(Modifier.height(8.dp)); LinearBar(done.toFloat() / h.dailyTarget.coerceAtLeast(1), P.c.success, 4.dp) }
    }
}

// ---------------------------------------------------------------- Task detail

@Composable
fun TaskDetailScreen(id: Long) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val task by repo.dao.taskFlow(id).collectAsState(initial = null)
    var dialog by remember { mutableStateOf<String?>(null) }
    var alternatives by remember { mutableStateOf<List<TaskTemplate>>(emptyList()) }
    val t = task
    if (t == null) { Screen("Task", nav::pop) { block { Empty("This task no longer exists.") } }; return }
    val trait = Trait.of(t.trait)
    val category = runCatching { Category.valueOf(t.category) }.getOrNull()

    Screen(t.title, nav::pop) {
        block {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                category?.let { Pill(it.label, P.c.accent) }
                trait?.let { Pill(it.label, P.c.success) }
                if (t.status == "DONE") Pill("Completed", P.c.success)
                if (t.status == "SKIPPED") Pill("Skipped", P.c.warning)
            }
        }
        block {
            ModeCard {
                Label("What to do"); Spacer(Modifier.height(6.dp))
                Text(t.what, style = MaterialTheme.typography.bodyLarge, color = P.c.text)
            }
        }
        block {
            ModeCard {
                Label("Why it's recommended"); Spacer(Modifier.height(6.dp))
                Text(t.why, style = MaterialTheme.typography.bodyMedium, color = P.c.text)
                if (trait != null) { Spacer(Modifier.height(8.dp)); Text("Supports: ${trait.label}", style = MaterialTheme.typography.bodySmall, color = P.c.accent) }
            }
        }
        if (t.how.isNotBlank()) block {
            ModeCard {
                Label("How to complete it"); Spacer(Modifier.height(6.dp))
                Text(t.how, style = MaterialTheme.typography.bodyMedium, color = P.c.text)
            }
        }
        block {
            ModeCard {
                InfoRow("Scheduled", Settings.fmtTime(t.timeMinutes) + " · " + (runCatching { Slot.valueOf(t.slot).label }.getOrDefault(t.slot)))
                InfoRow("Estimated duration", "${t.minutes} min")
            }
        }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (t.tool.isNotBlank() && t.status != "DONE") PrimaryButton("Start guided session", Modifier.fillMaxWidth()) { nav.openTool(t.tool, t.id) }
                if (t.status == "DONE") SecondaryButton("Mark as not done", Modifier.fillMaxWidth()) { scope.launch { repo.setTaskStatus(t.id, "PENDING") } }
                else (if (t.tool.isBlank()) PrimaryButton("Mark complete", Modifier.fillMaxWidth()) { scope.launch { repo.setTaskStatus(t.id, "DONE"); nav.pop() } }
                else SecondaryButton("Mark complete without session", Modifier.fillMaxWidth()) { scope.launch { repo.setTaskStatus(t.id, "DONE"); nav.pop() } })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(if (t.status == "SKIPPED") "Unskip" else "Skip", Modifier.weight(1f)) {
                        scope.launch { repo.setTaskStatus(t.id, if (t.status == "SKIPPED") "PENDING" else "SKIPPED"); if (t.status != "SKIPPED") nav.pop() }
                    }
                    SecondaryButton("Reschedule", Modifier.weight(1f)) { dialog = "reschedule" }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Replace", Modifier.weight(1f)) { scope.launch { alternatives = repo.alternativesFor(t); dialog = "replace" } }
                    SecondaryButton("Edit", Modifier.weight(1f)) { dialog = "edit" }
                }
                TextButton(onClick = { dialog = "delete" }, modifier = Modifier.fillMaxWidth()) { Text("Remove from routine", color = P.c.error) }
            }
        }
    }

    when (dialog) {
        "reschedule" -> RescheduleDialog(t, onDismiss = { dialog = null }) { day, slot, time ->
            scope.launch { repo.reschedule(t.id, day, slot, time); dialog = null; nav.pop() }
        }
        "replace" -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = P.c.card,
            title = { Text("Replace with…", color = P.c.text) },
            text = {
                if (alternatives.isEmpty()) Text("No suitable alternatives right now.", color = P.c.text2)
                else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 420.dp)) {
                    items(alternatives, key = { it.id }) { a ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, P.c.border, RoundedCornerShape(12.dp))
                                .clickable { scope.launch { repo.replaceTask(t.id, a); dialog = null } }.padding(12.dp),
                        ) {
                            Text(a.title, style = MaterialTheme.typography.titleSmall, color = P.c.text)
                            Text("${a.minutes} min · ${a.trait.short} · ${a.category.label}", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close", color = P.c.text2) } },
        )
        "edit" -> EditTaskDialog(t, onDismiss = { dialog = null }) { updated -> scope.launch { repo.updateTask(updated); dialog = null } }
        "delete" -> ConfirmDialog(
            "Remove task?", if (t.custom) "This task will be deleted." else "It will be removed from today and suggested less often.", "Remove", danger = true,
            onDismiss = { dialog = null },
        ) { scope.launch { repo.deleteTask(t); dialog = null; nav.pop() } }
    }
}

@Composable
private fun RescheduleDialog(t: TaskEntity, onDismiss: () -> Unit, onSave: (Long, Slot, Int) -> Unit) {
    val today = Clock.todayEpoch()
    var day by remember { mutableLongStateOf(t.epochDay.coerceAtLeast(today)) }
    var slot by remember { mutableStateOf(runCatching { Slot.valueOf(t.slot) }.getOrDefault(Slot.MORNING)) }
    var time by remember { mutableIntStateOf(t.timeMinutes) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = P.c.card,
        title = { Text("Reschedule", color = P.c.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectChip("Today", day == today) { day = today }
                    SelectChip("Tomorrow", day == today + 1) { day = today + 1 }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in Slot.entries) SelectChip(s.label, s == slot) { slot = s }
                }
                TimeField("Time", time) { time = it }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(day, slot, time) }) { Text("Save", color = P.c.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = P.c.text2) } },
    )
}

@Composable
private fun EditTaskDialog(t: TaskEntity, onDismiss: () -> Unit, onSave: (TaskEntity) -> Unit) {
    var title by remember { mutableStateOf(t.title) }
    var minutes by remember { mutableStateOf(t.minutes.toString()) }
    var how by remember { mutableStateOf(t.how) }
    val valid = title.isNotBlank() && (minutes.toIntOrNull() ?: 0) in 1..600
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = P.c.card,
        title = { Text("Edit task", color = P.c.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ModeTextField(title, { title = it.take(80) }, "Title", singleLine = true)
                ModeTextField(minutes, { minutes = it.filter(Char::isDigit).take(3) }, "Minutes", singleLine = true)
                ModeTextField(how, { how = it.take(500) }, "How / notes", minLines = 2)
                if (!valid) Text("Enter a title and 1–600 minutes.", color = P.c.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onSave(t.copy(title = title.trim(), minutes = minutes.toInt(), how = how.trim())) }) { Text("Save", color = if (valid) P.c.accent else P.c.text2) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = P.c.text2) } },
    )
}

// ---------------------------------------------------------------- Add task

@Composable
fun AddTaskScreen(day: Long) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var slot by remember { mutableStateOf(Slot.MORNING) }
    var time by remember { mutableIntStateOf(9 * 60) }
    var minutes by remember { mutableIntStateOf(15) }
    var trait by remember { mutableStateOf(Trait.DISCIPLINE) }
    var onDay by remember { mutableLongStateOf(day) }
    Screen("Add task", nav::pop) {
        block { ModeTextField(title, { title = it.take(80) }, "What do you want to do?", singleLine = true) }
        block { ModeTextField(notes, { notes = it.take(500) }, "Notes (optional)", minLines = 2) }
        block {
            Label("Day"); Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip("Today", onDay == day) { onDay = day }
                SelectChip("Tomorrow", onDay == day + 1) { onDay = day + 1 }
            }
        }
        block {
            Label("Part of the day"); Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in Slot.entries) SelectChip(s.label, s == slot) {
                    slot = s
                    time = when (s) { Slot.MORNING -> 8 * 60; Slot.AFTERNOON -> 13 * 60; Slot.EVENING -> 18 * 60; Slot.NIGHT -> 21 * 60 + 30 }
                }
            }
        }
        block { TimeField("Time", time, Modifier.fillMaxWidth()) { time = it } }
        block {
            Label("Duration"); Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in listOf(5, 10, 15, 20, 30, 45, 60, 90)) SelectChip("$m min", m == minutes) { minutes = m }
            }
        }
        block { Label("Supports"); Spacer(Modifier.height(8.dp)); TraitChips(trait) { trait = it } }
        block {
            PrimaryButton("Add to routine", Modifier.fillMaxWidth(), enabled = title.isNotBlank()) {
                scope.launch { repo.addCustomTask(onDay, title.trim(), notes.trim(), slot, time, minutes, trait); nav.pop() }
            }
        }
    }
}

// ---------------------------------------------------------------- Check-in

@Composable
fun CheckInScreen(kind: String) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var mood by remember { mutableIntStateOf(0) }
    var energy by remember { mutableIntStateOf(0) }
    var sleep by remember { mutableIntStateOf(0) }
    var hours by remember { mutableFloatStateOf(0f) }
    var stress by remember { mutableIntStateOf(0) }
    var focus by remember { mutableIntStateOf(0) }
    var motivation by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }
    val morning = kind == "MORNING"
    val valid = mood > 0 && energy > 0 && stress > 0 && focus > 0 && motivation > 0 && (!morning || sleep > 0)
    val title = when (kind) { "MORNING" -> "Morning check-in"; "EVENING" -> "Evening check-in"; else -> "Check-in" }

    Screen(title, nav::pop) {
        block { Text("Honest answers help MODE adjust your routine. There are no wrong answers.", style = MaterialTheme.typography.bodyMedium, color = P.c.text2) }
        if (morning) {
            block { ModeCard { RatingRow("Sleep quality", sleep, "Very poor", "Excellent") { sleep = it } } }
            block {
                ModeCard {
                    Text("Hours slept", style = MaterialTheme.typography.titleSmall, color = P.c.text)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (h in listOf(4f, 5f, 6f, 7f, 8f, 9f, 10f)) SelectChip(if (h == 4f) "≤4" else if (h == 10f) "10+" else h.toInt().toString(), hours == h) { hours = h }
                    }
                }
            }
        }
        block { ModeCard { RatingRow("Mood", mood, "Very low", "Very good") { mood = it } } }
        block { ModeCard { RatingRow("Energy", energy, "Drained", "Energised") { energy = it } } }
        block { ModeCard { RatingRow("Stress", stress, "Calm", "Very stressed", P.c.warning) { stress = it } } }
        block { ModeCard { RatingRow("Concentration", focus, "Scattered", "Sharp") { focus = it } } }
        block { ModeCard { RatingRow("Motivation", motivation, "None", "Driven") { motivation = it } } }
        block { ModeTextField(note, { note = it.take(500) }, "Anything on your mind? (optional)", minLines = 2) }
        block {
            PrimaryButton("Save check-in", Modifier.fillMaxWidth(), enabled = valid) {
                scope.launch {
                    repo.addCheckIn(
                        CheckInEntity(
                            epochDay = Clock.todayEpoch(), timestamp = Clock.now(), kind = kind, mood = mood, energy = energy,
                            sleep = if (morning) sleep else 0, stress = stress, focus = focus, motivation = motivation, sleepHours = hours, note = note.trim(),
                        )
                    )
                    nav.pop()
                }
            }
            if (!valid) { Spacer(Modifier.height(6.dp)); Text("Answer each rating to save.", style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
        }
    }
}
