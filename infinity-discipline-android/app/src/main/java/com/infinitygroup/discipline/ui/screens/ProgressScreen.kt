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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.time.DayOfWeek
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.ZoneOffset
import kotlin.math.roundToInt

private enum class Period { WEEK, MONTH, QUARTER, THIS_MONTH, THIS_YEAR, ALL, CUSTOM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(go: (String) -> Unit) {
    val vm = infinityViewModel(::ProgressViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val today = snap.today
    val now = rememberNow()
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var customFrom by rememberSaveable { mutableStateOf(today.minusDays(29)) }
    var customTo by rememberSaveable { mutableStateOf(today) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val yesterday = today.minusDays(1)
    val (from, to) = when (period) {
        Period.WEEK -> today.minusDays(7) to yesterday
        Period.MONTH -> today.minusDays(30) to yesterday
        Period.QUARTER -> today.minusDays(90) to yesterday
        Period.THIS_MONTH -> today.withDayOfMonth(1) to today
        Period.THIS_YEAR -> today.withDayOfYear(1) to today
        Period.ALL -> snap.profile.createdOn to today
        Period.CUSTOM -> customFrom to customTo
    }
    Page(stringResource(R.string.progress)) {
        Pills(
            Period.entries, { it == period },
            {
                when (it) {
                    Period.WEEK -> stringResource(R.string.n7_days); Period.MONTH -> stringResource(R.string.n30_days); Period.QUARTER -> stringResource(R.string.n90_days)
                    Period.THIS_MONTH -> stringResource(R.string.this_month); Period.THIS_YEAR -> stringResource(R.string.this_year); Period.ALL -> stringResource(R.string.all_time); Period.CUSTOM -> stringResource(R.string.custom)
                }
            },
        ) { if (it == Period.CUSTOM) picking = true else period = it }
        if (period == Period.CUSTOM) Muted(stringResource(R.string.x_to_x, shortDate(from), shortDate(to)))

        val scored = snap.finalised.filter { it.date in from..to && it.score != null }
        SectionTitle(stringResource(R.string.discipline_score))
        if (scored.size < Insights.MIN_FOR_TREND) EmptyState(
            stringResource(R.string.not_enough_days_yet), stringResource(R.string.the_trend_appears_after_x_finished, Insights.MIN_FOR_TREND),
        ) else Panel {
            Text("${scored.mapNotNull { it.score }.average().roundToInt()}%", style = MaterialTheme.typography.displaySmall)
            Muted(stringResource(R.string.average_over_x_scored_days, scored.size))
            Spacer(Modifier.height(16.dp))
            ScoreChart(scored, scored.first().date, scored.last().date)
        }
        Panel {
            fun percent(v: Double?) = v?.let { "${it.roundToInt()}%" } ?: "–"
            StatGrid(
                listOf(
                    percent(snap.weekAverage) to stringResource(R.string.last_7_days),
                    percent(snap.average(today.withDayOfMonth(1), today)) to stringResource(R.string.this_month_target_85),
                    percent(snap.average(today.withDayOfYear(1), today)) to stringResource(R.string.this_year),
                    dayCount(snap.consistency.longest) to stringResource(R.string.longest_streak_at_70_or_above),
                )
            )
        }

        SectionTitle(stringResource(R.string.last_365_days))
        Panel { Heatmap(snap) }

        val rates = snap.activeHabits.map { it to snap.evaluator.completionRate(it, from, to) }.filter { it.second.second > 0 }
        if (rates.isNotEmpty()) {
            SectionTitle(stringResource(R.string.habit_completion))
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    rates.sortedByDescending { (_, r) -> r.first.toDouble() / r.second }.forEach { (habit, r) ->
                        Column(Modifier.clickable { go("habit/${habit.id}") }) {
                            Row { Text(habit.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Muted(stringResource(R.string.x_of_x_days, r.first, r.second)) }
                            Spacer(Modifier.height(8.dp))
                            ThinBar(r.first.toFloat() / r.second)
                        }
                    }
                }
            }
        }

        if (snap.activeTrackers.isNotEmpty()) {
            SectionTitle(stringResource(R.string.recovery), stringResource(R.string.open)) { go("recovery") }
            Panel {
                snap.activeTrackers.forEach { t ->
                    val s = snap.stats(t, now)
                    DetailLine(t.name, stringResource(R.string.x_longest_x, dayCount(s.streak.current), s.streak.longest))
                }
            }
        }

        val urges = snap.urgeInsight(today.minusDays(6))
        if (urges.total > 0) {
            SectionTitle(stringResource(R.string.urges_this_week))
            Panel {
                DetailLine(stringResource(R.string.recorded), "${urges.total}")
                DetailLine(stringResource(R.string.managed), "${urges.managed}")
                urges.averageDrop?.let { DetailLine(stringResource(R.string.average_drop_in_strength), number(it).replace("-", "−")) }
                urges.commonTrigger?.let { DetailLine(stringResource(R.string.most_common_trigger), it.label()) }
                urges.vulnerableTime?.let { DetailLine(stringResource(R.string.most_frequent_time), it.label()) }
                if (urges.total < Insights.MIN_FOR_PATTERN) Muted(stringResource(R.string.patterns_appear_after_x_recorded_urges, Insights.MIN_FOR_PATTERN))
            }
        }

        SectionTitle(stringResource(R.string.how_this_is_calculated))
        Panel { Muted(stringResource(R.string.daily_score_100_completed_weight_applicable)) }
    }
    if (picking) {
        val state = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                val a = state.selectedStartDateMillis
                val b = state.selectedEndDateMillis
                TextButton({
                    if (a != null && b != null) {
                        customFrom = Instant.ofEpochMilli(a).atZone(ZoneOffset.UTC).toLocalDate()
                        customTo = Instant.ofEpochMilli(b).atZone(ZoneOffset.UTC).toLocalDate()
                        period = Period.CUSTOM
                    }
                    picking = false
                }, enabled = a != null && b != null) { Text(stringResource(R.string.apply)) }
            },
            dismissButton = { TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DateRangePicker(state, Modifier.weight(1f), title = null) }
    }
}

@Composable
private fun ScoreChart(scores: List<DailyScore>, from: LocalDate, to: LocalDate) {
    val p = LocalPalette.current
    val label = stringResource(R.string.daily_scores_from_x_to_x, shortDate(from), shortDate(to))
    Row {
        Column(Modifier.height(150.dp).padding(end = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            listOf("100", "50", "0").forEach { Text(it, color = p.muted, style = MaterialTheme.typography.labelSmall) }
        }
        Canvas(Modifier.weight(1f).height(150.dp).padding(vertical = 7.dp).semantics { contentDescription = label }) {
            val span = ChronoUnit.DAYS.between(from, to).coerceAtLeast(1).toFloat()
            fun at(s: DailyScore) = Offset(size.width * ChronoUnit.DAYS.between(from, s.date) / span, size.height * (1 - (s.score ?: 0.0).toFloat() / 100))
            listOf(0f, .5f, 1f).forEach { drawLine(p.line, Offset(0f, size.height * it), Offset(size.width, size.height * it), 1.dp.toPx()) }
            val path = Path().apply { scores.forEachIndexed { i, s -> at(s).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
            drawPath(path, p.accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (scores.size <= 31) scores.forEach { drawCircle(p.accent, 3.dp.toPx(), at(it)) }
        }
    }
    Row(Modifier.padding(top = 6.dp)) {
        Text(shortDate(from), Modifier.weight(1f), color = p.muted, style = MaterialTheme.typography.labelSmall)
        Text(shortDate(to), color = p.muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Heatmap(snap: Snapshot) {
    val p = LocalPalette.current
    val scores = remember(snap) { snap.finalised.associate { it.date to it.score } }
    val first = snap.today.minusDays(364).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weeks = (ChronoUnit.DAYS.between(first, snap.today) / 7 + 1).toInt()
    val scroll = rememberScrollState(Int.MAX_VALUE)
    val scoredDays = scores.values.count { it != null }
    val label = stringResource(R.string.x_scored_days_in_the_last, scoredDays)
    Box(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
        Canvas(Modifier.size((weeks * 16).dp, 112.dp).semantics { contentDescription = label }) {
            val step = 16.dp.toPx()
            val cell = 13.dp.toPx()
            var date = first
            while (date <= snap.today) {
                val index = ChronoUnit.DAYS.between(first, date).toInt()
                val score = scores[date]
                val color = if (score == null) p.surface else lerp(p.line, p.accent, (score / 100).toFloat())
                drawRoundRect(color, Offset(index / 7 * step, index % 7 * step), Size(cell, cell), CornerRadius(3.dp.toPx()))
                date = date.plusDays(1)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Muted(stringResource(R.string.each_square_is_a_day_with))
}
