package com.infinitydesigners.mode.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.infinitydesigners.mode.data.*
import com.infinitydesigners.mode.engine.Substitutions
import com.infinitydesigners.mode.engine.Trait
import com.infinitydesigners.mode.ui.LocalNav
import com.infinitydesigners.mode.ui.LocalRepo
import com.infinitydesigners.mode.ui.Route
import com.infinitydesigners.mode.ui.components.*
import com.infinitydesigners.mode.ui.theme.P
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

/** Pure consistency calculation. Reduce-habits count a day as met when slips stay within the limit. */
fun habitStats(h: HabitEntity, logs: List<HabitLogEntity>, today: Long): HabitStats {
    val byDay = logs.filter { it.habitId == h.id }.groupBy { it.epochDay }
    fun dayOf(d: Long): HabitDay {
        val l = byDay[d] ?: emptyList()
        return HabitDay(l.filter { it.type == "DONE" }.sumOf { it.amount }, l.filter { it.type == "SLIP" }.sumOf { it.amount }, l.count { it.type == "URGE" }, l.count { it.type == "RESISTED" })
    }
    fun met(d: Long): Boolean = dayOf(d).let { if (h.kind == "BUILD") it.done >= h.dailyTarget else it.slips <= h.dailyTarget }
    val start = h.createdEpochDay
    val days = (maxOf(start, today - 29)..today).associateWith { d -> met(d) }
    val window = days.keys.filter { it < today || met(today) }
    val consistency = if (window.isEmpty()) 0 else (window.count { days[it] == true } * 100 / window.size)
    val weekStart = Clock.weekStart(today)
    return HabitStats(
        habit = h, today = dayOf(today), metToday = met(today),
        last7Met = ((today - 6)..today).count { it >= start && met(it) },
        weekMet = (weekStart..today).count { it >= start && met(it) },
        consistency30 = consistency, days = days,
    )
}

@Composable
fun HabitsScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val today = remember { Clock.todayEpoch() }
    val habits by repo.dao.habitsFlow().collectAsState(initial = emptyList())
    val logs by repo.dao.habitLogsSinceFlow(today - 40).collectAsState(initial = emptyList())
    Screen("Habits", nav::pop, actions = { TextButton(onClick = { nav.push(Route.HabitEdit(null)) }) { Text("Add", color = P.c.accent) } }) {
        block { Text("Build helpful habits and reduce unwanted ones. Targets are flexible: progress counts, not perfection.", style = MaterialTheme.typography.bodyMedium, color = P.c.text2) }
        if (habits.isEmpty()) block {
            Empty("No habits yet.")
            PrimaryButton("Add your first habit", Modifier.fillMaxWidth()) { nav.push(Route.HabitEdit(null)) }
        }
        for (h in habits) block(key = h.id) {
            val st = habitStats(h, logs, today)
            ModeCard(onClick = { nav.push(Route.HabitDetail(h.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(h.name, style = MaterialTheme.typography.titleMedium, color = P.c.text)
                        Text(
                            if (h.kind == "BUILD") "${st.weekMet} of ${h.weeklyTarget} days this week" else "Within limit ${st.last7Met} of last 7 days",
                            style = MaterialTheme.typography.bodySmall, color = P.c.text2,
                        )
                    }
                    Pill(if (h.kind == "BUILD") "Build" else "Reduce", if (h.kind == "BUILD") P.c.success else P.c.warning)
                }
                Spacer(Modifier.height(12.dp))
                DayDots(st.days, today)
            }
        }
    }
}

@Composable
private fun DayDots(days: Map<Long, Boolean>, today: Long, count: Int = 14) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        for (d in (today - count + 1)..today) {
            val v = days[d]
            Box(
                Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(3.dp))
                    .background(
                        when (v) { true -> P.c.success; false -> if (d == today) P.c.border else P.c.border.copy(alpha = 0.9f); null -> P.c.bg2 },
                    ),
            )
        }
    }
}

