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
import java.time.temporal.ChronoUnit

@Composable
fun GoalsScreen(go: (String) -> Unit) {
    val vm = infinityViewModel(::GoalsViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val goals = vm.goals.collectAsStateWithLifecycle().value ?: return
    var reveal by remember { mutableStateOf(false) }
    if (reveal) PrivateScreen()
    val open = goals.filter { it.goal.completedAt == null }
    val finished = goals.filter { it.goal.completedAt != null }
    Box(Modifier.fillMaxSize()) {
        Page(stringResource(R.string.goals), bottomSpace = 96.dp, actions = {
            if (goals.any { it.goal.isPrivate }) TextButton({ reveal = !reveal }) { Text(if (reveal) stringResource(R.string.hide_private) else stringResource(R.string.show_private)) }
        }) {
            if (open.isEmpty()) EmptyState(stringResource(R.string.set_a_goal_worth_keeping), stringResource(R.string.pick_a_suggestion_below_or_write), stringResource(R.string.new_goal)) { go("goal-edit/0") }
            open.forEach { GoalCard(it, snap, reveal) { go("goal-edit/${it.goal.id}") } }

            val suggestions = suggestedGoals(snap).filter { s -> goals.none { it.goal.title == s.title } }
            if (suggestions.isNotEmpty()) {
                SectionTitle(stringResource(R.string.suggestions))
                Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
                    suggestions.forEach { s -> LinkRow(if (s.isPrivate && !reveal) stringResource(R.string.private_goal) else s.title, stringResource(R.string.add), Icons.Outlined.Add) { vm.save(s, emptyList()) } }
                }
            }
            SectionTitle(stringResource(R.string.consistency_badges))
            Muted(stringResource(R.string.earned_for_consecutive_finished_days_scoring))
            MilestoneRow(snap.achievements.filter { it.trackerId == null }.map { it.days }.toSet())
            if (finished.isNotEmpty()) {
                SectionTitle(stringResource(R.string.achieved))
                finished.forEach { GoalCard(it, snap, reveal) { go("goal-edit/${it.goal.id}") } }
            }
        }
        FloatingActionButton(
            { go("goal-edit/0") }, Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = LocalPalette.current.accent, contentColor = LocalPalette.current.onAccent,
        ) { Icon(Icons.Outlined.Add, stringResource(R.string.new_goal)) }
    }
}

@Composable
private fun GoalCard(view: GoalView, snap: Snapshot, reveal: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val goal = view.goal
    val masked = goal.isPrivate && !reveal
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text(if (masked) stringResource(R.string.private_goal) else goal.title, style = MaterialTheme.typography.titleMedium)
                val completed = goal.completedAt
                Muted(
                    if (completed != null) stringResource(R.string.achieved_x, shortDate(completed.atZone(java.time.ZoneId.systemDefault()).toLocalDate()))
                    else stringResource(R.string.x_of_x_x, hundredths(view.value), hundredths(goal.targetValue), goal.unit)
                )
            }
            Text("${(view.progress * 100).toInt()}%", style = MaterialTheme.typography.headlineSmall, color = if (goal.completedAt != null) p.success else p.accent)
        }
        Spacer(Modifier.height(12.dp))
        ThinBar(view.progress, color = if (goal.completedAt != null) p.success else p.accent)
        if (goal.completedAt == null) {
            val up = goal.targetValue >= goal.startValue
            val next = if (up) view.milestones.firstOrNull { it > view.value } else view.milestones.lastOrNull { it < view.value }
            val left = goal.deadline?.let { ChronoUnit.DAYS.between(snap.today, it) }
            val notes = listOfNotNull(
                next?.let { stringResource(R.string.next_milestone_x, hundredths(it)) },
                left?.let { if (it < 0) stringResource(R.string.deadline_passed) else stringResource(R.string.x_left, dayCount(it.toInt())) },
            )
            if (notes.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Muted(notes.joinToString("  ·  ")) }
            if (goal.motivation.isNotBlank() && !masked) { Spacer(Modifier.height(8.dp)); Muted(goal.motivation) }
        }
    }
}

