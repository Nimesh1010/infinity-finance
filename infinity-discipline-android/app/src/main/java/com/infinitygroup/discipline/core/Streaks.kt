package com.infinitygroup.discipline.core

import java.time.Duration
import java.time.Instant

data class StreakResult(val current: Int, val longest: Int)

object Streaks {
    /** A day counts towards the consistency streak from this score upwards. */
    const val CONSISTENT_SCORE = 70.0

    /**
     * Streak over statuses ordered oldest to newest, the last being today.
     * Excused and unscheduled days neither extend nor break it. A day still pending does not break it.
     */
    fun habit(statuses: List<HabitStatus>): StreakResult {
        var run = 0
        var longest = 0
        for (s in statuses) when (s) {
            HabitStatus.COMPLETED -> { run++; if (run > longest) longest = run }
            HabitStatus.MISSED, HabitStatus.PARTIAL -> run = 0
            HabitStatus.PENDING, HabitStatus.EXCUSED, HabitStatus.NOT_SCHEDULED -> Unit
        }
        return StreakResult(run, longest)
    }

    /**
     * Consistency streak over finalised scores, oldest to newest. Days without a score are skipped.
     * [todayScore] can only extend the streak, because the day is not over.
     */
    fun consistency(finalised: List<Double?>, todayScore: Double?): StreakResult {
        var run = 0
        var longest = 0
        for (s in finalised) {
            if (s == null) continue
            if (s >= CONSISTENT_SCORE) { run++; if (run > longest) longest = run } else run = 0
        }
        if (todayScore != null && todayScore >= CONSISTENT_SCORE) { run++; if (run > longest) longest = run }
        return StreakResult(run, longest)
    }

    /** Abstinence streaks in whole elapsed 24-hour days between recorded occurrences. */
    fun abstinence(startedAt: Instant, events: List<Instant>, now: Instant): StreakResult {
        val marks = (events.filter { it >= startedAt && it <= now } + startedAt).sorted()
        fun days(a: Instant, b: Instant) = Duration.between(a, b).toDays().toInt().coerceAtLeast(0)
        val current = days(marks.last(), now)
        val longest = marks.zipWithNext { a, b -> days(a, b) }.maxOrNull() ?: 0
        return StreakResult(current, maxOf(longest, current))
    }
}

object Badges {
    val DAYS = listOf(3, 7, 14, 21, 30, 60, 90, 180, 365)
    fun next(streak: Int): Int? = DAYS.firstOrNull { it > streak }
    fun earned(longest: Int): List<Int> = DAYS.filter { it <= longest }
}
