package com.infinitygroup.discipline.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.infinitygroup.discipline.core.*
import com.infinitygroup.discipline.data.*
import com.infinitygroup.discipline.ui.*
import com.infinitygroup.discipline.ui.components.*
import com.infinitygroup.discipline.ui.theme.LocalPalette
import java.time.Instant
import java.time.LocalDate
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import java.time.LocalTime
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.res.stringArrayResource
import com.infinitygroup.discipline.R
import kotlinx.coroutines.delay

/** The current instant, refreshed while the screen is visible. */
@Composable
fun rememberNow(everyMillis: Long = 20_000): Instant {
    val now by produceState(Instant.now(), everyMillis) {
        while (true) { delay(everyMillis); value = Instant.now() }
    }
    return now
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(go: (String) -> Unit) {
    val vm = infinityViewModel(::TodayViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val chosen by vm.chosenDate.collectAsStateWithLifecycle()
    val date = chosen ?: snap.today
    val now = rememberNow()
    var openHabit by rememberSaveable { mutableStateOf<Long?>(null) }
    var quickAdd by rememberSaveable { mutableStateOf(false) }
    var addPriority by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Page(
            if (snap.profile.name.isBlank()) greeting() else stringResource(R.string.x_x, greeting(), snap.profile.name),
            bottomSpace = 96.dp,
        ) {
            DateBar(date, snap) { vm.choose(it, snap.today) }
            ScoreCard(snap, date)
            if (date == snap.today) {
                val quotes = stringArrayResource(R.array.daily_statements)
                Muted(quotes[(date.toEpochDay() % quotes.size).toInt()])
            }
            Priorities(tasks.orEmpty(), vm, onAdd = { addPriority = true })
            if (date == snap.today) NextUp(snap) { openHabit = it }
            HabitChecklist(snap, date, onQuick = { habit, log -> vm.record(habit, date, log) }, onOpen = { openHabit = it }) { go("habit-edit/0") }
            if (date == snap.today) {
                RecoveryCard(snap, now, go)
                SmallSummaries(snap, now, go) { openHabit = it }
            }
        }
        FloatingActionButton(
            { quickAdd = true }, Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = LocalPalette.current.accent, contentColor = LocalPalette.current.onAccent,
        ) { Icon(Icons.Outlined.Add, stringResource(R.string.quick_add)) }
    }

    openHabit?.let { id ->
        snap.habits.firstOrNull { it.id == id }?.let { habit ->
            HabitSheet(snap, habit, date, onSave = { vm.record(habit, date, it); openHabit = null }, go = { openHabit = null; go(it) }) { openHabit = null }
        }
    }
    if (quickAdd) ModalBottomSheet({ quickAdd = false }, containerColor = LocalPalette.current.surface) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            fun leave(route: String) { quickAdd = false; go(route) }
            if (tasks.orEmpty().size < TodayViewModel.MAX_PRIORITIES) LinkRow(stringResource(R.string.add_a_priority), icon = Icons.Outlined.TaskAlt) { quickAdd = false; addPriority = true }
            LinkRow(stringResource(R.string.new_habit), icon = Icons.Outlined.Checklist) { leave("habit-edit/0") }
            LinkRow(stringResource(R.string.new_goal), icon = Icons.Outlined.Flag) { leave("goal-edit/0") }
            LinkRow(stringResource(R.string.manage_an_urge), icon = Icons.Outlined.SelfImprovement) { leave("urge") }
            LinkRow(stringResource(R.string.recovery_trackers), icon = Icons.Outlined.Shield) { leave("recovery") }
        }
    }
    if (addPriority) TextDialog(stringResource(R.string.add_a_priority), stringResource(R.string.what_must_get_done), "", { addPriority = false }) { vm.addTask(it, date) }
}

@Composable
private fun greeting(): String = when (LocalTime.now().hour) {
    in 4..11 -> stringResource(R.string.good_morning)
    in 12..16 -> stringResource(R.string.good_afternoon)
    else -> stringResource(R.string.good_evening)
}

