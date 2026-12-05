package com.infinitydesigners.mode.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.infinitydesigners.mode.data.*
import com.infinitydesigners.mode.engine.*
import com.infinitydesigners.mode.ui.LocalNav
import com.infinitydesigners.mode.ui.LocalRepo
import com.infinitydesigners.mode.ui.Route
import com.infinitydesigners.mode.ui.components.*
import com.infinitydesigners.mode.ui.theme.P
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date

data class Milestone(val title: String, val detail: String, val reached: Boolean)

private val SHORT = DateTimeFormatter.ofPattern("d MMM")

@Composable
fun ProgressScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val today = remember { Clock.todayEpoch() }
    var range by remember { mutableIntStateOf(14) }
    var metric by remember { mutableStateOf("Mood") }
    val state by repo.programStateFlow.collectAsState(initial = null)
    val assessments by repo.dao.assessmentsFlow().collectAsState(initial = emptyList())
    val reviews by repo.dao.reviewsFlow().collectAsState(initial = emptyList())
    val checks by repo.dao.checkInsSinceFlow(today - 29).collectAsState(initial = emptyList())
    val tasks by repo.dao.tasksBetweenFlow(today - 29, today).collectAsState(initial = emptyList())
    val sessions by repo.dao.sessionsSinceFlow(today - 29).collectAsState(initial = emptyList())
    val habits by repo.dao.habitsFlow().collectAsState(initial = emptyList())
    val logs by repo.dao.habitLogsSinceFlow(today - 40).collectAsState(initial = emptyList())
    val goals by repo.dao.goalsFlow().collectAsState(initial = emptyList())
    val doneCount by repo.dao.doneCountFlow().collectAsState(initial = 0)
    val checkCount by repo.dao.checkInCountFlow().collectAsState(initial = 0)
    val sessionCount by repo.dao.sessionCountFlow().collectAsState(initial = 0)
    val thoughts by repo.dao.thoughtsFlow().collectAsState(initial = emptyList())
    val emotions by repo.dao.emotionsFlow().collectAsState(initial = emptyList())

    val days = ((today - range + 1)..today).toList()
    val labels = days.map { LocalDate.ofEpochDay(it).format(SHORT) }
    val byDay = checks.groupBy { it.epochDay }
    fun series(sel: (CheckInEntity) -> Int): List<Float?> = days.map { d -> byDay[d]?.map(sel)?.filter { it > 0 }?.takeIf { it.isNotEmpty() }?.average()?.toFloat() }

    val todayTasks = tasks.filter { it.epochDay == today }
    val week = tasks.filter { it.epochDay > today - 7 }
    val weekRate = if (week.isEmpty()) 0 else week.count { it.status == "DONE" } * 100 / week.size
    val habitConsistency = if (habits.isEmpty()) null else habits.map { habitStats(it, logs, today).consistency30 }.average().toInt()

    val initial = assessments.firstOrNull()
    val latestAssess = assessments.drop(1).lastOrNull()
    val latestReview = reviews.firstOrNull()
    val latest: Pair<String, Map<Trait, Int>>? = when {
        latestReview != null && (latestAssess == null || latestReview.timestamp > latestAssess.createdAt) ->
            "Weekly review" to Assessment.ratingsToScores(TraitCodec.decode(latestReview.ratings))
        latestAssess != null -> "Reassessment" to TraitCodec.decode(latestAssess.scores)
        else -> null
    }

    val milestones = listOf(
        Milestone("First check-in", "Started listening to yourself", checkCount >= 1),
        Milestone("Seven check-ins", "A habit of self-awareness", checkCount >= 7),
        Milestone("25 tasks completed", "Consistent action", doneCount >= 25),
        Milestone("100 tasks completed", "Discipline in motion", doneCount >= 100),
        Milestone("Foundation complete", "Basic habits in place", (state?.stage?.ordinal ?: 0) >= Stage.TRANSFORMATION.ordinal),
        Milestone("Maintenance stage", "Sustaining what you built", (state?.stage?.ordinal ?: 0) >= Stage.MAINTENANCE.ordinal),
        Milestone("10 reset sessions", "Tools for hard moments", sessionCount >= 10),
        Milestone("5 thought records", "Questioning unhelpful thoughts", thoughts.size >= 5),
        Milestone("5 emotion reflections", "Naming what you feel", emotions.size >= 5),
        Milestone("First weekly review", "Looking back to move forward", reviews.isNotEmpty()),
        Milestone("Programme complete", "Finished a full programme", state?.complete == true),
    )

    LazyColumn(
        Modifier.fillMaxSize().background(P.c.bg).statusBarsPadding(),
        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        block { Heading("Progress", "Your personal evolution, in your own words and numbers.") }
        state?.let { st ->
            block {
                ModeCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(st.progress, 64.dp, color = Color(st.mix.color)) { Text("${(st.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = P.c.text) }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("${st.mix.title} Mode · ${st.stage.label}", style = MaterialTheme.typography.titleMedium, color = P.c.text)
                            Text(if (st.complete) "Programme complete" else "Day ${st.dayNumber} of ${st.program.durationDays}", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                        }
                    }
                }
            }
        }
        block {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("${todayTasks.count { it.status == "DONE" }}/${todayTasks.size}", "Today's routine", Modifier.weight(1f))
                StatTile("$weekRate%", "7-day completion", Modifier.weight(1f))
                StatTile(habitConsistency?.let { "$it%" } ?: "—", "Habit consistency", Modifier.weight(1f))
            }
        }
        block {
            ModeCard {
                Label("Development areas")
                Spacer(Modifier.height(4.dp))
                Text("Self-reported indicators — not a validated psychological measurement.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                if (initial == null) Empty("Complete the assessment to see your profile.")
                else {
                    val series = buildList {
                        add(RadarSeries(Trait.entries.map { (TraitCodec.decode(initial.scores)[it] ?: 50).toFloat() }, P.c.text2, "Initial", dashed = latest != null))
                        latest?.let { (l, m) -> add(RadarSeries(Trait.entries.map { (m[it] ?: 50).toFloat() }, P.c.accent, l)) }
                    }
                    RadarChart(Trait.entries.map { it.short }, series)
                    Legend(series.map { it.label to it.color })
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton("Weekly review", Modifier.weight(1f)) { nav.push(Route.WeeklyReview) }
                        SecondaryButton("Reassess", Modifier.weight(1f)) { nav.push(Route.Reassess) }
                    }
                }
            }
        }
        block {
            ModeCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label("Trends", Modifier.weight(1f))
                    for (r in listOf(14, 30)) { SelectChip("${r}d", range == r) { range = r }; Spacer(Modifier.width(6.dp)) }
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in listOf("Mood", "Energy", "Sleep", "Stress", "Focus", "Motivation")) SelectChip(m, metric == m) { metric = m }
                }
                Spacer(Modifier.height(14.dp))
                val values = when (metric) {
                    "Energy" -> series { it.energy }; "Sleep" -> series { it.sleep }; "Stress" -> series { it.stress }
                    "Focus" -> series { it.focus }; "Motivation" -> series { it.motivation }; else -> series { it.mood }
                }
                if (values.all { it == null }) Empty("Check in daily to see your ${metric.lowercase()} trend.")
                else {
                    LineChart(values, 1f, 5f, if (metric == "Stress") P.c.warning else P.c.accent, labels = labels)
                    val known = values.filterNotNull()
                    Text("Average ${"%.1f".format(known.average())} / 5 over ${known.size} day${if (known.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                }
            }
        }
        block {
            ModeCard {
                Label("Sleep hours")
                Spacer(Modifier.height(12.dp))
                val hours = days.map { d -> byDay[d]?.map { it.sleepHours }?.filter { it > 0 }?.maxOrNull() ?: 0f }
                if (hours.all { it == 0f }) Empty("Log hours slept in your morning check-in.")
                else {
                    BarChart(hours, 10f, P.c.success)
                    val k = hours.filter { it > 0 }
                    Spacer(Modifier.height(6.dp))
                    Text("Average ${"%.1f".format(k.average())} h", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                }
            }
        }
        block {
            ModeCard {
                Label("Focus minutes")
                Spacer(Modifier.height(12.dp))
                val mins = days.map { d -> sessions.filter { it.epochDay == d && it.tool == "FOCUS" }.sumOf { it.seconds } / 60f }
                if (mins.all { it == 0f }) Empty("Complete focus sessions to see your deep-work time.")
                else {
                    BarChart(mins, (mins.maxOrNull() ?: 60f).coerceAtLeast(30f), P.c.accent)
                    Spacer(Modifier.height(6.dp))
                    Text("${mins.sum().toInt()} minutes in the last $range days", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                }
            }
        }
        block {
            ModeCard {
                Label("Routine completion")
                Spacer(Modifier.height(12.dp))
                val rates = days.map { d -> tasks.filter { it.epochDay == d }.let { l -> if (l.isEmpty()) 0f else l.count { it.status == "DONE" }.toFloat() / l.size } }
                BarChart(rates, 1f, P.c.accent)
            }
        }
        block {
            ModeCard(onClick = { nav.push(Route.Habits) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Habits", style = MaterialTheme.typography.titleMedium, color = P.c.text)
                        Text(if (habits.isEmpty()) "Add habits to build or reduce" else "${habits.size} tracked · ${habitConsistency ?: 0}% consistency", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                    Text("Open", color = P.c.accent, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        block {
            ModeCard(onClick = { nav.push(Route.Goals) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Current goals", style = MaterialTheme.typography.titleMedium, color = P.c.text)
                        val open = goals.filter { !it.done }
                        if (open.isEmpty()) Text("Set a goal to give your programme direction", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                        else for (g in open.take(3)) Text("• ${g.title}", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                    Text("Open", color = P.c.accent, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        block {
            ModeCard {
                Label("Milestones · ${milestones.count { it.reached }}/${milestones.size}")
                Spacer(Modifier.height(8.dp))
                for (m in milestones) Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (m.reached) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (m.reached) P.c.accent else P.c.border, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(m.title, style = MaterialTheme.typography.titleSmall, color = if (m.reached) P.c.text else P.c.text2)
                        Text(m.detail, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                }
            }
        }
        block {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("Weekly reflections", Modifier.weight(1f))
                TextButton(onClick = { nav.push(Route.WeeklyReview) }) { Text("New review", color = P.c.accent) }
            }
        }
        if (reviews.isEmpty()) block { Empty("Your weekly reviews will appear here.") }
        for (r in reviews.take(6)) block(key = "rev_${r.id}") { ReviewCard(r) }
    }
}

@Composable
private fun ReviewCard(r: WeeklyReviewEntity) {
    ModeCard {
        Row {
            Text("Week of ${LocalDate.ofEpochDay(r.weekStartEpochDay).format(SHORT)}", style = MaterialTheme.typography.titleSmall, color = P.c.text, modifier = Modifier.weight(1f))
            Text("${r.overall}/5", style = MaterialTheme.typography.titleSmall, color = P.c.accent)
        }
        if (r.wins.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text("Wins: ${r.wins}", style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
        if (r.challenges.isNotBlank()) Text("Challenges: ${r.challenges}", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
        if (r.lessons.isNotBlank()) Text("Lessons: ${r.lessons}", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
        if (r.nextFocus.isNotBlank()) Text("Next focus: ${r.nextFocus}", style = MaterialTheme.typography.bodySmall, color = P.c.accent)
    }
}

@Composable
fun WeeklyReviewScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val today = remember { Clock.todayEpoch() }
    val checks by repo.dao.checkInsSinceFlow(today - 6).collectAsState(initial = emptyList())
    val tasks by repo.dao.tasksBetweenFlow(today - 6, today).collectAsState(initial = emptyList())
    var ratings by remember { mutableStateOf(mapOf<Trait, Int>()) }
    var overall by remember { mutableIntStateOf(0) }
    var wins by remember { mutableStateOf("") }
    var challenges by remember { mutableStateOf("") }
    var lessons by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    val valid = overall > 0 && ratings.size == Trait.entries.size

    Screen("Weekly review", nav::pop) {
        block {
            ModeCard {
                Label("Your week in numbers")
                Spacer(Modifier.height(8.dp))
                val done = tasks.count { it.status == "DONE" }
                InfoRow("Tasks completed", "$done of ${tasks.size}")
                InfoRow("Check-ins", "${checks.size}")
                if (checks.isNotEmpty()) {
                    InfoRow("Average mood", "%.1f / 5".format(checks.map { it.mood }.average()))
                    InfoRow("Average stress", "%.1f / 5".format(checks.map { it.stress }.average()))
                    val s = checks.map { it.sleep }.filter { it > 0 }
                    if (s.isNotEmpty()) InfoRow("Average sleep quality", "%.1f / 5".format(s.average()))
                }
            }
        }
        block { ModeCard { RatingRow("Overall, how was this week?", overall, "Very hard", "Very good") { overall = it } } }
        block {
            Label("Rate yourself this week")
            Spacer(Modifier.height(4.dp))
            Text("Self-ratings appear on your Progress radar so you can compare with your starting point.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
        }
        for (t in Trait.entries) block(key = t.name) {
            ModeCard(padding = 14.dp) { RatingRow(t.label, ratings[t] ?: 0, "Struggling", "Strong") { ratings = ratings + (t to it) } }
        }
        block { ModeTextField(wins, { wins = it.take(600) }, "What went well?", minLines = 2) }
        block { ModeTextField(challenges, { challenges = it.take(600) }, "What was difficult?", minLines = 2) }
        block { ModeTextField(lessons, { lessons = it.take(600) }, "What did you learn?", minLines = 2) }
        block { ModeTextField(next, { next = it.take(300) }, "One focus for next week", singleLine = true) }
        block {
            PrimaryButton("Save review", Modifier.fillMaxWidth(), enabled = valid) {
                scope.launch {
                    repo.dao.insertReview(
                        WeeklyReviewEntity(
                            timestamp = Clock.now(), weekStartEpochDay = Clock.weekStart(today), ratings = TraitCodec.encode(ratings),
                            wins = wins.trim(), challenges = challenges.trim(), lessons = lessons.trim(), nextFocus = next.trim(), overall = overall,
                        )
                    )
                    if (next.isNotBlank()) repo.dao.insertGoal(GoalEntity(title = next.trim(), trait = Trait.DISCIPLINE.name, createdAt = Clock.now()))
                    // A hard week eases next week's routine automatically through the adaptive engine; a very hard one also lowers intensity.
                    val st = repo.programState()
                    if (overall <= 1 && st != null && st.program.intensity > 1) repo.updateProgramSettings(st.program.intensity - 1, st.program.durationDays)
                    nav.pop()
                }
            }
            if (!valid) { Spacer(Modifier.height(6.dp)); Text("Rate the week and every area to save.", style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
        }
    }
}

@Composable
fun GoalsScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val goals by repo.dao.goalsFlow().collectAsState(initial = emptyList())
    var title by remember { mutableStateOf("") }
    var trait by remember { mutableStateOf(Trait.DISCIPLINE) }
    val fmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    Screen("Goals", nav::pop) {
        block {
            ModeCard {
                ModeTextField(title, { title = it.take(120) }, "A specific goal", singleLine = true)
                Spacer(Modifier.height(10.dp))
                TraitChips(trait) { trait = it }
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Add goal", Modifier.fillMaxWidth(), enabled = title.isNotBlank()) {
                    scope.launch { repo.dao.insertGoal(GoalEntity(title = title.trim(), trait = trait.name, createdAt = Clock.now())); title = "" }
                }
            }
        }
        if (goals.isEmpty()) block { Empty("No goals yet. Good goals are specific and within your control.") }
        for (g in goals) block(key = g.id) {
            ModeCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { scope.launch { repo.dao.updateGoal(g.copy(done = !g.done, doneAt = if (!g.done) Clock.now() else 0)) } }) {
                        Icon(if (g.done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, if (g.done) "Mark not done" else "Mark done", tint = if (g.done) P.c.success else P.c.text2)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(g.title, style = MaterialTheme.typography.titleSmall, color = if (g.done) P.c.text2 else P.c.text)
                        Text("${Trait.of(g.trait)?.short ?: ""} · ${if (g.done) "Achieved " + fmt.format(Date(g.doneAt)) else "Added " + fmt.format(Date(g.createdAt))}", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                    }
                    TextButton(onClick = { scope.launch { repo.dao.deleteGoal(g.id) } }) { Text("×", color = P.c.text2) }
                }
            }
        }
    }
}
