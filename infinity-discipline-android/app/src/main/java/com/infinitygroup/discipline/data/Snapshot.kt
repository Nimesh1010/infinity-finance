package com.infinitygroup.discipline.data

import com.infinitygroup.discipline.core.AvoidedEstimate
import com.infinitygroup.discipline.core.Badges
import com.infinitygroup.discipline.core.Insights
import com.infinitygroup.discipline.core.Savings
import com.infinitygroup.discipline.core.ScoreResult
import com.infinitygroup.discipline.core.StreakResult
import com.infinitygroup.discipline.core.Streaks
import com.infinitygroup.discipline.core.UrgeInsight
import com.infinitygroup.discipline.core.UrgeOutcome
import com.infinitygroup.discipline.core.UrgeRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

data class TrackerStats(
    val sinceLast: Duration,
    val hasOccurrence: Boolean,
    val streak: StreakResult,
    val successfulDays: Int,
    val eventsThisMonth: Int,
    /** Confirmed days out of the days tracked in the last 30, or null before the first full day. */
    val successRate: Int?,
    val savings: AvoidedEstimate?,
    val nextMilestone: Int?,
)

/** Everything the screens need, taken from the database at one moment. */
class Snapshot(
    val today: LocalDate,
    val profile: UserProfile,
    val habits: List<Habit>,
    val evaluator: Evaluator,
    scores: List<DailyScore>,
    val trackers: List<RecoveryTracker>,
    val events: List<RecoveryEvent>,
    val confirmed: List<ConfirmedDay>,
    val urges: List<UrgeSession>,
    val achievements: List<Achievement>,
) {
    /** Finalised scores only; today is always provisional. */
    val finalised: List<DailyScore> = scores.filter { it.date < today }
    private val byDate = finalised.associateBy { it.date }

    val activeHabits get() = habits.filter { it.archivedAt == null }
    val activeTrackers get() = trackers.filter { it.active }

    fun score(date: LocalDate): ScoreResult =
        byDate[date]?.let { ScoreResult(it.completedWeight, it.applicableWeight) } ?: evaluator.score(date)

    fun average(from: LocalDate, to: LocalDate): Double? =
        Insights.average(finalised.filter { it.date in from..to }.map { it.score })

    val weekAverage get() = average(today.minusDays(7), today.minusDays(1))

    val consistency: StreakResult by lazy { Streaks.consistency(finalised.map { it.score }, evaluator.score(today).score) }

    fun eventsOf(tracker: RecoveryTracker) = events.filter { it.trackerId == tracker.id }

    fun isConfirmed(tracker: RecoveryTracker, date: LocalDate) = confirmed.any { it.trackerId == tracker.id && it.date == date }

    fun savings(tracker: RecoveryTracker, now: Instant): AvoidedEstimate? {
        val baseline = tracker.baselinePerDay ?: return null
        val cost = tracker.unitCostMinor ?: return null
        return Savings.estimate(baseline, cost, tracker.startedAt, eventsOf(tracker).filter { it.occurredAt >= tracker.startedAt }.sumOf { it.quantity }, now)
    }

    fun stats(tracker: RecoveryTracker, now: Instant): TrackerStats {
        val own = eventsOf(tracker)
        val streak = Streaks.abstinence(tracker.startedAt, own.map { it.occurredAt }, now)
        val last = own.map { it.occurredAt }.filter { it <= now }.maxOrNull()?.takeIf { it > tracker.startedAt }
        val startDay = tracker.startedAt.atZone(ZoneId.systemDefault()).toLocalDate()
        val confirmedDays = confirmed.filter { it.trackerId == tracker.id }.map { it.date }
        // Ended days only, plus today once it has been confirmed or had a setback.
        val window = Evaluator.days(maxOf(startDay, today.minusDays(29)), today)
            .filter { it < today || it in confirmedDays || own.any { e -> e.localDate == it } }
        return TrackerStats(
            sinceLast = Duration.between(last ?: tracker.startedAt, now).coerceAtLeast(Duration.ZERO),
            hasOccurrence = last != null,
            streak = streak,
            successfulDays = confirmedDays.size,
            eventsThisMonth = own.count { it.localDate.year == today.year && it.localDate.month == today.month },
            successRate = if (window.isEmpty()) null else (100.0 * window.count { it in confirmedDays } / window.size).roundToInt(),
            savings = savings(tracker, now),
            nextMilestone = Badges.next(streak.current),
        )
    }

    fun totalSaved(now: Instant): Long? =
        activeTrackers.mapNotNull { savings(it, now)?.savedMinor }.takeIf { it.isNotEmpty() }?.sum()

    fun urgeInsight(from: LocalDate): UrgeInsight = Insights.urges(
        urges.filter { it.outcome != UrgeOutcome.IN_PROGRESS }.mapNotNull {
            val local = it.startedAt.atZone(ZoneId.systemDefault())
            if (local.toLocalDate() < from) null
            else UrgeRecord(it.initialIntensity, it.finalIntensity, it.trigger, local.toLocalTime(), it.outcome == UrgeOutcome.MANAGED)
        }
    )

    val sleepHabit get() = activeHabits.firstOrNull { it.systemKey == "sleep" }

    companion object {
        val FAR_PAST: LocalDate = LocalDate.of(2000, 1, 1)
        val FAR_FUTURE: LocalDate = LocalDate.of(2999, 12, 31)

        fun flow(repo: InfinityRepository): Flow<Snapshot> {
            val dao = repo.dao
            data class Base(val today: LocalDate, val profile: UserProfile?, val habits: List<Habit>, val rules: List<HabitRuleVersion>, val logs: List<HabitLog>)
            data class Recovery(val trackers: List<RecoveryTracker>, val events: List<RecoveryEvent>, val confirmed: List<ConfirmedDay>, val urges: List<UrgeSession>)
            val base = combine(repo.today, dao.profile(), dao.habits(), dao.rules(), dao.logs(FAR_PAST, FAR_FUTURE), ::Base)
            val recovery = combine(dao.trackers(), dao.events(), dao.confirmedDays(), dao.urges(), ::Recovery)
            return combine(base, recovery, dao.scores(), dao.achievements()) { b, r, scores, achievements ->
                Snapshot(
                    b.today, b.profile ?: UserProfile(), b.habits, Evaluator(b.habits, b.rules, b.logs, b.today), scores,
                    r.trackers, r.events, r.confirmed, r.urges, achievements,
                )
            }.flowOn(Dispatchers.Default)
        }
    }
}
