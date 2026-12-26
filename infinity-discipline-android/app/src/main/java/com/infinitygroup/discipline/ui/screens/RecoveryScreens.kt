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
import java.time.LocalTime
import java.time.ZoneId
import java.time.Duration
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek

@Composable
fun RecoveryScreen(go: (String) -> Unit, back: () -> Unit) {
    PrivateScreen()
    val vm = infinityViewModel(::RecoveryViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val ctx = LocalContext.current
    val now = rememberNow()
    var naming by rememberSaveable { mutableStateOf(false) }
    val open: (Long) -> Unit = { go("tracker/$it") }
    Page(stringResource(R.string.recovery), back) {
        MainButton(stringResource(R.string.manage_an_urge), icon = Icons.Outlined.SelfImprovement) { go("urge") }
        snap.activeTrackers.forEach { tracker ->
            val stats = snap.stats(tracker, now)
            Panel(onClick = { open(tracker.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tracker.name, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(dayCount(stats.streak.current), style = MaterialTheme.typography.displaySmall)
                        Muted(stats.nextMilestone?.let { stringResource(R.string.next_milestone_x_days, it) } ?: stringResource(R.string.every_milestone_reached))
                    }
                    Ring(milestoneProgress(stats), 64.dp, stroke = 4.dp)
                }
            }
        }
        val paused = snap.trackers.filter { !it.active }
        val unused = TrackerType.entries.filter { t -> t != TrackerType.CUSTOM && snap.trackers.none { it.type == t } }
        SectionTitle(if (snap.activeTrackers.isEmpty()) stringResource(R.string.choose_what_to_track) else stringResource(R.string.add_another))
        Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
            unused.forEach { type -> LinkRow(Seed.trackerName(ctx, type), icon = Icons.Outlined.Add) { vm.activate(ctx, type, null, open) } }
            LinkRow(stringResource(R.string.something_else), icon = Icons.Outlined.Add) { naming = true }
        }
        if (paused.isNotEmpty()) {
            SectionTitle(stringResource(R.string.paused))
            Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
                paused.forEach { t -> LinkRow(t.name, stringResource(R.string.view)) { open(t.id) } }
            }
        }
        Muted(stringResource(R.string.everything_here_stays_encrypted_on_this))
    }
    if (naming) TextDialog(stringResource(R.string.track_something_else), stringResource(R.string.what_do_you_want_to_stop), "", { naming = false }) { vm.activate(ctx, TrackerType.CUSTOM, it.trim(), open) }
}

private fun milestoneProgress(stats: TrackerStats): Float {
    val next = stats.nextMilestone ?: return 1f
    return stats.streak.current.toFloat() / next
}

