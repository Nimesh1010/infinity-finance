package com.infinitygroup.discipline.data

import com.infinitygroup.discipline.core.HabitEntry
import com.infinitygroup.discipline.core.HabitRule
import com.infinitygroup.discipline.core.HabitStatus
import com.infinitygroup.discipline.core.ScoreResult
import com.infinitygroup.discipline.core.ScoringEngine
import com.infinitygroup.discipline.core.StreakResult
import com.infinitygroup.discipline.core.Streaks
import com.infinitygroup.discipline.core.Weekdays
import java.time.LocalDate

fun HabitLog.entry() = HabitEntry(value, confirmed, missed, excused)

/** Applies the rules in force on a given day to what was recorded for that day. */
class Evaluator(
    private val habits: List<Habit>,
    rules: List<HabitRuleVersion>,
    logs: List<HabitLog>,
    private val today: LocalDate,
) {
    private val rulesByHabit = rules.groupBy { it.habitId }.mapValues { (_, v) -> v.sortedBy { it.effectiveFrom } }
    private val logsByKey = logs.associateBy { it.habitId to it.date }

    fun version(habitId: Long, date: LocalDate): HabitRuleVersion? =
        rulesByHabit[habitId]?.lastOrNull { it.effectiveFrom <= date }

    fun rule(habit: Habit, date: LocalDate): HabitRule? {
        val v = version(habit.id, date) ?: return null
        val inRange = !v.suspended && date >= habit.startDate && (habit.endDate == null || date <= habit.endDate)
        val day = date.dayOfWeek.value
        val recovery = Weekdays.contains(v.recoveryDays, day)
        return HabitRule(v.type, v.weight, v.target, inRange && (recovery || Weekdays.contains(v.scheduledDays, day)), recovery)
    }

    fun log(habitId: Long, date: LocalDate) = logsByKey[habitId to date]

    fun status(habit: Habit, date: LocalDate): HabitStatus {
        val rule = rule(habit, date) ?: return HabitStatus.NOT_SCHEDULED
        return ScoringEngine.status(rule, log(habit.id, date)?.entry(), dayIsOver = date < today)
    }

    fun completion(habit: Habit, date: LocalDate): Double =
        rule(habit, date)?.let { ScoringEngine.completion(it, log(habit.id, date)?.entry()) } ?: 0.0

    fun score(date: LocalDate): ScoreResult = ScoringEngine.score(
        habits.mapNotNull { h -> rule(h, date)?.let { it to log(h.id, date)?.entry() } }
    )

    fun streak(habit: Habit): StreakResult {
        if (habit.startDate > today) return StreakResult(0, 0)
        return Streaks.habit(days(habit.startDate, today).map { status(habit, it) })
    }

    /** Completed and applicable day counts, leaving out excused, unscheduled and still-pending days. */
    fun completionRate(habit: Habit, from: LocalDate, to: LocalDate): Pair<Int, Int> {
        val statuses = days(maxOf(from, habit.startDate), minOf(to, today)).map { status(habit, it) }
        return statuses.count { it == HabitStatus.COMPLETED } to
            statuses.count { it == HabitStatus.COMPLETED || it == HabitStatus.PARTIAL || it == HabitStatus.MISSED }
    }

    companion object {
        fun days(from: LocalDate, to: LocalDate): List<LocalDate> =
            if (from > to) emptyList() else generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList()
    }
}
