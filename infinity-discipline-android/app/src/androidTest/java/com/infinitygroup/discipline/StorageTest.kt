package com.infinitygroup.discipline

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.infinitygroup.discipline.core.*
import com.infinitygroup.discipline.data.*
import com.infinitygroup.discipline.security.PasswordCrypto
import com.infinitygroup.discipline.security.PinResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Runs against the real encrypted database, Keystore and DataStore on a device. */
@RunWith(AndroidJUnit4::class)
class StorageTest {
    private val app = ApplicationProvider.getApplicationContext<InfinityApp>()
    private val c = app.container
    private val repo get() = c.repository
    private val dao get() = repo.dao
    private val today = LocalDate.now()

    @Before fun clean() = runBlocking { c.db.clearAllTables() }

    private fun habit(start: LocalDate = today) = Habit(name = "Read", startDate = start)
    private fun rule(weight: Int = 10) = HabitRuleVersion(0, today, MeasurementType.YES_NO, null, weight, Weekdays.ALL)

    @Test fun databaseFileIsEncrypted() = runBlocking {
        repo.createHabit(habit(), rule())
        val header = app.getDatabasePath(InfinityDatabase.FILE).inputStream().use { s -> ByteArray(15).also { s.read(it) } }
        assertNotEquals("SQLite format 3", String(header, Charsets.ISO_8859_1))
    }

    @Test fun dataSurvivesReopening() = runBlocking {
        dao.saveProfile(UserProfile(name = "Persisted"))
        // A second connection with the stored key proves the file itself can be opened again.
        val second = InfinityDatabase.open(app)
        assertEquals("Persisted", second.dao().profileNow()?.name)
        second.close()
    }

    @Test fun archiveAndRestoreKeepHistory() = runBlocking {
        val start = today.minusDays(5)
        val id = repo.createHabit(habit(start), rule())
        repo.record(id, today.minusDays(1), HabitLog(id, today, confirmed = true))
        repo.archiveHabit(id)
        var e = Evaluator(dao.habitsNow(), dao.rulesNow(), dao.logsNow(start, today), today)
        assertEquals(HabitStatus.NOT_SCHEDULED, e.status(dao.habit(id)!!, today))
        assertEquals(HabitStatus.COMPLETED, e.status(dao.habit(id)!!, today.minusDays(1)))
        repo.restoreHabit(id)
        e = Evaluator(dao.habitsNow(), dao.rulesNow(), dao.logsNow(start, today), today)
        assertEquals(HabitStatus.PENDING, e.status(dao.habit(id)!!, today))
    }

    @Test fun editingAHabitKeepsOldRules() = runBlocking {
        val id = repo.createHabit(habit(today.minusDays(3)), rule(10))
        repo.updateHabit(dao.habit(id)!!.copy(name = "Read more"), rule(30))
        val versions = dao.rulesNow().map { it.effectiveFrom to it.weight }
        assertEquals(listOf(today.minusDays(3) to 10, today to 30), versions)
        repo.deleteHabit(id)
        assertTrue(dao.rulesNow().isEmpty())
    }

    @Test fun endedDaysAreFinalisedOnceAndEditsRescoreOnlyThatDay() = runBlocking {
        dao.saveProfile(UserProfile(createdOn = today.minusDays(3)))
        val id = repo.createHabit(habit(today.minusDays(3)), rule(10))
        repo.catchUp()
        assertEquals(listOf(0.0, 0.0, 0.0), dao.scoresNow().map { it.score })
        repo.setWeights(mapOf(id to 50))
        repo.record(id, today.minusDays(2), HabitLog(id, today, confirmed = true))
        repo.catchUp()
        assertEquals(listOf(0.0, 100.0, 0.0), dao.scoresNow().map { it.score })
        assertEquals("old weight is used for the old day", 10.0, dao.scoresNow()[1].applicableWeight, 0.0)
    }