@Composable
fun TrackerScreen(id: Long, go: (String) -> Unit, back: () -> Unit) {
    PrivateScreen()
    val vm = infinityViewModel(::RecoveryViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val tracker = snap.trackers.firstOrNull { it.id == id } ?: return
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val now = rememberNow()
    val stats = snap.stats(tracker, now)
    val events = snap.eventsOf(tracker)
    var removing by remember { mutableStateOf<RecoveryEvent?>(null) }
    Page(tracker.name, back, actions = { IconButton({ go("tracker-edit/$id") }) { Icon(Icons.Outlined.Edit, stringResource(R.string.edit_tracker)) } }) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Ring(milestoneProgress(stats), 208.dp, stroke = 6.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${stats.streak.current}", style = MaterialTheme.typography.displayLarge)
                    Muted(if (stats.streak.current == 1) stringResource(R.string.day) else stringResource(R.string.days))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(elapsed(stats.sinceLast), style = MaterialTheme.typography.titleLarge)
            Muted(if (stats.hasOccurrence) stringResource(R.string.since_the_last_recorded_occurrence) else stringResource(R.string.since_you_started))
        }
        if (tracker.active) {
            if (snap.isConfirmed(tracker, snap.today)) Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = p.success)
                    Text(stringResource(R.string.today_is_confirmed), Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
                    TextButton({ vm.confirm(tracker, snap.today, false) }) { Text(stringResource(R.string.undo)) }
                }
            } else MainButton(stringResource(R.string.confirm_today_was_successful)) { vm.confirm(tracker, snap.today, true) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SideButton(stringResource(R.string.manage_an_urge), Modifier.weight(1f)) { go("urge") }
                SideButton(stringResource(R.string.record_a_setback), Modifier.weight(1f)) { go("setback/$id") }
            }
        } else SideButton(stringResource(R.string.resume_tracking)) { vm.activate(ctx, tracker.type, tracker.name) {} }

        Panel {
            StatGrid(
                listOf(
                    dayCount(stats.streak.longest) to stringResource(R.string.longest_streak),
                    dayCount(stats.successfulDays) to stringResource(R.string.confirmed_successful),
                    "${stats.eventsThisMonth}" to stringResource(R.string.occurrences_this_month),
                    (stats.successRate?.let { "$it%" } ?: "–") to stringResource(R.string.success_rate_last_30_days),
                )
            )
            Spacer(Modifier.height(12.dp))
            Muted(stringResource(R.string.the_streak_counts_full_24_hour))
        }

        val savings = stats.savings
        if (savings != null) {
            val currency = snap.profile.currency
            SectionTitle(stringResource(R.string.estimated_savings))
            Panel {
                StatGrid(
                    listOf(
                        Money.format(savings.savedMinor, currency) to stringResource(R.string.saved_so_far),
                        Money.format(savings.annualMinor, currency) to stringResource(R.string.projected_for_a_full_year),
                        savings.avoided.setScale(0, java.math.RoundingMode.DOWN).toPlainString() to if (tracker.type == TrackerType.SMOKING) stringResource(R.string.cigarettes_avoided) else stringResource(R.string.occurrences_avoided),
                        "${savings.recorded}" to if (tracker.type == TrackerType.SMOKING) stringResource(R.string.cigarettes_recorded) else stringResource(R.string.occurrences_recorded),
                    )
                )
                Spacer(Modifier.height(12.dp))
                Muted(stringResource(R.string.estimates_your_previous_daily_amount_times))
            }
        } else if (tracker.active) Panel(onClick = { go("tracker-edit/$id") }) {
            Text(stringResource(R.string.estimate_the_money_you_save), style = MaterialTheme.typography.titleMedium)
            Muted(if (tracker.type == TrackerType.SMOKING) stringResource(R.string.enter_how_many_you_smoked_per) else stringResource(R.string.enter_how_often_it_happened_per))
        }

        if (events.isNotEmpty()) {
            SectionTitle(stringResource(R.string.history))
            Panel {
                Text(stringResource(R.string.last_8_weeks), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                val monday = snap.today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val weeks = (7L downTo 0L).map { w -> monday.minusWeeks(w).let { s -> s to events.filter { it.localDate in s..s.plusDays(6) }.sumOf { e -> e.quantity } } }
                CountBars(weeks.map { (d, n) -> "${d.dayOfMonth}/${d.monthValue}" to n })
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.last_6_months), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                val months = (5L downTo 0L).map { m -> snap.today.withDayOfMonth(1).minusMonths(m) }
                CountBars(months.map { m -> m.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK) to events.filter { it.localDate.year == m.year && it.localDate.month == m.month }.sumOf { it.quantity } })
            }
            val triggers = events.groupingBy { it.trigger }.eachCount().entries.sortedByDescending { it.value }
            SectionTitle(stringResource(R.string.triggers))
            Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) { triggers.forEach { (t, n) -> DetailLine(t.label(), "$n") } }
        }

        SectionTitle(stringResource(R.string.my_reasons))
        Panel(onClick = { go("tracker-edit/$id") }) {
            if (tracker.reasons.isBlank()) Muted(stringResource(R.string.write_down_why_this_matters_to)) else Text(tracker.reasons)
        }

        SectionTitle(stringResource(R.string.milestones))
        MilestoneRow(snap.achievements.filter { it.trackerId == id }.map { it.days }.toSet())

        if (events.isNotEmpty()) {
            SectionTitle(stringResource(R.string.recorded_setbacks))
            events.take(20).forEach { event ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val local = event.occurredAt.atZone(ZoneId.systemDefault())
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.x_x, shortDate(event.localDate), clock(local.hour * 60 + local.minute)), style = MaterialTheme.typography.titleSmall)
                            Muted(if (event.quantity > 1) stringResource(R.string.x_x_in_total, event.trigger.label(), event.quantity) else event.trigger.label())
                        }
                        IconButton({ removing = event }) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.delete_this_record), tint = p.muted) }
                    }
                    if (event.activityBefore.isNotBlank()) Muted(stringResource(R.string.before_x, event.activityBefore))
                    if (event.emotion.isNotBlank()) Muted(stringResource(R.string.feeling_x, event.emotion))
                    if (event.nextTime.isNotBlank()) Muted(stringResource(R.string.next_time_x, event.nextTime))
                    if (event.notes.isNotBlank()) Muted(event.notes)
                }
            }
        }
    }
    removing?.let { event ->
        ConfirmDialog(stringResource(R.string.delete_this_record_2), stringResource(R.string.use_this_only_for_an_entry), stringResource(R.string.delete), { removing = null }) { vm.deleteEvent(event) }
    }
}

