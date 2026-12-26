package com.infinitygroup.discipline

import com.infinitygroup.discipline.core.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ScoringTest {
    private fun rule(type: MeasurementType, weight: Int = 10, target: Double? = null, scheduled: Boolean = true, recovery: Boolean = false) =
        HabitRule(type, weight, target, scheduled, recovery)

    @Test fun halfOfAFocusTargetEarnsHalfTheWeight() {
        val result = ScoringEngine.score(listOf(rule(MeasurementType.DURATION, 15, 240.0) to HabitEntry(value = 120.0)))
        assertEquals(7.5, result.completedWeight, 1e-9)
        assertEquals(50.0, result.score!!, 1e-9)
    }

    @Test fun contributionIsCappedAtTheFullWeight() =
        assertEquals(1.0, ScoringEngine.completion(rule(MeasurementType.QUANTITY, target = 10.0), HabitEntry(value = 45.0)), 0.0)

    @Test fun defaultWeightsWithEverythingDoneScoreOneHundred() {
        val weights = listOf(5, 10, 15, 15, 10, 10, 15, 5, 10, 5)
        assertEquals(100, weights.sum())
        assertEquals(100.0, ScoringEngine.score(weights.map { rule(MeasurementType.YES_NO, it) to HabitEntry(confirmed = true) }).score!!, 1e-9)
    }

    @Test fun excusedAndUnscheduledHabitsLeaveTheDenominator() {
        val result = ScoringEngine.score(
            listOf(
                rule(MeasurementType.YES_NO, 10) to HabitEntry(confirmed = true),
                rule(MeasurementType.YES_NO, 40) to HabitEntry(excused = true),
                rule(MeasurementType.YES_NO, 50, scheduled = false) to null,
            )
        )
        assertEquals(10.0, result.applicableWeight, 0.0)
        assertEquals(100.0, result.score!!, 0.0)
    }

    @Test fun nothingApplicableMeansNoScore() {
        assertNull(ScoringEngine.score(emptyList()).score)
        assertNull(ScoringEngine.score(listOf(rule(MeasurementType.YES_NO) to HabitEntry(excused = true))).score)
    }

    @Test fun avoidanceNeedsConfirmation() {
        val avoid = rule(MeasurementType.AVOIDANCE)
        assertEquals(0.0, ScoringEngine.completion(avoid, null), 0.0)
        assertEquals(HabitStatus.PENDING, ScoringEngine.status(avoid, null, dayIsOver = false))
        assertEquals(HabitStatus.MISSED, ScoringEngine.status(avoid, null, dayIsOver = true))
        assertEquals(HabitStatus.COMPLETED, ScoringEngine.status(avoid, HabitEntry(confirmed = true), dayIsOver = true))
    }

    @Test fun maximumLimitLosesCreditBeyondTheLimit() {
        val limit = rule(MeasurementType.MAXIMUM, target = 120.0)
        assertEquals(1.0, ScoringEngine.completion(limit, HabitEntry(value = 0.0)), 0.0)
        assertEquals(1.0, ScoringEngine.completion(limit, HabitEntry(value = 120.0)), 0.0)
        assertEquals(0.5, ScoringEngine.completion(limit, HabitEntry(value = 180.0)), 1e-9)
        assertEquals(0.0, ScoringEngine.completion(limit, HabitEntry(value = 500.0)), 0.0)
        assertEquals("nothing recorded earns nothing", 0.0, ScoringEngine.completion(limit, null), 0.0)
        assertEquals(HabitStatus.MISSED, ScoringEngine.status(limit, HabitEntry(value = 500.0), dayIsOver = false))
    }

    @Test fun plannedRecoveryEarnsFullPointsOnceConfirmed() {
        val rest = rule(MeasurementType.DURATION, target = 60.0, recovery = true)
        assertEquals(0.0, ScoringEngine.completion(rest, null), 0.0)
        assertEquals(1.0, ScoringEngine.completion(rest, HabitEntry(confirmed = true)), 0.0)
    }

    @Test fun ratingBoundaries() {
        val expected = mapOf(
            100.0 to DayRating.EXCEPTIONAL, 95.0 to DayRating.EXCEPTIONAL, 94.0 to DayRating.EXCELLENT, 90.0 to DayRating.EXCELLENT,
            89.0 to DayRating.STRONG, 80.0 to DayRating.STRONG, 79.0 to DayRating.IMPROVING, 70.0 to DayRating.IMPROVING,
            69.0 to DayRating.ATTENTION, 50.0 to DayRating.ATTENTION, 49.0 to DayRating.RESET, 0.0 to DayRating.RESET,
        )
        expected.forEach { (score, rating) -> assertEquals("$score", rating, ScoringEngine.rating(score)) }
    }
}

class StreakTest {
    @Test fun excusedUnscheduledAndPendingDaysDoNotBreakAStreak() {
        val r = Streaks.habit(listOf(HabitStatus.COMPLETED, HabitStatus.EXCUSED, HabitStatus.COMPLETED, HabitStatus.NOT_SCHEDULED, HabitStatus.COMPLETED, HabitStatus.PENDING))
        assertEquals(StreakResult(3, 3), r)
    }