@Composable
fun HabitDetailScreen(id: Long) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val today = remember { Clock.todayEpoch() }
    val habit by repo.dao.habitFlow(id).collectAsState(initial = null)
    val logs by repo.dao.logsForHabitFlow(id).collectAsState(initial = emptyList())
    var logType by remember { mutableStateOf<String?>(null) }
    val h = habit
    if (h == null) { Screen("Habit", nav::pop) { block { Empty("Loading…") } }; return }
    val st = habitStats(h, logs, today)
    val build = h.kind == "BUILD"
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    Screen(h.name, nav::pop, actions = { TextButton(onClick = { nav.push(Route.HabitEdit(h.id)) }) { Text("Edit", color = P.c.accent) } }) {
        block {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(if (build) "${st.today.done}/${h.dailyTarget}" else "${st.today.slips}/${h.dailyTarget}", if (build) "Today" else "Today (limit)", Modifier.weight(1f))
                StatTile("${st.weekMet}/${h.weeklyTarget}", "Days this week", Modifier.weight(1f))
                StatTile("${st.consistency30}%", "30-day consistency", Modifier.weight(1f))
            }
        }
        block { ModeCard { Label("Last 30 days"); Spacer(Modifier.height(10.dp)); DayDots(st.days, today, 30) } }
        if (build) block {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Log +1 ${h.unit}", Modifier.weight(1f)) { haptic(); scope.launch { repo.logHabit(h.id, "DONE") } }
                SecondaryButton("Undo", Modifier.weight(1f), enabled = st.today.done > 0) { scope.launch { repo.undoLastHabitLog(h.id, "DONE") } }
            }
        } else {
            block {
                Text("Log honestly — every entry is information, not a failure.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Urge resisted", Modifier.weight(1f)) { logType = "RESISTED" }
                    SecondaryButton("Had an urge", Modifier.weight(1f)) { logType = "URGE" }
                }
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Log a slip", Modifier.fillMaxWidth()) { logType = "SLIP" }
            }
            block {
                ModeCard {
                    Label("Try instead")
                    Spacer(Modifier.height(6.dp))
                    if (h.replacement.isNotBlank()) Bullet(h.replacement)
                    for (s in Substitutions.suggest(h.name).take(4)) Bullet(s)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { nav.push(Route.Breathing("sigh")) }) { Text("Ride out an urge with breathing", color = P.c.accent) }
                }
            }
            val triggers = logs.filter { it.trigger.isNotBlank() }.groupBy { it.trigger }.mapValues { it.value.size }.entries.sortedByDescending { it.value }
            if (triggers.isNotEmpty()) block {
                ModeCard {
                    Label("Your common triggers")
                    Spacer(Modifier.height(6.dp))
                    for ((t, n) in triggers.take(5)) InfoRow(t, "$n×")
                }
            }
        }
        block { Label("History") }
        if (logs.isEmpty()) block { Empty("Nothing logged yet.") }
        for (l in logs.take(40)) block(key = l.id) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (l.type) { "DONE" -> "Done ×${l.amount}"; "SLIP" -> "Slip"; "URGE" -> "Urge"; else -> "Resisted" } + if (l.trigger.isNotBlank()) " · ${l.trigger}" else "",
                    style = MaterialTheme.typography.bodyMedium, color = P.c.text, modifier = Modifier.weight(1f),
                )
                Text(fmt.format(Date(l.timestamp)), style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                TextButton(onClick = { scope.launch { repo.dao.deleteHabitLog(l) } }) { Text("×", color = P.c.text2) }
            }
        }
    }

    logType?.let { type ->
        var trigger by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { logType = null }, containerColor = P.c.card,
            title = { Text(when (type) { "SLIP" -> "Log a slip"; "URGE" -> "Log an urge"; else -> "Urge resisted" }, color = P.c.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (type == "SLIP") Text("That's okay. Noticing what led to it is how habits change.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    if (type == "RESISTED") Text("Well done. Each urge you ride out weakens the habit.", style = MaterialTheme.typography.bodySmall, color = P.c.success)
                    Text("What triggered it?", style = MaterialTheme.typography.titleSmall, color = P.c.text)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (t in Substitutions.triggers) SelectChip(t, trigger == t) { trigger = if (trigger == t) "" else t }
                    }
                    ModeTextField(note, { note = it.take(200) }, "Note (optional)", singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { scope.launch { repo.logHabit(h.id, type, 1, trigger, note.trim()) }; logType = null }) { Text("Save", color = P.c.accent) } },
            dismissButton = { TextButton(onClick = { logType = null }) { Text("Cancel", color = P.c.text2) } },
        )
    }
}

