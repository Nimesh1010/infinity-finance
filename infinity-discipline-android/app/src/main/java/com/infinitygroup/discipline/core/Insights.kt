package com.infinitygroup.discipline.core

import java.time.LocalDate
import java.time.LocalTime

data class UrgeRecord(val initial: Int, val final: Int?, val trigger: Trigger?, val time: LocalTime, val managed: Boolean)

enum class DayPart { NIGHT, MORNING, AFTERNOON, EVENING }

data class UrgeInsight(
    val total: Int,
    val managed: Int,
    val averageDrop: Double?,
    val commonTrigger: Trigger?,
    val vulnerableTime: DayPart?,
)

object Insights {
    /** Patterns are only named once there is enough recorded to support them. */
    const val MIN_FOR_PATTERN = 3
    const val MIN_FOR_TREND = 3

    fun dayPart(time: LocalTime): DayPart = when (time.hour) {
        in 5..11 -> DayPart.MORNING
        in 12..16 -> DayPart.AFTERNOON
        in 17..20 -> DayPart.EVENING
        else -> DayPart.NIGHT
    }

    fun urges(records: List<UrgeRecord>): UrgeInsight {
        val drops = records.mapNotNull { r -> r.final?.let { r.initial - it } }
        return UrgeInsight(
            total = records.size,
            managed = records.count { it.managed },
            averageDrop = if (drops.isEmpty()) null else drops.average(),
            commonTrigger = leader(records.mapNotNull { it.trigger }),
            vulnerableTime = leader(records.map { dayPart(it.time) }),
        )
    }

    /** The single most frequent value, or null when there is too little data or a tie. */
    fun <T> leader(values: List<T>): T? {
        if (values.size < MIN_FOR_PATTERN) return null
        val counts = values.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
        return if (counts.size > 1 && counts[0].value == counts[1].value) null else counts[0].key
    }

    fun average(scores: List<Double?>): Double? = scores.filterNotNull().takeIf { it.isNotEmpty() }?.average()

    fun daysLeftInYear(date: LocalDate): Int = date.lengthOfYear() - date.dayOfYear
}

object GoalMath {
    /** Values are fixed-point hundredths. Works for goals that go up and goals that go down. */
    fun progress(start: Long, current: Long, target: Long): Float {
        if (start == target) return if (current >= target) 1f else 0f
        return ((current - start).toDouble() / (target - start)).coerceIn(0.0, 1.0).toFloat()
    }
}

object Reminders {
    /** True when [minute] falls in the sleeping window, which normally crosses midnight. */
    fun isQuiet(minute: Int, bedtime: Int, wake: Int): Boolean =
        if (bedtime == wake) false
        else if (bedtime > wake) minute >= bedtime || minute < wake
        else minute in bedtime until wake

    /** Next matching local date-time strictly after [from], or null for an empty mask. */
    fun next(from: java.time.LocalDateTime, minuteOfDay: Int, weekdays: Int): java.time.LocalDateTime? {
        for (offset in 0L..7L) {
            val day = from.toLocalDate().plusDays(offset)
            val at = day.atTime(minuteOfDay / 60, minuteOfDay % 60)
            if (at > from && Weekdays.contains(weekdays, day.dayOfWeek.value)) return at
        }
        return null
    }
}