@Composable
private fun DateBar(date: LocalDate, snap: Snapshot, onChoose: (LocalDate) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(longDate(date), style = MaterialTheme.typography.bodyLarge)
            val left = Insights.daysLeftInYear(date)
            Muted(
                if (date != snap.today) stringResource(R.string.you_are_viewing_an_earlier_day)
                else if (left == 1) stringResource(R.string.n1_day_left_in_x, date.year) else stringResource(R.string.x_days_left_in_x, left, date.year)
            )
        }
        IconButton({ onChoose(date.minusDays(1)) }, enabled = date > snap.profile.createdOn) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, stringResource(R.string.previous_day))
        }
        IconButton({ onChoose(date.plusDays(1)) }, enabled = date < snap.today) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(R.string.next_day))
        }
    }
}

@Composable
private fun ScoreCard(snap: Snapshot, date: LocalDate) {
    val p = LocalPalette.current
    val score = snap.score(date).score
    val provisional = date == snap.today
    Panel(padding = PaddingValues(20.dp)) {
        Text(stringResource(R.string.daily_discipline), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(((score ?: 0.0) / 100).toFloat(), 136.dp, stroke = 6.dp) {
                if (score == null) Text(stringResource(R.string.no_score), color = p.muted)
                else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${score.roundToInt()}", style = MaterialTheme.typography.displayMedium)
                    Text(stringResource(R.string.of_100), color = p.muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (score != null) Column {
                    // A rating on a day that has barely begun would read as a verdict, so it waits for the final score.
                    Text(if (provisional) stringResource(R.string.in_progress) else ScoringEngine.rating(score).label(), style = MaterialTheme.typography.titleMedium, color = p.accent)
                    Text(if (provisional) stringResource(R.string.final_after_midnight) else stringResource(R.string.final_score), color = p.muted, style = MaterialTheme.typography.bodySmall)
                }
                Stat(snap.weekAverage?.let { "${it.roundToInt()}%" } ?: "–", stringResource(R.string.n7_day_average))
                Stat(dayCount(snap.consistency.current), stringResource(R.string.streak_at_70_or_above))
            }
        }
    }
}

@Composable
private fun Priorities(tasks: List<Task>, vm: TodayViewModel, onAdd: () -> Unit) {
    val p = LocalPalette.current
    var editing by remember { mutableStateOf<Task?>(null) }
    SectionTitle(stringResource(R.string.top_three_priorities), if (tasks.size < TodayViewModel.MAX_PRIORITIES && tasks.isNotEmpty()) stringResource(R.string.add) else null, onAdd)
    if (tasks.isEmpty()) EmptyState(stringResource(R.string.nothing_set_yet), stringResource(R.string.choose_up_to_three_things_that), stringResource(R.string.add_a_priority), onAdd)
    else Panel(padding = PaddingValues(vertical = 6.dp, horizontal = 8.dp)) {
        tasks.forEach { task ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(task.completedAt != null, { vm.toggle(task) }, Modifier.semantics { contentDescription = task.title })
                Text(
                    task.title, Modifier.weight(1f).clickable { editing = task }.padding(vertical = 12.dp),
                    color = if (task.completedAt != null) p.muted else p.text,
                    textDecoration = if (task.completedAt != null) TextDecoration.LineThrough else null,
                )
            }
        }
    }
    editing?.let { task ->
        TextDialog(stringResource(R.string.edit_priority), stringResource(R.string.priority), task.title, { editing = null }, onDelete = { vm.delete(task) }) { vm.rename(task, it) }
    }
}