@Composable
private fun suggestedGoals(snap: Snapshot): List<Goal> {
    val days = stringResource(R.string.days)
    val out = mutableListOf<Goal>()
    fun goal(title: String, category: HabitCategory, source: GoalSource, id: Long?, target: Long, unit: String, private: Boolean = false) =
        Goal(title = title, category = category, source = source, sourceId = id, targetValue = target * 100, unit = unit, isPrivate = private, createdOn = snap.today)
    snap.activeTrackers.firstOrNull { it.type == TrackerType.SMOKING }?.let { t ->
        listOf(30, 90, 365).forEach { out += goal(stringResource(R.string.x_days_smoke_free, it), HabitCategory.RECOVERY, GoalSource.TRACKER_STREAK, t.id, it.toLong(), days) }
    }
    snap.activeTrackers.firstOrNull { it.type == TrackerType.PORNOGRAPHY }?.let { t ->
        listOf(30, 90).forEach { out += goal(stringResource(R.string.x_days_porn_free, it), HabitCategory.RECOVERY, GoalSource.TRACKER_STREAK, t.id, it.toLong(), days, true) }
    }
    snap.activeHabits.firstOrNull { it.systemKey == "exercise" }?.let {
        out += goal(stringResource(R.string.n100_exercise_or_recovery_days), HabitCategory.FITNESS, GoalSource.HABIT_COMPLETIONS, it.id, 100, days)
    }
    out += goal(stringResource(R.string.achieve_85_monthly_discipline), HabitCategory.PERSONAL, GoalSource.MONTHLY_DISCIPLINE, null, 85, "%")
    out += goal(stringResource(R.string.save_x_1_million, snap.profile.currency), HabitCategory.FINANCE, GoalSource.MANUAL, null, 1_000_000, snap.profile.currency)
    val longTerm = snap.profile.longTermSavingsMinor?.takeIf { it > 0 } ?: 1_000_000_000L
    out += goal(stringResource(R.string.reach_x, Money.format(longTerm, snap.profile.currency)), HabitCategory.FINANCE, GoalSource.MANUAL, null, longTerm / 100, snap.profile.currency)
    out += goal(stringResource(R.string.complete_1_000_focused_working_hours), HabitCategory.PRODUCTIVITY, GoalSource.MANUAL, null, 1000, stringResource(R.string.hours))
    return out
}

