package com.infinitygroup.discipline.core

import kotlin.math.roundToInt

/** Weekdays are stored as a bit mask: Monday = bit 0 … Sunday = bit 6. */
object Weekdays {
    const val ALL = 0b1111111
    fun bit(isoDay: Int) = 1 shl (isoDay - 1)
    fun contains(mask: Int, isoDay: Int) = mask and bit(isoDay) != 0
}

/** The rules that applied to one habit on one particular day. */
data class HabitRule(
    val type: MeasurementType,
    val weight: Int,
    val target: Double?,
    val scheduled: Boolean,
    /** The day is a planned recovery day, completed by meeting recovery requirements. */
    val recoveryDay: Boolean = false,
)

/** What the user recorded for that day. A null log means nothing was recorded. */
data class HabitEntry(
    val value: Double? = null,
    val confirmed: Boolean = false,
    val missed: Boolean = false,
    val excused: Boolean = false,
)

data class ScoreResult(val completedWeight: Double, val applicableWeight: Double) {
    /** Null means "No score": nothing was applicable that day. */
    val score: Double? = if (applicableWeight > 0) 100.0 * completedWeight / applicableWeight else null
}

object ScoringEngine {

    /** Share of the habit's weight that was earned, always within 0..1. */
    fun completion(rule: HabitRule, entry: HabitEntry?): Double {
        if (entry == null || entry.excused || entry.missed) return 0.0
        if (rule.recoveryDay) return if (entry.confirmed) 1.0 else 0.0
        val target = rule.target
        return when (rule.type) {
            MeasurementType.YES_NO, MeasurementType.AVOIDANCE, MeasurementType.SCHEDULED ->
                if (entry.confirmed) 1.0 else 0.0

            MeasurementType.DURATION, MeasurementType.QUANTITY, MeasurementType.MINIMUM -> {
                val value = entry.value
                when {
                    value == null -> if (entry.confirmed) 1.0 else 0.0
                    target == null || target <= 0.0 -> if (value > 0) 1.0 else 0.0
                    else -> (value / target).coerceIn(0.0, 1.0)
                }
            }

            // Within the limit earns everything; beyond it, credit falls in line with the overshoot
            // and reaches zero at twice the limit.
            MeasurementType.MAXIMUM -> {
                val value = entry.value
                when {
                    value == null -> if (entry.confirmed) 1.0 else 0.0
                    target == null || target <= 0.0 -> if (value <= 0.0) 1.0 else 0.0
                    value <= target -> 1.0
                    else -> (1.0 - (value - target) / target).coerceIn(0.0, 1.0)
                }
            }
        }
    }

    fun status(rule: HabitRule, entry: HabitEntry?, dayIsOver: Boolean): HabitStatus {
        if (!rule.scheduled) return HabitStatus.NOT_SCHEDULED
        if (entry?.excused == true) return HabitStatus.EXCUSED
        if (entry?.missed == true) return HabitStatus.MISSED
        val done = completion(rule, entry)
        return when {
            done >= 1.0 -> HabitStatus.COMPLETED
            done > 0.0 -> HabitStatus.PARTIAL
            entry?.value != null && rule.type == MeasurementType.MAXIMUM -> HabitStatus.MISSED
            dayIsOver -> HabitStatus.MISSED
            else -> HabitStatus.PENDING
        }
    }

    fun score(items: List<Pair<HabitRule, HabitEntry?>>): ScoreResult {
        var done = 0.0
        var applicable = 0.0
        for ((rule, entry) in items) {
            if (!rule.scheduled || entry?.excused == true || rule.weight <= 0) continue
            applicable += rule.weight
            done += rule.weight * completion(rule, entry)
        }
        return ScoreResult(done, applicable)
    }

    fun rating(score: Double): DayRating = when (score.roundToInt()) {
        in 95..Int.MAX_VALUE -> DayRating.EXCEPTIONAL
        in 90..94 -> DayRating.EXCELLENT
        in 80..89 -> DayRating.STRONG
        in 70..79 -> DayRating.IMPROVING
        in 50..69 -> DayRating.ATTENTION
        else -> DayRating.RESET
    }
}