@Composable
fun TextDialog(title: String, label: String, initial: String, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Field(label, text) { text = it.take(120) } },
        confirmButton = { TextButton({ onSave(text); onDismiss() }, enabled = text.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton({ onDelete(); onDismiss() }) { Text(stringResource(R.string.delete), color = LocalPalette.current.negative) }
                TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun NextUp(snap: Snapshot, onOpen: (Long) -> Unit) {
    val minute = LocalTime.now().let { it.hour * 60 + it.minute }
    val next = snap.activeHabits
        .filter { h -> h.reminderMinute?.let { it >= minute } == true && snap.evaluator.status(h, snap.today) in listOf(HabitStatus.PENDING, HabitStatus.PARTIAL) }
        .minByOrNull { it.reminderMinute!! } ?: return
    Panel(onClick = { onOpen(next.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Muted(stringResource(R.string.up_next))
                Text(next.name, style = MaterialTheme.typography.titleMedium)
            }
            Text(clock(next.reminderMinute!!), style = MaterialTheme.typography.titleLarge, color = LocalPalette.current.accent)
        }
    }
}

@Composable
private fun HabitChecklist(snap: Snapshot, date: LocalDate, onQuick: (Habit, HabitLog?) -> Unit, onOpen: (Long) -> Unit, onNew: () -> Unit) {
    val due = snap.habits.filter { snap.evaluator.status(it, date) != HabitStatus.NOT_SCHEDULED }
    SectionTitle(stringResource(R.string.habits))
    if (due.isEmpty()) return EmptyState(stringResource(R.string.no_habits_scheduled), stringResource(R.string.days_without_scheduled_habits_have_no), stringResource(R.string.new_habit), onNew)
    Panel(padding = PaddingValues(vertical = 6.dp)) {
        due.forEach { habit -> HabitRow(snap, habit, date, onQuick, onOpen) }
    }
}

@Composable
private fun HabitRow(snap: Snapshot, habit: Habit, date: LocalDate, onQuick: (Habit, HabitLog?) -> Unit, onOpen: (Long) -> Unit) {
    val p = LocalPalette.current
    val rule = snap.evaluator.rule(habit, date) ?: return
    val log = snap.evaluator.log(habit.id, date)
    val status = snap.evaluator.status(habit, date)
    val done = snap.evaluator.completion(habit, date).toFloat()
    val measured = rule.type.hasTarget && !rule.recoveryDay
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(habit.id) }.heightIn(min = 64.dp).padding(start = 18.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(habitIcon(habit.icon), null, Modifier.size(22.dp), tint = p.tones[habit.colour % p.tones.size])
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(habit.name, style = MaterialTheme.typography.bodyLarge)
            val line = when {
                status == HabitStatus.EXCUSED -> stringResource(R.string.excused_x, log?.excuseReason.orEmpty())
                status == HabitStatus.MISSED -> stringResource(R.string.missed)
                rule.recoveryDay -> stringResource(R.string.planned_recovery_day)
                measured && log?.value != null -> stringResource(R.string.x_of_x_x, number(log.value), number(rule.target ?: 0.0), habit.unit)
                rule.type == MeasurementType.MAXIMUM -> stringResource(R.string.up_to_x_x, number(rule.target ?: 0.0), habit.unit)
                measured -> stringResource(R.string.target_x_x, number(rule.target ?: 0.0), habit.unit)
                rule.type == MeasurementType.AVOIDANCE && status == HabitStatus.PENDING -> stringResource(R.string.confirm_at_the_end_of_the)
                else -> if (rule.weight == 1) stringResource(R.string.n1_point) else stringResource(R.string.x_points, rule.weight)
            }
            Text(line, color = p.muted, style = MaterialTheme.typography.bodySmall)
        }
        if (measured) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { onOpen(habit.id) }, Alignment.Center) {
                Ring(done, 34.dp, stroke = 3.dp, color = if (done >= 1f) p.success else p.accent) {
                    if (done >= 1f) Icon(Icons.Outlined.Check, stringResource(R.string.completed), Modifier.size(18.dp), tint = p.success)
                    else Icon(Icons.Outlined.Edit, stringResource(R.string.enter_value_for_x, habit.name), Modifier.size(14.dp), tint = p.muted)
                }
            }
        } else {
            val on = status == HabitStatus.COMPLETED
            IconButton({ onQuick(habit, if (on) null else HabitLog(habit.id, date, confirmed = true)) }) {
                Icon(
                    if (on) Icons.Outlined.CheckCircle else if (status == HabitStatus.MISSED) Icons.Outlined.RemoveCircleOutline else Icons.Outlined.RadioButtonUnchecked,
                    if (on) stringResource(R.string.undo_x, habit.name) else stringResource(R.string.complete_x, habit.name),
                    Modifier.size(28.dp), tint = if (on) p.success else p.muted,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HabitSheet(snap: Snapshot, habit: Habit, date: LocalDate, onSave: (HabitLog?) -> Unit, go: (String) -> Unit, onDismiss: () -> Unit) {
    val rule = snap.evaluator.rule(habit, date) ?: return
    val log = snap.evaluator.log(habit.id, date)
    val tracker = snap.trackers.firstOrNull { it.linkedHabitId == habit.id }
    var value by rememberSaveable { mutableStateOf(log?.value?.let(::number).orEmpty()) }
    var excusing by rememberSaveable { mutableStateOf(false) }
    var reason by rememberSaveable { mutableStateOf(log?.excuseReason.orEmpty()) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = LocalPalette.current.surface) {
        Column(
            Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(habit.name, style = MaterialTheme.typography.headlineSmall)
            Muted(stringResource(R.string.x_x, shortDate(date), snap.evaluator.status(habit, date).label()))
            if (habit.description.isNotBlank()) Muted(habit.description)
            if (excusing) {
                Muted(stringResource(R.string.excused_days_are_left_out_of))
                Field(stringResource(R.string.reason), reason) { reason = it.take(120) }
                MainButton(stringResource(R.string.mark_as_excused), enabled = reason.isNotBlank()) {
                    onSave(HabitLog(habit.id, date, excused = true, excuseReason = reason.trim()))
                }
                SideButton(stringResource(R.string.back)) { excusing = false }
            } else {
                if (rule.type.hasTarget && !rule.recoveryDay) {
                    val parsed = parseNumber(value)
                    Field(
                        if (rule.type == MeasurementType.MAXIMUM) stringResource(R.string.actual_amount) else stringResource(R.string.amount_completed), value,
                        suffix = habit.unit, keyboard = KeyboardType.Decimal,
                        error = if (value.isNotBlank() && parsed == null) stringResource(R.string.enter_a_number_such_as_90) else null,
                    ) { value = it }
                    MainButton(stringResource(R.string.save), enabled = parsed != null) { onSave(HabitLog(habit.id, date, value = parsed)) }
                } else {
                    if (rule.recoveryDay) Muted(stringResource(R.string.today_is_planned_recovery_complete_your))
                    MainButton(if (rule.type == MeasurementType.AVOIDANCE) stringResource(R.string.confirm_a_successful_day) else stringResource(R.string.mark_as_completed)) {
                        onSave(HabitLog(habit.id, date, confirmed = true))
                    }
                }
                if (tracker != null) SideButton(stringResource(R.string.record_a_setback)) { go("setback/${tracker.id}") }
                else SideButton(stringResource(R.string.mark_as_missed)) { onSave(HabitLog(habit.id, date, missed = true)) }
                SideButton(stringResource(R.string.excuse_this_day)) { excusing = true }
                if (log != null) SideButton(stringResource(R.string.clear_this_entry)) { onSave(null) }
                TextButton({ go("habit/${habit.id}") }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.view_history)) }
            }
        }
    }
}

@Composable
private fun RecoveryCard(snap: Snapshot, now: Instant, go: (String) -> Unit) {
    val p = LocalPalette.current
    SectionTitle(stringResource(R.string.recovery), stringResource(R.string.open)) { go("recovery") }
    Panel {
        if (snap.activeTrackers.isEmpty()) Muted(stringResource(R.string.track_something_you_want_to_leave))
        snap.activeTrackers.forEach { tracker ->
            Row(
                Modifier.fillMaxWidth().clickable { go("tracker/${tracker.id}") }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tracker.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(dayCount(snap.stats(tracker, now).streak.current), style = MaterialTheme.typography.titleLarge, color = p.accent)
            }
        }
        Spacer(Modifier.height(14.dp))
        MainButton(stringResource(R.string.manage_an_urge), icon = Icons.Outlined.SelfImprovement) { go("urge") }
    }
}

@Composable
private fun SmallSummaries(snap: Snapshot, now: Instant, go: (String) -> Unit, onOpen: (Long) -> Unit) {
    val saved = snap.totalSaved(now)
    val sleep = snap.sleepHabit
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (saved != null) Panel(Modifier.weight(1f).fillMaxHeight(), onClick = { go("recovery") }) {
            Stat(Money.format(saved, snap.profile.currency), stringResource(R.string.estimated_money_saved_from_avoided_habits))
        }
        if (sleep != null) {
            val nights = (0L..6L).mapNotNull { snap.evaluator.log(sleep.id, snap.today.minusDays(it))?.value }
            val last = snap.evaluator.log(sleep.id, snap.today)?.value
            Panel(Modifier.weight(1f).fillMaxHeight(), onClick = { onOpen(sleep.id) }) {
                Stat(
                    last?.let { stringResource(R.string.x_h, number(it)) } ?: "–",
                    if (last == null) stringResource(R.string.sleep_last_night_tap_to_enter)
                    else stringResource(R.string.sleep_last_night_7_day_average, number(nights.average())),
                )
            }
        }
    }
}
