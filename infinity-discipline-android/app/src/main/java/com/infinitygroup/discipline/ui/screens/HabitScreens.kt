package com.infinitygroup.discipline.ui.screens

import androidx.compose.ui.res.stringResource
import com.infinitygroup.discipline.R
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import kotlin.math.roundToInt

@Composable
fun HabitsScreen(go: (String) -> Unit) {
    val vm = infinityViewModel(::HabitsViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    var arranging by rememberSaveable { mutableStateOf(false) }
    val active = snap.activeHabits
    val archived = snap.habits.filter { it.archivedAt != null }
    val ids = active.map { it.id }
    Box(Modifier.fillMaxSize()) {
        Page(stringResource(R.string.habits), bottomSpace = 96.dp, actions = {
            if (active.size > 1) TextButton({ arranging = !arranging }) { Text(if (arranging) stringResource(R.string.done) else stringResource(R.string.reorder)) }
        }) {
            if (active.isEmpty()) EmptyState(stringResource(R.string.build_your_first_habit), stringResource(R.string.habits_you_add_here_appear_on), stringResource(R.string.new_habit)) { go("habit-edit/0") }
            else Panel(padding = PaddingValues(vertical = 6.dp)) {
                active.forEachIndexed { i, habit ->
                    HabitSummary(snap, habit, if (arranging) null else ({ go("habit/${habit.id}") })) {
                        if (arranging) Row {
                            IconButton({ vm.move(ids, i, i - 1) }, enabled = i > 0) { Icon(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.move_x_up, habit.name)) }
                            IconButton({ vm.move(ids, i, i + 1) }, enabled = i < ids.lastIndex) { Icon(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.move_x_down, habit.name)) }
                        } else {
                            val streak = snap.evaluator.streak(habit).current
                            Column(horizontalAlignment = Alignment.End) {
                                Text("$streak", style = MaterialTheme.typography.titleLarge)
                                Text(stringResource(R.string.streak), color = LocalPalette.current.muted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            if (active.isNotEmpty()) Panel(onClick = { go("weights") }) {
                Text(stringResource(R.string.scoring_weights), style = MaterialTheme.typography.titleMedium)
                Muted(stringResource(R.string.decide_how_much_each_habit_counts))
            }
            if (archived.isNotEmpty()) {
                SectionTitle(stringResource(R.string.archived))
                Panel(padding = PaddingValues(vertical = 6.dp)) {
                    archived.forEach { habit ->
                        HabitSummary(snap, habit, { go("habit/${habit.id}") }) { TextButton({ vm.restore(habit.id) }) { Text(stringResource(R.string.restore)) } }
                    }
                }
            }
        }
        FloatingActionButton(
            { go("habit-edit/0") }, Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = LocalPalette.current.accent, contentColor = LocalPalette.current.onAccent,
        ) { Icon(Icons.Outlined.Add, stringResource(R.string.new_habit)) }
    }
}

@Composable
private fun HabitSummary(snap: Snapshot, habit: Habit, onClick: (() -> Unit)?, trailing: @Composable () -> Unit) {
    val p = LocalPalette.current
    val base = Modifier.fillMaxWidth()
    Row(
        (if (onClick != null) base.clickable(onClick = onClick) else base).heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(habitIcon(habit.icon), null, Modifier.size(22.dp), tint = p.tones[habit.colour % p.tones.size])
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(habit.name, style = MaterialTheme.typography.bodyLarge)
            val weight = snap.evaluator.version(habit.id, maxOf(snap.today, habit.startDate))?.weight ?: 0
            Text(stringResource(R.string.x_weight_x, habit.category.label(), weight), color = p.muted, style = MaterialTheme.typography.bodySmall)
        }
        trailing()
    }
}

@Composable
fun HabitDetailScreen(id: Long, go: (String) -> Unit, back: () -> Unit) {
    val vm = infinityViewModel(::HabitsViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val habit = snap.habits.firstOrNull { it.id == id } ?: return
    val rule = snap.evaluator.version(id, maxOf(snap.today, habit.startDate)) ?: return
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (habit.isPrivate) PrivateScreen()
    Page(habit.name, back, actions = {
        if (habit.archivedAt == null) IconButton({ go("habit-edit/$id") }) { Icon(Icons.Outlined.Edit, stringResource(R.string.edit_habit)) }
    }) {
        if (habit.description.isNotBlank()) Muted(habit.description)
        val streak = snap.evaluator.streak(habit)
        val (done, total) = snap.evaluator.completionRate(habit, snap.today.minusDays(29), snap.today)
        val monday = snap.today.minusDays(snap.today.dayOfWeek.value - 1L)
        val week = Evaluator.days(monday, snap.today).count { snap.evaluator.status(habit, it) == HabitStatus.COMPLETED }
        Panel {
            StatGrid(
                listOf(
                    dayCount(streak.current) to stringResource(R.string.current_streak),
                    dayCount(streak.longest) to stringResource(R.string.longest_streak),
                    (if (total == 0) "–" else "${(100.0 * done / total).roundToInt()}%") to stringResource(R.string.completed_last_30_days),
                    (habit.weeklyTarget?.let { "$week / $it" } ?: "$week") to stringResource(R.string.completed_this_week),
                )
            )
        }
        SectionTitle(stringResource(R.string.last_five_weeks))
        Panel { MonthGrid(snap, habit) }
        SectionTitle(stringResource(R.string.settings))
        Panel {
            DetailLine(stringResource(R.string.measured_by), rule.type.label())
            if (rule.type.hasTarget) DetailLine(stringResource(R.string.daily_target), "${number(rule.target ?: 0.0)} ${habit.unit}")
            DetailLine(stringResource(R.string.weight), "${rule.weight}")
            DetailLine(stringResource(R.string.category), habit.category.label())
            DetailLine(stringResource(R.string.started), shortDate(habit.startDate))
            habit.endDate?.let { DetailLine(stringResource(R.string.ends), shortDate(it)) }
            DetailLine(stringResource(R.string.reminder), habit.reminderMinute?.let(::clock) ?: stringResource(R.string.off))
        }
        if (habit.archivedAt == null) SideButton(stringResource(R.string.archive_habit)) { vm.archive(id); back() }
        else SideButton(stringResource(R.string.restore_habit)) { vm.restore(id) }
        SideButton(stringResource(R.string.delete_habit), danger = true) { deleting = true }
    }
    if (deleting) ConfirmDialog(
        stringResource(R.string.delete_this_habit),
        stringResource(R.string.its_history_and_streaks_will_be),
        stringResource(R.string.delete), { deleting = false },
    ) { vm.delete(id, back) }
}

@Composable
fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.weight(1f), color = LocalPalette.current.muted, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MonthGrid(snap: Snapshot, habit: Habit) {
    val p = LocalPalette.current
    val start = snap.today.minusDays(snap.today.dayOfWeek.value - 1L).minusWeeks(4)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (week in 0L..4L) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (day in 0L..6L) {
                val date = start.plusDays(week * 7 + day)
                val status = if (date > snap.today) HabitStatus.NOT_SCHEDULED else snap.evaluator.status(habit, date)
                val (fill, ink) = when (status) {
                    HabitStatus.COMPLETED -> p.success to p.background
                    HabitStatus.PARTIAL -> p.accent to p.onAccent
                    HabitStatus.MISSED -> p.line to p.text
                    else -> p.surface to p.muted
                }
                val label = "${shortDate(date)}, ${status.label()}"
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(fill).semantics { contentDescription = label },
                    Alignment.Center,
                ) { Text("${date.dayOfMonth}", color = ink, style = MaterialTheme.typography.labelSmall) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.green_is_completed_gold_is_partly), color = p.muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun HabitEditScreen(id: Long, back: () -> Unit) {
    val vm = infinityViewModel(::HabitsViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val old = snap.habits.firstOrNull { it.id == id }
    if (id != 0L && old == null) return
    val oldRule = old?.let { snap.evaluator.version(id, maxOf(snap.today, it.startDate)) }
    val linked = snap.trackers.any { it.linkedHabitId == id && id != 0L }

    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var about by rememberSaveable { mutableStateOf(old?.description.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(old?.icon ?: "check") }
    var colour by rememberSaveable { mutableIntStateOf(old?.colour ?: 0) }
    var category by rememberSaveable { mutableStateOf(old?.category ?: HabitCategory.PERSONAL) }
    var type by rememberSaveable { mutableStateOf(oldRule?.type ?: MeasurementType.YES_NO) }
    var target by rememberSaveable { mutableStateOf(oldRule?.target?.let(::number).orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(old?.unit.orEmpty()) }
    var days by rememberSaveable { mutableIntStateOf(oldRule?.scheduledDays ?: Weekdays.ALL) }
    var recovery by rememberSaveable { mutableIntStateOf(oldRule?.recoveryDays ?: 0) }
    var weekly by rememberSaveable { mutableStateOf(old?.weeklyTarget?.toString().orEmpty()) }
    var weight by rememberSaveable { mutableStateOf((oldRule?.weight ?: 5).toString()) }
    var reminder by rememberSaveable { mutableStateOf(old?.reminderMinute) }
    var start by rememberSaveable { mutableStateOf(old?.startDate ?: snap.today) }
    var end by rememberSaveable { mutableStateOf(old?.endDate) }
    var hidden by rememberSaveable { mutableStateOf(old?.isPrivate ?: false) }

    val targetValue = parseNumber(target)
    val weightValue = weight.toIntOrNull()?.takeIf { it in 0..100 }
    val weeklyValue = weekly.toIntOrNull()?.takeIf { it in 1..7 }
    val endOk = end?.let { it >= start } ?: true
    val valid = name.isNotBlank() && weightValue != null && (days or recovery) != 0 && endOk &&
        (!type.hasTarget || targetValue != null && (targetValue > 0 || type == MeasurementType.MAXIMUM)) && (weekly.isBlank() || weeklyValue != null)

    Page(if (id == 0L) stringResource(R.string.new_habit) else stringResource(R.string.edit_habit), back) {
        Field(stringResource(R.string.name), name) { name = it.take(60) }
        Field(stringResource(R.string.description_optional), about, lines = 2) { about = it.take(300) }

        if (!linked) {
            FieldLabel(stringResource(R.string.how_is_it_measured))
            Pills(MeasurementType.entries, { it == type }, { it.label() }) { type = it }
            Muted(type.explanation())
        }
        if (type.hasTarget) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(if (type == MeasurementType.MAXIMUM) stringResource(R.string.daily_limit) else stringResource(R.string.daily_target), target, Modifier.weight(1f), keyboard = KeyboardType.Decimal) { target = it }
            Field(stringResource(R.string.unit), unit, Modifier.weight(1f), placeholder = stringResource(R.string.minutes)) { unit = it.take(16) }
        }

        FieldLabel(stringResource(R.string.scheduled_days))
        WeekdayPicker(days) { days = it; recovery = recovery and it.inv() }
        FieldLabel(stringResource(R.string.planned_recovery_days_optional))
        Muted(stringResource(R.string.on_these_days_completing_your_recovery))
        WeekdayPicker(recovery) { recovery = it; days = days and it.inv() }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(stringResource(R.string.score_weight), weight, Modifier.weight(1f), keyboard = KeyboardType.Number, error = if (weightValue == null) stringResource(R.string.use_0_to_100) else null) { weight = it }
            Field(
                stringResource(R.string.days_per_week), weekly, Modifier.weight(1f), placeholder = stringResource(R.string.optional), keyboard = KeyboardType.Number,
                error = if (weekly.isNotBlank() && weeklyValue == null) stringResource(R.string.use_1_to_7) else null,
            ) { weekly = it }
        }

        FieldLabel(stringResource(R.string.category))
        Pills(HabitCategory.entries, { it == category }, { it.label() }) { category = it }
        FieldLabel(stringResource(R.string.icon_and_colour))
        IconPicker(icon, colour) { icon = it }
        ColourPicker(colour) { colour = it }

        Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
            val ask = rememberNotificationRequest {}
            TimeRow(stringResource(R.string.reminder), reminder, stringResource(R.string.off), { reminder = null }) { reminder = it; ask() }
            DateRow(stringResource(R.string.starts), start) { start = it }
            DateRow(stringResource(R.string.ends), end, stringResource(R.string.never), { end = null }) { end = it }
            if (!endOk) Text(stringResource(R.string.the_end_date_must_not_be), color = LocalPalette.current.negative, style = MaterialTheme.typography.bodySmall)
            ToggleRow(stringResource(R.string.private_habit), stringResource(R.string.its_name_never_appears_in_notifications), hidden) { hidden = it }
        }
        if (id != 0L) Muted(stringResource(R.string.changes_to_the_schedule_target_or))
        MainButton(stringResource(R.string.save_habit), enabled = valid) {
            vm.save(
                (old ?: Habit(name = "", startDate = start)).copy(
                    name = name.trim(), description = about.trim(), icon = icon, colour = colour, category = category, startDate = start, endDate = end,
                    reminderMinute = reminder, unit = if (type.hasTarget) unit.trim() else "", weeklyTarget = weeklyValue, isPrivate = hidden,
                ),
                HabitRuleVersion(id, start, type, if (type.hasTarget) targetValue else null, weightValue ?: 0, days, recovery),
                back,
            )
        }
    }
}

@Composable
private fun MeasurementType.explanation(): String = when (this) {
    MeasurementType.YES_NO -> stringResource(R.string.done_or_not_done)
    MeasurementType.DURATION -> stringResource(R.string.time_spent_with_partial_credit_120)
    MeasurementType.QUANTITY -> stringResource(R.string.a_count_or_amount_with_partial)
    MeasurementType.MINIMUM -> stringResource(R.string.reach_at_least_this_much_partial)
    MeasurementType.MAXIMUM -> stringResource(R.string.stay_within_a_limit_credit_falls)
    MeasurementType.AVOIDANCE -> stringResource(R.string.something_you_avoid_it_counts_only)
    MeasurementType.SCHEDULED -> stringResource(R.string.an_activity_on_set_days_such)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconPicker(selected: String, colour: Int, onPick: (String) -> Unit) {
    val p = LocalPalette.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HabitIcons.forEach { (key, icon) ->
            val on = key == selected
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(if (on) p.tones[colour] else p.card)
                    .clickable { onPick(key) }.semantics { this.selected = on; contentDescription = key.replace('_', ' ') },
                Alignment.Center,
            ) { Icon(icon, null, tint = if (on) p.background else p.muted) }
        }
    }
}

@Composable
private fun ColourPicker(selected: Int, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        p.tones.forEachIndexed { i, tone ->
            val label = stringResource(R.string.colour_x, i + 1)
            Box(
                Modifier.weight(1f).height(48.dp).clip(CircleShape).clickable { onPick(i) }.semantics { this.selected = i == selected; contentDescription = label },
                Alignment.Center,
            ) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(tone), Alignment.Center) {
                    if (i == selected) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = p.background)
                }
            }
        }
    }
}

@Composable
fun WeightsScreen(back: () -> Unit) {
    val vm = infinityViewModel(::HabitsViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val habits = snap.activeHabits
    val initial = habits.associate { it.id to (snap.evaluator.version(it.id, maxOf(snap.today, it.startDate))?.weight ?: 0) }
    val edits = remember { mutableStateMapOf<Long, Int>() }
    fun weight(id: Long) = edits[id] ?: initial[id] ?: 0
    val total = habits.sumOf { weight(it.id) }
    Page(stringResource(R.string.scoring_weights), back) {
        Muted(stringResource(R.string.a_habit_s_share_of_the))
        Panel {
            habits.forEach { habit ->
                Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(habit.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton({ edits[habit.id] = (weight(habit.id) - 1).coerceAtLeast(0) }) { Icon(Icons.Outlined.Remove, stringResource(R.string.lower_x, habit.name)) }
                    Text("${weight(habit.id)}", Modifier.widthIn(min = 32.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                    IconButton({ edits[habit.id] = (weight(habit.id) + 1).coerceAtMost(100) }) { Icon(Icons.Outlined.Add, stringResource(R.string.raise_x, habit.name)) }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = LocalPalette.current.line)
            DetailLine(stringResource(R.string.total), "$total")
        }
        Muted(stringResource(R.string.new_weights_apply_from_today_earlier))
        MainButton(stringResource(R.string.save_weights), enabled = total > 0 && edits.isNotEmpty()) { vm.setWeights(edits.toMap(), back) }
    }
}
