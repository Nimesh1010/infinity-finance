package com.infinitygroup.discipline.data

import androidx.room.withTransaction
import com.infinitygroup.discipline.core.Badges
import com.infinitygroup.discipline.core.GoalMath
import com.infinitygroup.discipline.core.GoalSource
import com.infinitygroup.discipline.core.HabitStatus
import com.infinitygroup.discipline.core.Insights
import com.infinitygroup.discipline.core.Streaks
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class InfinityRepository(val db: InfinityDatabase) {
    val dao = db.dao()

    /** Emits the current local date and again whenever it changes, including after a timezone change. */
    val today: Flow<LocalDate> = flow {
        while (true) {
            emit(LocalDate.now())
            delay(15_000)
        }
    }.distinctUntilChanged()

    // ---- Habits ----

    suspend fun createHabit(habit: Habit, rule: HabitRuleVersion): Long = db.withTransaction {
        val id = dao.insertHabit(habit.copy(id = 0, sortOrder = dao.nextOrder()))
        dao.saveRule(rule.copy(habitId = id, effectiveFrom = habit.startDate))
        id
    }

    /** Rule changes apply from today. Earlier days keep the version they were scored with. */
    suspend fun updateHabit(habit: Habit, rule: HabitRuleVersion) = db.withTransaction {
        dao.updateHabit(habit)
        val from = maxOf(LocalDate.now(), habit.startDate)
        val versions = dao.rulesNow().filter { it.habitId == habit.id }
        val current = versions.lastOrNull { it.effectiveFrom <= from }
        if (current == null || current.copy(effectiveFrom = from) != rule.copy(habitId = habit.id, effectiveFrom = from)) {
            dao.saveRule(rule.copy(habitId = habit.id, effectiveFrom = from))
        }
        // A start date moved earlier needs rules from that date.
        val first = versions.firstOrNull()
        if (first != null && habit.startDate < first.effectiveFrom) dao.saveRule(first.copy(effectiveFrom = habit.startDate))
    }

    /** Archiving stops scheduling from today and keeps all history. */
    suspend fun archiveHabit(id: Long) = db.withTransaction {
        val habit = dao.habit(id) ?: return@withTransaction
        dao.updateHabit(habit.copy(archivedAt = Instant.now()))
        suspendRule(id, true)
    }

    suspend fun restoreHabit(id: Long) = db.withTransaction {
        val habit = dao.habit(id) ?: return@withTransaction
        dao.updateHabit(habit.copy(archivedAt = null))
        suspendRule(id, false)
    }

    private suspend fun suspendRule(id: Long, suspended: Boolean) {
        val rule = latestRule(id) ?: return
        dao.saveRule(rule.copy(effectiveFrom = maxOf(LocalDate.now(), rule.effectiveFrom), suspended = suspended))
    }

    suspend fun deleteHabit(id: Long) = dao.deleteHabit(id)

    suspend fun reorder(ids: List<Long>) = db.withTransaction { ids.forEachIndexed { i, id -> dao.setOrder(id, i) } }

    suspend fun setWeights(weights: Map<Long, Int>) = db.withTransaction {
        weights.forEach { (id, weight) ->
            val rule = latestRule(id) ?: return@forEach
            if (rule.weight != weight) dao.saveRule(rule.copy(effectiveFrom = maxOf(LocalDate.now(), rule.effectiveFrom), weight = weight))
        }
    }

    suspend fun latestRule(habitId: Long) = dao.rulesNow().lastOrNull { it.habitId == habitId }

    // ---- Daily records ----

    /** Saves or clears a day's record, keeps any linked recovery tracker in step and rescores past days. */
    suspend fun record(habitId: Long, date: LocalDate, log: HabitLog?) = db.withTransaction {
        if (log == null) dao.deleteLog(habitId, date) else dao.saveLog(log.copy(habitId = habitId, date = date, updatedAt = Instant.now()))
        dao.trackerForHabit(habitId)?.let { tracker ->
            if (log?.confirmed == true) dao.confirmDay(ConfirmedDay(tracker.id, date)) else dao.unconfirmDay(tracker.id, date)
        }
        rescore(date)
    }

    suspend fun confirmTrackerDay(tracker: RecoveryTracker, date: LocalDate, confirmed: Boolean) {
        val habitId = tracker.linkedHabitId
        if (habitId != null) {
            record(habitId, date, if (confirmed) HabitLog(habitId, date, confirmed = true) else null)
        } else if (confirmed) dao.confirmDay(ConfirmedDay(tracker.id, date)) else dao.unconfirmDay(tracker.id, date)
        awardBadges()
    }

    /** Resets only this tracker's consecutive streak; other days and earlier achievements stay. */
    suspend fun recordSetback(event: RecoveryEvent) = db.withTransaction {
        // Keep any badge reached before this moment.
        awardBadges(event.occurredAt)
        dao.insertEvent(event)
        dao.unconfirmDay(event.trackerId, event.localDate)
        val habitId = dao.trackersNow().firstOrNull { it.id == event.trackerId }?.linkedHabitId
        if (habitId != null) {
            dao.saveLog(HabitLog(habitId, event.localDate, missed = true))
            rescore(event.localDate)
        }
    }

    suspend fun deleteEvent(event: RecoveryEvent) = db.withTransaction {
        dao.deleteEvent(event.id)
        val stillHas = dao.eventsNow().any { it.trackerId == event.trackerId && it.localDate == event.localDate }
        val habitId = dao.trackersNow().firstOrNull { it.id == event.trackerId }?.linkedHabitId
        if (!stillHas && habitId != null) {
            dao.deleteLog(habitId, event.localDate)
            rescore(event.localDate)
        }
    }

    // ---- Scores ----

    private suspend fun evaluator(from: LocalDate, to: LocalDate) =
        Evaluator(dao.habitsNow(), dao.rulesNow(), dao.logsNow(from, to), LocalDate.now())

    private fun Evaluator.finalised(date: LocalDate): DailyScore {
        val result = score(date)
        return DailyScore(date, result.score, result.completedWeight, result.applicableWeight, Instant.now())
    }

    private suspend fun rescore(date: LocalDate) {
        if (date < LocalDate.now()) dao.saveScores(listOf(evaluator(date, date).finalised(date)))
    }

    /** Finalises every ended day that has no score yet, then awards any new badges. */
    suspend fun catchUp() {
        db.withTransaction {
            val start = dao.profileNow()?.createdOn ?: return@withTransaction
            val yesterday = LocalDate.now().minusDays(1)
            val known = dao.scoresNow().map { it.date }.toSet()
            val missing = Evaluator.days(start, yesterday).filter { it !in known }
            if (missing.isNotEmpty()) {
                val evaluator = evaluator(missing.first(), missing.last())
                dao.saveScores(missing.map { evaluator.finalised(it) })
            }
        }
        awardBadges()
        completeGoals()
    }

    suspend fun awardBadges(at: Instant = Instant.now()) {
        val events = dao.eventsNow()
        val new = mutableListOf<Achievement>()
        for (tracker in dao.trackersNow()) {
            if (!tracker.active) continue
            val streak = Streaks.abstinence(tracker.startedAt, events.filter { it.trackerId == tracker.id }.map { it.occurredAt }, at)
            Badges.earned(streak.longest).mapTo(new) { Achievement("tracker-${tracker.id}-$it", tracker.id, it, Instant.now()) }
        }
        val consistency = Streaks.consistency(dao.scoresNow().map { it.score }, null)
        Badges.earned(consistency.longest).mapTo(new) { Achievement("consistency-$it", null, it, Instant.now()) }
        dao.addAchievements(new)
    }

    // ---- Goals ----

    suspend fun saveGoal(goal: Goal, milestones: List<Long>): Long = db.withTransaction {
        val id = if (goal.id == 0L) dao.insertGoal(goal) else goal.id.also { dao.updateGoal(goal) }
        dao.clearMilestones(id)
        dao.insertMilestones(milestones.distinct().map { Milestone(goalId = id, value = it) })
        completeGoals()
        id
    }

    /** Current value of a goal in hundredths, calculated from records unless the goal is manual. */
    fun goalValue(goal: Goal, data: GoalData): Long = when (goal.source) {
        GoalSource.MANUAL -> goal.currentValue
        GoalSource.TRACKER_STREAK -> data.trackers.firstOrNull { it.id == goal.sourceId }?.let { t ->
            Streaks.abstinence(t.startedAt, data.events.filter { it.trackerId == t.id }.map { it.occurredAt }, data.now).current * 100L
        } ?: 0
        GoalSource.HABIT_COMPLETIONS -> data.completedDays[goal.sourceId]?.let { it * 100L } ?: 0
        GoalSource.MONTHLY_DISCIPLINE -> data.monthAverage?.let { Math.round(it * 100) } ?: 0
    }

    suspend fun goalData(): GoalData {
        val today = LocalDate.now()
        val habits = dao.habitsNow()
        val start = habits.minOfOrNull { it.startDate } ?: today
        val evaluator = evaluator(start, today)
        val month = YearMonth.from(today)
        return GoalData(
            trackers = dao.trackersNow(),
            events = dao.eventsNow(),
            completedDays = habits.associate { h ->
                h.id to Evaluator.days(h.startDate, today).count { evaluator.status(h, it) == HabitStatus.COMPLETED }
            },
            monthAverage = Insights.average(dao.scoresNow().filter { YearMonth.from(it.date) == month }.map { it.score }),
            now = Instant.now(),
        )
    }

    private suspend fun completeGoals() {
        val data = goalData()
        val today = LocalDate.now()
        for (goal in dao.goalsNow()) {
            if (goal.completedAt != null) continue
            // A monthly average can only be judged once the month is over.
            if (goal.source == GoalSource.MONTHLY_DISCIPLINE) {
                val previous = YearMonth.from(today).minusMonths(1)
                if (YearMonth.from(goal.createdOn) > previous) continue
                val average = Insights.average(dao.scoresNow().filter { YearMonth.from(it.date) == previous }.map { it.score })
                if (average != null && average * 100 >= goal.targetValue) dao.completeGoal(goal.id, Instant.now())
            } else if (GoalMath.progress(goal.startValue, goalValue(goal, data), goal.targetValue) >= 1f) {
                dao.completeGoal(goal.id, Instant.now())
            }
        }
    }

}

data class GoalData(
    val trackers: List<RecoveryTracker>,
    val events: List<RecoveryEvent>,
    val completedDays: Map<Long, Int>,
    val monthAverage: Double?,
    val now: Instant,
)