@Composable
fun HabitEditScreen(id: Long?) {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(id == null) }
    var existing by remember { mutableStateOf<HabitEntity?>(null) }
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("BUILD") }
    var daily by remember { mutableStateOf("1") }
    var weekly by remember { mutableIntStateOf(5) }
    var unit by remember { mutableStateOf("times") }
    var reminderOn by remember { mutableStateOf(false) }
    var reminder by remember { mutableIntStateOf(9 * 60) }
    var replacement by remember { mutableStateOf("") }
    var trait by remember { mutableStateOf(Trait.DISCIPLINE) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (id != null) repo.dao.habit(id)?.let { h ->
            existing = h; name = h.name; kind = h.kind; daily = h.dailyTarget.toString(); weekly = h.weeklyTarget; unit = h.unit
            reminderOn = h.reminderMinutes >= 0; if (h.reminderMinutes >= 0) reminder = h.reminderMinutes
            replacement = h.replacement; trait = Trait.of(h.trait) ?: Trait.DISCIPLINE
        }
        loaded = true
    }
    val dailyN = daily.toIntOrNull()
    val valid = name.isNotBlank() && dailyN != null && (if (kind == "BUILD") dailyN in 1..100 else dailyN in 0..100)

    Screen(if (id == null) "New habit" else "Edit habit", nav::pop) {
        if (!loaded) { block { Empty("Loading…") }; return@Screen }
        block {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip("Build a habit", kind == "BUILD", Modifier.weight(1f)) { kind = "BUILD"; if (daily == "0") daily = "1" }
                SelectChip("Reduce a habit", kind == "REDUCE", Modifier.weight(1f)) { kind = "REDUCE" }
            }
        }
        block { ModeTextField(name, { name = it.take(60) }, if (kind == "BUILD") "Habit (e.g. Read, Drink water)" else "Habit to reduce (e.g. Smoking, Scrolling)", singleLine = true) }
        block {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ModeTextField(daily, { daily = it.filter(Char::isDigit).take(3) }, if (kind == "BUILD") "Daily target" else "Daily limit (0 = none)", Modifier.weight(1f), singleLine = true)
                ModeTextField(unit, { unit = it.take(20) }, "Unit", Modifier.weight(1f), singleLine = true)
            }
            if (kind == "REDUCE") { Spacer(Modifier.height(6.dp)); Text("Tip: start with a limit slightly below your current amount and lower it gradually.", style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
        }
        block {
            Label("Weekly goal — days per week"); Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (d in 1..7) SelectChip("$d", d == weekly, Modifier.weight(1f)) { weekly = d } }
        }
        if (kind == "REDUCE" || name.isNotBlank()) block {
            ModeTextField(replacement, { replacement = it.take(100) }, "Replacement action (what to do instead)", singleLine = true)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (s in Substitutions.suggest(name).take(4)) SelectChip(s, replacement == s) { replacement = s }
            }
        }
        block { Label("Supports"); Spacer(Modifier.height(8.dp)); TraitChips(trait) { trait = it } }
        block {
            ModeCard(padding = 12.dp) {
                SwitchRow("Daily reminder", "A gentle nudge at a time you choose", reminderOn) { reminderOn = it }
                if (reminderOn) TimeField("Reminder time", reminder, Modifier.fillMaxWidth()) { reminder = it }
            }
        }
        block {
            PrimaryButton("Save habit", Modifier.fillMaxWidth(), enabled = valid) {
                scope.launch {
                    val base = existing ?: HabitEntity(
                        name = "", kind = kind, dailyTarget = 1, weeklyTarget = 5, unit = "", trait = trait.name,
                        createdAt = Clock.now(), createdEpochDay = Clock.todayEpoch(),
                    )
                    repo.saveHabit(
                        base.copy(
                            name = name.trim(), kind = kind, dailyTarget = dailyN!!, weeklyTarget = weekly, unit = unit.trim().ifBlank { "times" },
                            reminderMinutes = if (reminderOn) reminder else -1, replacement = replacement.trim(), trait = trait.name,
                        )
                    )
                    nav.pop()
                }
            }
            if (!valid && name.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text("Enter a valid daily number.", style = MaterialTheme.typography.bodySmall, color = P.c.error) }
        }
        if (id != null) block {
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Delete habit", color = P.c.error) }
        }
    }
    if (confirmDelete && id != null) ConfirmDialog("Delete habit?", "The habit and all its history will be deleted. To keep the history, you can stop tracking it instead.", "Delete", true, { confirmDelete = false }) {
        scope.launch { repo.deleteHabit(id); confirmDelete = false; nav.pop(); nav.pop() }
    }
}

@Suppress("unused")
private fun dayLabel(d: Long): String = LocalDate.ofEpochDay(d).dayOfMonth.toString()