    @Test fun aMissedDayResetsTheCurrentButKeepsTheLongest() =
        assertEquals(StreakResult(1, 2), Streaks.habit(listOf(HabitStatus.COMPLETED, HabitStatus.COMPLETED, HabitStatus.MISSED, HabitStatus.COMPLETED)))

    @Test fun consistencySkipsDaysWithoutAScoreAndTodayCannotBreakIt() {
        assertEquals(StreakResult(2, 2), Streaks.consistency(listOf(40.0, 80.0, null, 75.0), 10.0))
        assertEquals(StreakResult(3, 3), Streaks.consistency(listOf(40.0, 80.0, null, 75.0), 70.0))
    }

    @Test fun setbackResetsOnlyTheCurrentStreak() {
        val start = Instant.parse("2027-01-01T00:00:00Z")
        val event = Instant.parse("2027-01-21T00:00:00Z")
        assertEquals(StreakResult(4, 20), Streaks.abstinence(start, listOf(event), Instant.parse("2027-01-25T12:00:00Z")))
        assertEquals("events before the start are ignored", StreakResult(24, 24), Streaks.abstinence(start, listOf(start.minusSeconds(9)), Instant.parse("2027-01-25T12:00:00Z")))
    }

    @Test fun badges() {
        assertEquals(listOf(3, 7, 14), Badges.earned(20))
        assertEquals(21, Badges.next(20))
        assertNull(Badges.next(365))
    }
}

class SavingsAndMoneyTest {
    private val quit = Instant.parse("2027-01-01T00:00:00Z")

    @Test fun avoidedCigarettesAndMoney() {
        // 2 a day for 10 days, 3 smoked, LKR 120.50 each.
        val e = Savings.estimate(BigDecimal(2), 12050, quit, 3, quit.plusSeconds(10 * 86_400))
        assertEquals(0, BigDecimal(17).compareTo(e.avoided))
        assertEquals(17 * 12050L, e.savedMinor)
        assertEquals(730 * 12050L, e.annualMinor)
    }

    @Test fun savingsNeverGoNegative() = assertEquals(0L, Savings.estimate(BigDecimal(2), 100, quit, 50, quit.plusSeconds(86_400)).savedMinor)

    @Test fun moneyIsExact() {
        assertEquals(125050L, Money.parse("1,250.50"))
        assertEquals(10L, Money.parse("0.1"))
        assertNull(Money.parse("-5"))
        assertNull(Money.parse("abc"))
        assertEquals("LKR 1,250.50", Money.format(125050, "LKR"))
        assertEquals("LKR 100,000", Money.format(10_000_000, "LKR"))
        assertEquals("100000", Money.plain(10_000_000))
    }

    @Test fun goalProgressWorksInBothDirections() {
        assertEquals(.5f, GoalMath.progress(0, 50, 100), 0f)
        assertEquals(.5f, GoalMath.progress(9000, 8000, 7000), 0f)
        assertEquals(1f, GoalMath.progress(0, 500, 100), 0f)
    }
}

class TimeTest {
    @Test fun quietHoursCrossMidnight() {
        val bed = 22 * 60 + 30
        val wake = 6 * 60 + 30
        listOf(bed, 23 * 60, 0, wake - 1).forEach { assertTrue("$it", Reminders.isQuiet(it, bed, wake)) }
        listOf(wake, 12 * 60, bed - 1).forEach { assertFalse("$it", Reminders.isQuiet(it, bed, wake)) }
        assertTrue(Reminders.isQuiet(60, 30, 480))
        assertFalse(Reminders.isQuiet(0, 30, 480))
    }

    @Test fun nextReminderRespectsTimeAndWeekday() {
        val sunday = LocalDateTime.of(2027, 1, 3, 9, 0)
        assertEquals(sunday.withHour(10), Reminders.next(sunday, 600, Weekdays.ALL))
        assertEquals(sunday.plusDays(1).withHour(9), Reminders.next(sunday, 540, Weekdays.ALL))
        assertEquals(sunday.plusDays(3).withHour(10), Reminders.next(sunday, 600, Weekdays.bit(3)))
        assertEquals(sunday.plusDays(7), Reminders.next(sunday, 540, Weekdays.bit(7)))
        assertNull(Reminders.next(sunday, 600, 0))
    }

    @Test fun daysLeftHandlesLeapYears() {
        assertEquals(0, Insights.daysLeftInYear(LocalDate.of(2027, 12, 31)))
        assertEquals(362, Insights.daysLeftInYear(LocalDate.of(2027, 1, 3)))
        assertEquals(365, Insights.daysLeftInYear(LocalDate.of(2028, 1, 1)))
    }

    @Test fun urgePatternsNeedEnoughData() {
        fun r(t: Trigger, h: Int) = UrgeRecord(8, 3, t, LocalTime.of(h, 0), true)
        val few = Insights.urges(listOf(r(Trigger.STRESS, 23), r(Trigger.STRESS, 23)))
        assertNull(few.commonTrigger)
        val enough = Insights.urges(listOf(r(Trigger.STRESS, 23), r(Trigger.STRESS, 1), r(Trigger.BOREDOM, 9)))
        assertEquals(Trigger.STRESS, enough.commonTrigger)
        assertEquals(DayPart.NIGHT, enough.vulnerableTime)
        assertEquals(5.0, enough.averageDrop!!, 0.0)
    }
}
