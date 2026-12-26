package com.infinitygroup.discipline

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.infinitygroup.discipline.core.*
import com.infinitygroup.discipline.data.*
import com.infinitygroup.discipline.notify.Prompt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Opens every screen with test records, uses the main actions and saves a picture of each. */
class TourTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val today = LocalDate.now()

    private fun seed(c: AppContainer) = runBlocking {
        val repo = c.repository
        val ctx = rule.activity
        val start = today.minusDays(40)
        val profile = UserProfile(name = "Alex", createdOn = start, gymMinute = 1140, trustedName = "Sam", trustedPhone = "0110000000")
        repo.dao.saveProfile(profile)
        val ids = Seed.habits(ctx, profile).filter { it.key != "pornography" }.associate { it.key to repo.addDefaultHabit(it, start) }
        repo.dao.insertTracker(
            RecoveryTracker(type = TrackerType.SMOKING, name = "Smoking", startedAt = Instant.now().minus(Duration.ofDays(40)), baselinePerDay = BigDecimal(2), unitCostMinor = 12_000, reasons = "I want my evenings and my breath back.", linkedHabitId = ids["smoking"])
        )
        val tracker = repo.dao.trackersNow().first()
        for (i in 40L downTo 0L) {
            val date = today.minusDays(i)
            ids.forEach { (key, id) ->
                val good = (i * 7 + key.length * 3) % 5 != 0L
                if (i == 0L && key !in listOf("wake", "sleep", "focus", "eating")) return@forEach
                val log = when (key) {
                    "sleep" -> HabitLog(id, date, value = if (good) 8.0 else 6.5)
                    "focus" -> HabitLog(id, date, value = if (good) 240.0 else 130.0)
                    "screen" -> HabitLog(id, date, value = if (good) 100.0 else 170.0)
                    else -> if (good) HabitLog(id, date, confirmed = true) else null
                }
                if (log != null) { if (key == "smoking") repo.confirmTrackerDay(tracker, date, true) else repo.record(id, date, log) }
            }
        }
        val at = Instant.now().minus(Duration.ofDays(12))
        repo.recordSetback(RecoveryEvent(trackerId = tracker.id, occurredAt = at, localDate = today.minusDays(12), quantity = 2, trigger = Trigger.FRIENDS, emotion = "Relaxed", nextTime = "Bring gum"))
        repeat(3) { repo.dao.insertUrge(UrgeSession(trackerId = tracker.id, label = "Smoking", startedAt = Instant.now().minus(Duration.ofDays(it.toLong())), initialIntensity = 7, finalIntensity = 3, trigger = Trigger.STRESS, outcome = UrgeOutcome.MANAGED)) }
        repo.dao.insertTask(Task(title = "Complete client brochure", date = today, position = 0, completedAt = Instant.now()))
        repo.dao.insertTask(Task(title = "Study for two hours", date = today, position = 1))
        repo.saveGoal(Goal(title = "Save for a new laptop", category = HabitCategory.FINANCE, currentValue = 12_000_000, targetValue = 30_000_000, unit = "LKR", deadline = today.plusDays(60), createdOn = start), listOf(15_000_000))
        repo.dao.saveNotificationPreferences(Prompt.defaults(profile, false))
        repo.catchUp()
        c.settings.setOnboarded(true)
        c.lock.unlock()
    }

    @Test fun everyScreen() {
        rule.waitFor("Get started")
        val c = (rule.activity.application as InfinityApp).container
        seed(c)
        rule.waitFor("Daily discipline")
        // Every habit is met on four days in five, so the average must sit well above half.
        runBlocking { assertTrue(c.repository.dao.scoresNow().mapNotNull { it.score }.average() in 75.0..95.0) }
        rule.capture("10-today")
        rule.onNodeWithText("Planned recovery day", substring = true).let { runCatching { it.performScrollTo() } }
        rule.onNodeWithText("Focused work completed").performScrollTo()
        rule.capture("11-today-habits")
        rule.onAllNodesWithText("Manage an urge").onFirst().performScrollTo()
        rule.capture("12-today-recovery")

        rule.tapIcon("Previous day")
        rule.waitFor("You are viewing an earlier day")
        rule.waitFor("Final score")
        rule.tapIcon("Next day")

        rule.tab("Habits"); rule.waitFor("Scoring weights"); rule.capture("20-habits")
        rule.tap("Scoring weights"); rule.waitFor("Save weights"); rule.capture("21-weights"); rule.tapIcon("Back")
        rule.tap("Healthy eating"); rule.waitFor("Last five weeks"); rule.capture("22-habit-detail"); rule.tapIcon("Back")
        rule.tapIcon("New habit"); rule.waitFor("How is it measured?"); rule.capture("23-habit-new")
        rule.onNodeWithText("Name").performTextInput("Read before bed")
        rule.tap("Duration")
        rule.onNodeWithText("Save habit").assertIsNotEnabled()
        rule.onNodeWithText("Daily target").performScrollTo().performTextInput("20")
        rule.tap("Save habit")
        rule.waitFor("Read before bed")

        rule.tab("Progress"); rule.waitFor("Discipline score"); rule.capture("30-progress")
        rule.onNodeWithText("Habit completion").performScrollTo(); rule.capture("31-progress-habits")
        rule.onNodeWithText("How this is calculated").performScrollTo(); rule.capture("32-progress-urges")

        rule.tab("Goals"); rule.waitFor("Save for a new laptop"); rule.capture("40-goals")
        rule.tap("Save for a new laptop"); rule.waitFor("How is progress measured?"); rule.capture("41-goal-edit"); rule.tapIcon("Back")

        rule.tab("Profile"); rule.waitFor("Appearance"); rule.capture("50-profile")
        rule.tap("Notifications"); rule.waitFor("Morning start"); rule.capture("51-notifications"); rule.tapIcon("Back")
        rule.tap("Backup and restore"); rule.waitFor("Save a backup"); rule.capture("52-backup"); rule.tapIcon("Back")
        rule.tap("Personal details"); rule.waitFor("Daily rhythm"); rule.capture("53-personal"); rule.tapIcon("Back")
        rule.tap("About Infinity"); rule.waitFor("Infinity Group"); rule.capture("54-about"); rule.tapIcon("Back")

        rule.tap("Recovery"); rule.waitFor("Add another"); rule.capture("60-recovery")
        rule.tap("Smoking"); rule.waitFor("Longest streak"); rule.capture("61-tracker")
        rule.onNodeWithText("Last 6 months").performScrollTo(); rule.capture("62-tracker-history")
        rule.tap("Manage an urge"); rule.waitFor("What is the urge?")
        rule.tap("Smoking"); rule.capture("70-urge-start")
        rule.tap("Start a 10-minute countdown"); rule.waitFor("Do one thing now"); rule.capture("71-urge-timer")
        rule.activityRule.scenario.recreate()
        rule.waitFor("Do one thing now")
        rule.tap("Check in now"); rule.waitFor("How strong is the urge now?"); rule.capture("72-urge-check")
        rule.tap("I managed the urge"); rule.waitFor("You managed it."); rule.capture("73-urge-done")
        rule.tap("Done")
        rule.tap("Record a setback"); rule.waitFor("What triggered it?"); rule.capture("63-setback")
        rule.tap("Boredom"); rule.tap("Save"); rule.waitFor("One setback does not erase your progress."); rule.capture("64-setback-saved")
        rule.tap("Continue"); rule.waitFor("Longest streak")
        rule.tapIcon("Back"); rule.tapIcon("Back")

        rule.tap("Light"); rule.waitForIdle(); rule.capture("80-light-profile")
        rule.tab("Today"); rule.waitFor("Daily discipline"); rule.capture("81-light-today")

        // The lock covers the app after the PIN is set and a new session starts.
        runBlocking { c.lock.setPin("4821"); c.settings.setAutoLock(0); c.settings.setTheme(ThemeMode.DARK) }
        rule.waitForIdle()
        runBlocking { c.lock.onBackground(); Thread.sleep(50); c.lock.onForeground() }
        rule.waitFor("Enter your PIN"); rule.capture("90-lock")
        assertTrue(rule.onAllNodesWithText("Daily discipline").fetchSemanticsNodes().isEmpty())
        "1111".forEach { rule.tap(it.toString()) }
        rule.tap("Unlock"); rule.waitFor("That PIN is not correct.")
        "4821".forEach { rule.tap(it.toString()) }
        rule.tap("Unlock"); rule.waitFor("Daily discipline")
    }
}