@Composable
fun GoalEditScreen(id: Long, back: () -> Unit) {
    val vm = infinityViewModel(::GoalsViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val goals = vm.goals.collectAsStateWithLifecycle().value ?: return
    val view = goals.firstOrNull { it.goal.id == id }
    if (id != 0L && view == null) return
    val old = view?.goal
    fun plain(v: Long) = Money.plain(v)
    var title by rememberSaveable { mutableStateOf(old?.title.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(old?.category ?: HabitCategory.PERSONAL) }
    var source by rememberSaveable { mutableStateOf(old?.source ?: GoalSource.MANUAL) }
    var sourceId by rememberSaveable { mutableStateOf(old?.sourceId) }
    var start by rememberSaveable { mutableStateOf(plain(old?.startValue ?: 0)) }
    var current by rememberSaveable { mutableStateOf(plain(old?.currentValue ?: 0)) }
    var target by rememberSaveable { mutableStateOf(old?.targetValue?.let(::plain).orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(old?.unit.orEmpty()) }
    var deadline by rememberSaveable { mutableStateOf(old?.deadline) }
    var steps by rememberSaveable { mutableStateOf(view?.milestones?.joinToString(", ") { plain(it) }.orEmpty()) }
    var why by rememberSaveable { mutableStateOf(old?.motivation.orEmpty()) }
    var hidden by rememberSaveable { mutableStateOf(old?.isPrivate ?: false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (hidden) PrivateScreen()

    val manual = source == GoalSource.MANUAL
    val a = if (manual) Money.parse(start) else 0L
    val b = Money.parse(target)
    val now = if (manual) Money.parse(current) else 0L
    val stepValues = steps.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map(Money::parse)
    val stepsOk = stepValues.all { it != null && a != null && b != null && it in minOf(a, b)..maxOf(a, b) }
    val needsSource = source == GoalSource.TRACKER_STREAK || source == GoalSource.HABIT_COMPLETIONS
    val percentOk = source != GoalSource.MONTHLY_DISCIPLINE || (b != null && b <= 10_000)
    val valid = title.isNotBlank() && a != null && b != null && now != null && a != b && (manual || b > 0) && stepsOk && percentOk && (!needsSource || sourceId != null)

    Page(if (id == 0L) stringResource(R.string.new_goal) else stringResource(R.string.edit_goal), back) {
        Field(stringResource(R.string.goal), title) { title = it.take(80) }
        FieldLabel(stringResource(R.string.how_is_progress_measured))
        Pills(
            GoalSource.entries.filter { it != GoalSource.TRACKER_STREAK || snap.activeTrackers.isNotEmpty() || source == it }, { it == source },
            {
                when (it) {
                    GoalSource.MANUAL -> stringResource(R.string.i_update_it_myself)
                    GoalSource.TRACKER_STREAK -> stringResource(R.string.recovery_streak)
                    GoalSource.HABIT_COMPLETIONS -> stringResource(R.string.habit_completions)
                    GoalSource.MONTHLY_DISCIPLINE -> stringResource(R.string.monthly_discipline)
                }
            },
        ) { source = it; sourceId = null }
        if (source == GoalSource.TRACKER_STREAK) Pills(snap.activeTrackers, { it.id == sourceId }, { it.name }) { sourceId = it.id }
        if (source == GoalSource.HABIT_COMPLETIONS) Pills(snap.activeHabits, { it.id == sourceId }, { it.name }) { sourceId = it.id }
        if (source == GoalSource.MONTHLY_DISCIPLINE) Muted(stringResource(R.string.progress_shows_this_month_s_average))
        if (manual) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(stringResource(R.string.starting_value), start, Modifier.weight(1f), keyboard = KeyboardType.Decimal, error = if (a == null) stringResource(R.string.enter_a_number) else null) { start = it }
                Field(stringResource(R.string.current_value), current, Modifier.weight(1f), keyboard = KeyboardType.Decimal, error = if (now == null) stringResource(R.string.enter_a_number) else null) { current = it }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(stringResource(R.string.target_value), target, Modifier.weight(1f), keyboard = KeyboardType.Decimal, error = if (!percentOk) stringResource(R.string.use_up_to_100) else null) { target = it }
            if (manual) Field(stringResource(R.string.unit), unit, Modifier.weight(1f), placeholder = snap.profile.currency) { unit = it.take(12) }
        }
        Field(
            stringResource(R.string.milestones_optional), steps, placeholder = stringResource(R.string.n25_50_75),
            error = if (!stepsOk && b != null) stringResource(R.string.separate_numbers_with_commas_between_the) else null,
        ) { steps = it }
        FieldLabel(stringResource(R.string.category))
        Pills(HabitCategory.entries, { it == category }, { it.label() }) { category = it }
        Field(stringResource(R.string.why_it_matters_to_you_optional), why, lines = 3) { why = it.take(500) }
        Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
            DateRow(stringResource(R.string.deadline), deadline, stringResource(R.string.none), { deadline = null }) { deadline = it }
            ToggleRow(stringResource(R.string.private_goal), stringResource(R.string.its_title_stays_hidden_until_you), hidden) { hidden = it }
        }
        val autoUnit = if (source == GoalSource.MONTHLY_DISCIPLINE) "%" else stringResource(R.string.days)
        MainButton(stringResource(R.string.save_goal), enabled = valid) {
            vm.save(
                (old ?: Goal(title = "", category = category, targetValue = 0, createdOn = snap.today)).copy(
                    title = title.trim(), category = category, source = source, sourceId = sourceId, startValue = a ?: 0, currentValue = now ?: 0,
                    targetValue = b ?: 0, unit = if (manual) unit.trim() else autoUnit, deadline = deadline, motivation = why.trim(), isPrivate = hidden,
                ),
                stepValues.filterNotNull(), back,
            )
        }
        if (id != 0L) SideButton(stringResource(R.string.delete_goal), danger = true) { deleting = true }
    }
    if (deleting) ConfirmDialog(stringResource(R.string.delete_this_goal), stringResource(R.string.the_goal_and_its_milestones_will), stringResource(R.string.delete), { deleting = false }) { vm.delete(id, back) }
}