@Composable
private fun CountBars(items: List<Pair<String, Int>>) {
    val p = LocalPalette.current
    val max = items.maxOf { it.second }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        items.forEach { (label, count) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$count", style = MaterialTheme.typography.labelSmall, color = if (count == 0) p.muted else p.text)
                Box(Modifier.width(18.dp).height((2 + 56 * count / max).dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (count == 0) p.line else p.accent))
                Text(label, style = MaterialTheme.typography.labelSmall, color = p.muted, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MilestoneRow(earned: Set<Int>) {
    val p = LocalPalette.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Badges.DAYS.forEach { days ->
            val on = days in earned
            Ring(if (on) 1f else 0f, 62.dp, stroke = 2.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$days", style = MaterialTheme.typography.titleMedium, color = if (on) p.accent else p.muted)
                    Text(if (on) stringResource(R.string.earned) else stringResource(R.string.days), style = MaterialTheme.typography.labelSmall, color = p.muted)
                }
            }
        }
    }
}

@Composable
fun TrackerEditScreen(id: Long, back: () -> Unit, afterDelete: () -> Unit) {
    PrivateScreen()
    val vm = infinityViewModel(::RecoveryViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val tracker = snap.trackers.firstOrNull { it.id == id } ?: return
    val zone = ZoneId.systemDefault()
    val started = tracker.startedAt.atZone(zone)
    val smoking = tracker.type == TrackerType.SMOKING
    var name by rememberSaveable { mutableStateOf(tracker.name) }
    var reasons by rememberSaveable { mutableStateOf(tracker.reasons) }
    var baseline by rememberSaveable { mutableStateOf(tracker.baselinePerDay?.toPlainString().orEmpty()) }
    var cost by rememberSaveable { mutableStateOf(tracker.unitCostMinor?.let(Money::plain).orEmpty()) }
    var date by rememberSaveable { mutableStateOf(started.toLocalDate()) }
    var minute by rememberSaveable { mutableIntStateOf(started.hour * 60 + started.minute) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val base = baseline.trim().toBigDecimalOrNull()?.takeIf { it.signum() > 0 && it < java.math.BigDecimal(1000) }
    val costValue = Money.parse(cost)
    val changedStart = date != started.toLocalDate() || minute != started.hour * 60 + started.minute
    val at = if (changedStart) date.atTime(minute / 60, minute % 60).atZone(zone).toInstant() else tracker.startedAt
    val future = at > Instant.now()
    Page(stringResource(R.string.edit_tracker), back) {
        Field(stringResource(R.string.name), name) { name = it.take(60) }
        Field(stringResource(R.string.my_reasons_for_quitting), reasons, lines = 4) { reasons = it.take(1000) }
        Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
            DateRow(if (smoking) stringResource(R.string.quit_date) else stringResource(R.string.start_date), date) { date = it }
            TimeRow(if (smoking) stringResource(R.string.quit_time) else stringResource(R.string.start_time), minute) { minute = it }
        }
        if (future) Text(stringResource(R.string.choose_a_date_and_time_that), color = LocalPalette.current.negative)
        SectionTitle(stringResource(R.string.savings_estimate))
        Field(
            if (smoking) stringResource(R.string.previous_cigarettes_per_day) else stringResource(R.string.previous_times_per_day), baseline, keyboard = KeyboardType.Decimal,
            error = if (baseline.isNotBlank() && base == null) stringResource(R.string.enter_a_number_above_0) else null,
        ) { baseline = it }
        Field(
            if (smoking) stringResource(R.string.cost_per_cigarette) else stringResource(R.string.cost_each_time), cost, keyboard = KeyboardType.Decimal, suffix = snap.profile.currency,
            error = if (cost.isNotBlank() && costValue == null) stringResource(R.string.enter_an_amount_such_as_120) else null,
        ) { cost = it }
        MainButton(stringResource(R.string.save), enabled = name.isNotBlank() && !future && (baseline.isBlank() || base != null) && (cost.isBlank() || costValue != null)) {
            vm.save(tracker.copy(name = name.trim(), reasons = reasons.trim(), baselinePerDay = base, unitCostMinor = costValue, startedAt = at), back)
        }
        if (tracker.active) SideButton(stringResource(R.string.pause_tracking)) { vm.pause(tracker); back() }
        SideButton(stringResource(R.string.delete_tracker), danger = true) { deleting = true }
    }
    if (deleting) ConfirmDialog(
        stringResource(R.string.delete_this_tracker), stringResource(R.string.its_history_savings_estimate_and_milestones), stringResource(R.string.delete), { deleting = false },
    ) { vm.delete(tracker, afterDelete) }
}

@Composable
fun SetbackScreen(id: Long, back: () -> Unit) {
    PrivateScreen()
    val vm = infinityViewModel(::RecoveryViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val tracker = snap.trackers.firstOrNull { it.id == id } ?: return
    val smoking = tracker.type == TrackerType.SMOKING
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var minute by rememberSaveable { mutableIntStateOf(LocalTime.now().let { it.hour * 60 + it.minute }) }
    var quantity by rememberSaveable { mutableStateOf("1") }
    var trigger by rememberSaveable { mutableStateOf<Trigger?>(null) }
    var before by rememberSaveable { mutableStateOf("") }
    var emotion by rememberSaveable { mutableStateOf("") }
    var next by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var saved by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    if (saved) {
        Page(tracker.name, back) {
            Spacer(Modifier.height(48.dp))
            InfinityMark(Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.one_setback_does_not_erase_your), style = MaterialTheme.typography.headlineMedium)
            Muted(stringResource(R.string.identify_the_trigger_and_continue_today))
            Muted(stringResource(R.string.your_successful_days_savings_milestones_and))
            Spacer(Modifier.height(12.dp))
            MainButton(stringResource(R.string.continue_label), onClick = back)
        }
        return
    }
    val at = date.atTime(minute / 60, minute % 60).atZone(ZoneId.systemDefault()).toInstant()
    val future = at > Instant.now()
    val count = quantity.toIntOrNull()?.takeIf { it in 1..200 }
    Page(stringResource(R.string.record_a_setback), back) {
        Muted(stringResource(R.string.this_is_private_and_only_the))
        Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
            DateRow(stringResource(R.string.date), date) { date = it }
            TimeRow(stringResource(R.string.time), minute) { minute = it }
        }
        if (future) Text(stringResource(R.string.choose_a_date_and_time_that), color = LocalPalette.current.negative)
        if (smoking) Field(stringResource(R.string.how_many_cigarettes), quantity, keyboard = KeyboardType.Number, error = if (count == null) stringResource(R.string.use_1_to_200) else null) { quantity = it }
        FieldLabel(stringResource(R.string.what_triggered_it))
        Pills(Trigger.entries, { it == trigger }, { it.label() }) { trigger = it }
        Field(stringResource(R.string.what_were_you_doing_just_before), before) { before = it.take(200) }
        Field(stringResource(R.string.how_were_you_feeling), emotion) { emotion = it.take(200) }
        Field(stringResource(R.string.what_could_you_change_next_time), next, lines = 2) { next = it.take(500) }
        Field(stringResource(R.string.notes_optional), notes, lines = 2) { notes = it.take(1000) }
        MainButton(stringResource(R.string.save), enabled = trigger != null && !future && count != null && !saving) {
            saving = true
            vm.setback(
                RecoveryEvent(
                    trackerId = id, occurredAt = at, localDate = date, quantity = if (smoking) count ?: 1 else 1, trigger = trigger ?: Trigger.OTHER,
                    activityBefore = before.trim(), emotion = emotion.trim(), notes = notes.trim(), nextTime = next.trim(),
                )
            ) { saved = true }
        }
    }
}