    @Test fun setbackResetsTheStreakButKeepsAchievementsAndSavings() = runBlocking {
        dao.saveProfile(UserProfile(createdOn = today.minusDays(20)))
        val id = repo.activateTracker(app, TrackerType.SMOKING)
        val started = Instant.now().minus(Duration.ofDays(20))
        val tracker = dao.trackersNow().first { it.id == id }.copy(startedAt = started, baselinePerDay = BigDecimal(2), unitCostMinor = 10_000)
        dao.updateTracker(tracker)
        repo.confirmTrackerDay(tracker, today.minusDays(1), true)
        val at = Instant.now().minusSeconds(60)
        repo.recordSetback(RecoveryEvent(trackerId = id, occurredAt = at, localDate = at.atZone(ZoneId.systemDefault()).toLocalDate(), quantity = 1, trigger = Trigger.STRESS))
        val snap = Snapshot.flow(repo).first()
        val stats = snap.stats(tracker, Instant.now())
        assertEquals(0, stats.streak.current)
        assertTrue(stats.streak.longest >= 19)
        assertEquals(1, stats.successfulDays)
        assertEquals(390_000.0, stats.savings!!.savedMinor.toDouble(), 100.0)
        assertTrue(snap.achievements.map { it.days }.containsAll(listOf(3, 7, 14)))
        assertEquals("the setback marks the linked habit", 1, dao.logsNow(today.minusDays(1), today).count { it.missed })
    }

    @Test fun backupRoundTripRestoresEveryTable() = runBlocking {
        dao.saveProfile(UserProfile(name = "Backed up", monthlyLimitMinor = 10_000_000))
        val id = repo.activateTracker(app, TrackerType.SMOKING)
        repo.recordSetback(RecoveryEvent(trackerId = id, occurredAt = Instant.now(), localDate = today, trigger = Trigger.OTHER, notes = "quote ' and \"double\""))
        repo.saveGoal(Goal(title = "Save", category = HabitCategory.FINANCE, targetValue = 100_00, createdOn = today), listOf(50_00))
        dao.insertTask(Task(title = "Task", date = today, position = 0))
        val before = c.backup.dump().toString()
        val file = PasswordCrypto.encrypt(before.toByteArray(), "password-1")
        c.db.clearAllTables()
        assertNull(dao.profileNow())
        c.backup.load(org.json.JSONObject(String(PasswordCrypto.decrypt(file, "password-1"))))
        assertEquals(before, c.backup.dump().toString())
        c.settings.clear()
        Unit
    }

    @Test fun pinIsCheckedAndThrottled() = runBlocking {
        c.lock.setPin("4821")
        assertFalse(c.settings.now().pinRecord!!.contains("4821"))
        assertEquals(PinResult.Correct, c.lock.check("4821"))
        repeat(4) { assertEquals(PinResult.Wrong, c.lock.check("0000")) }
        assertTrue(c.lock.check("0000") is PinResult.Blocked)
        assertTrue("even the right PIN waits", c.lock.check("4821") is PinResult.Blocked)
        c.settings.clear()
        Unit
    }

    @Test fun aReminderIsDeliveredOnlyOncePerSlot() = runBlocking {
        assertTrue(c.settings.claimDelivery("morning", "2027-01-03T06:30"))
        assertFalse(c.settings.claimDelivery("morning", "2027-01-03T06:30"))
        assertTrue(c.settings.claimDelivery("morning", "2027-01-04T06:30"))
    }

    @Test fun remindersAppearWithoutNamingPrivateHabits() = runBlocking {
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val manager = app.getSystemService(android.app.NotificationManager::class.java)
        manager.cancelAll()
        // Equal bedtime and wake-up time means no quiet hours, so the test passes at any time of day.
        dao.saveProfile(UserProfile(wakeMinute = 0, bedMinute = 0))
        val open = repo.createHabit(habit(), rule())
        val secret = repo.createHabit(habit().copy(name = "Secret name", isPrivate = true), rule())
        val done = repo.createHabit(habit().copy(name = "Already done"), rule())
        repo.record(done, today, HabitLog(done, today, confirmed = true))
        listOf(open, secret, done).forEach { c.reminders.deliver("habit-$it", "test-${System.nanoTime()}") }
        Thread.sleep(1000)
        // Android may add its own group summary, which carries no text.
        val texts = manager.activeNotifications
            .filter { it.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY == 0 }
            .map { it.notification.extras.getString("android.text") }.toSet()
        assertEquals(setOf("Read", "You have a reminder waiting."), texts)

        // During sleeping hours nothing is shown.
        manager.cancelAll()
        val minute = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        dao.saveProfile(UserProfile(bedMinute = (minute - 60).mod(1440), wakeMinute = (minute + 60).mod(1440)))
        c.reminders.deliver("habit-$open", "test-quiet")
        Thread.sleep(500)
        assertEquals(0, manager.activeNotifications.size)
    }
}
