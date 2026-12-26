package com.infinitygroup.discipline

import com.infinitygroup.discipline.core.*
import com.infinitygroup.discipline.data.*
import com.infinitygroup.discipline.security.PasswordCrypto
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import javax.crypto.AEADBadTagException

class EvaluatorTest {
    private val monday = LocalDate.of(2028, 2, 28) // Runs over a leap day.
    private val habit = Habit(id = 1, name = "Focus", startDate = monday)
    private fun rule(from: LocalDate, weight: Int, days: Int = Weekdays.ALL, recovery: Int = 0, suspended: Boolean = false) =
        HabitRuleVersion(1, from, MeasurementType.YES_NO, null, weight, days, recovery, suspended)

    @Test fun changingAWeightDoesNotRewriteEarlierDays() {
        val e = Evaluator(listOf(habit), listOf(rule(monday, 10), rule(monday.plusDays(2), 40)), emptyList(), monday.plusDays(3))
        assertEquals(10.0, e.score(monday.plusDays(1)).applicableWeight, 0.0)
        assertEquals(40.0, e.score(monday.plusDays(2)).applicableWeight, 0.0)
    }

    @Test fun datesOutsideTheHabitAreNotScheduled() {
        val e = Evaluator(listOf(habit.copy(endDate = monday.plusDays(1))), listOf(rule(monday, 10)), emptyList(), monday.plusDays(5))
        assertNull(e.score(monday.minusDays(1)).score)
        assertNull(e.score(monday.plusDays(2)).score)
    }

    @Test fun archivingStopsSchedulingButKeepsEarlierDays() {
        val log = HabitLog(1, monday, confirmed = true)
        val e = Evaluator(listOf(habit), listOf(rule(monday, 10), rule(monday.plusDays(1), 10, suspended = true)), listOf(log), monday.plusDays(3))
        assertEquals(100.0, e.score(monday).score!!, 0.0)
        assertNull(e.score(monday.plusDays(1)).score)
    }

    @Test fun streakRunsAcrossALeapDay() {
        val logs = (0L..2L).map { HabitLog(1, monday.plusDays(it), confirmed = true) }
        assertEquals(LocalDate.of(2028, 2, 29), logs[1].date)
        assertEquals(StreakResult(3, 3), Evaluator(listOf(habit), listOf(rule(monday, 10)), logs, monday.plusDays(3)).streak(habit))
    }

    @Test fun todayIsPendingUntilMidnightThenMissed() {
        val rules = listOf(rule(monday, 10))
        assertEquals(HabitStatus.PENDING, Evaluator(listOf(habit), rules, emptyList(), monday).status(habit, monday))
        assertEquals(HabitStatus.MISSED, Evaluator(listOf(habit), rules, emptyList(), monday.plusDays(1)).status(habit, monday))
    }

    @Test fun recoveryDaysAreScheduled() {
        val rules = listOf(rule(monday, 10, days = Weekdays.bit(1), recovery = Weekdays.bit(2)))
        val e = Evaluator(listOf(habit), rules, emptyList(), monday)
        assertTrue(e.rule(habit, monday.plusDays(1))!!.recoveryDay)
        assertEquals(HabitStatus.NOT_SCHEDULED, e.status(habit, monday.plusDays(2)))
    }
}

class CryptoTest {
    @Test fun pinIsSaltedAndVerified() {
        val a = PasswordCrypto.hashPin("4821", 1000)
        assertFalse(a.contentEquals(PasswordCrypto.hashPin("4821", 1000)))
        assertTrue(PasswordCrypto.verifyPin("4821", a, 1000))
        assertFalse(PasswordCrypto.verifyPin("4822", a, 1000))
    }

    @Test fun backupsNeedTheRightPassword() {
        val file = PasswordCrypto.encrypt("private".toByteArray(), "correct horse", 1000)
        assertFalse(String(file, Charsets.ISO_8859_1).contains("private"))
        assertEquals("private", String(PasswordCrypto.decrypt(file, "correct horse", 1000)))
        assertThrows(AEADBadTagException::class.java) { PasswordCrypto.decrypt(file, "wrong", 1000) }
        assertThrows(PasswordCrypto.NotABackup::class.java) { PasswordCrypto.decrypt("not a backup".toByteArray(), "x", 1000) }
    }
}

class PresetTest {
    @Test fun readsASetupFile() {
        val p = PresetImporter.parse(
            """{"name":"Alex","currency":"lkr","wakeTime":"06:30","bedtime":"22:30","gymTime":"19:00","gymDays":["MON","fri"],
               "monthlySpendingLimit":100000,"longTermSavingsTarget":10000000,"recoveryTrackers":["SMOKING","unknown"],"cigarettesPerDay":2}""",
            UserProfile(),
        )
        assertEquals("Alex", p.profile.name)
        assertEquals("LKR", p.profile.currency)
        assertEquals(390, p.profile.wakeMinute)
        assertEquals(1140, p.profile.gymMinute)
        assertEquals(0b10001, p.profile.gymDays)
        assertEquals(10_000_000L, p.profile.monthlyLimitMinor)
        assertEquals(1_000_000_000L, p.profile.longTermSavingsMinor)
        assertEquals(setOf(TrackerType.SMOKING), p.trackers)
        assertEquals("2", p.cigarettesPerDay)
    }

    @Test fun ignoresInvalidValues() {
        val p = PresetImporter.parse("""{"wakeTime":"25:90","age":-4,"monthlyIncome":"lots"}""", UserProfile()).profile
        assertEquals(390, p.wakeMinute)
        assertNull(p.age)
        assertNull(p.monthlyIncomeMinor)
    }
}
