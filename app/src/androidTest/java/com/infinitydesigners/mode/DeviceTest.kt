package com.infinitydesigners.mode

import android.Manifest
import android.net.Uri
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.infinitydesigners.mode.data.Backup
import com.infinitydesigners.mode.data.Clock
import com.infinitydesigners.mode.data.Settings
import com.infinitydesigners.mode.engine.Answers
import com.infinitydesigners.mode.engine.ModeMix
import com.infinitydesigners.mode.engine.ModeType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DeviceTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ModeApp

    @get:Rule val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    private fun onboard(mode: ModeType) = runBlocking {
        val repo = app.repo
        repo.deleteAll()
        repo.saveAssessment(Answers(mapOf("mood" to listOf("1"), "sleep_quality" to listOf("2"), "unwanted" to listOf("0"), "screen" to listOf("3"))), "INITIAL")
        repo.startProgram(ModeMix.single(mode), 2, 30, resumeIfPossible = false)
        repo.put(Settings.K.ONBOARDED, true)
    }

    @Test fun a_encryptedDatabasePersistsSettings() = runBlocking {
        val repo = app.repo
        repo.deleteAll()
        repo.put("probe", "hello")
        assertEquals("hello", repo.settings().get("probe"))
        // The file on disk must not be a plain SQLite database.
        val f = app.getDatabasePath("mode_secure.db")
        assertTrue(f.exists())
        val header = f.inputStream().use { s -> ByteArray(16).also { s.read(it) } }
        assertFalse("Database must be encrypted", String(header, Charsets.US_ASCII).startsWith("SQLite format 3"))
    }

    @Test fun b_routineGenerationAndModeSwitch() = runBlocking {
        onboard(ModeType.MONK)
        val repo = app.repo
        val today = Clock.todayEpoch()
        repo.ensureRoutine(today)
        val tasks = repo.dao.tasksForDay(today)
        assertTrue("routine generated", tasks.size >= 4)
        repo.ensureRoutine(today)
        assertEquals("idempotent", tasks.size, repo.dao.tasksForDay(today).size)

        repo.setTaskStatus(tasks.first().id, "DONE")
        repo.startProgram(ModeMix.single(ModeType.STOIC), 2, 14)
        val programs = repo.dao.programs()
        assertEquals(1, programs.count { it.status == "ACTIVE" })
        assertEquals(1, programs.count { it.status == "PAUSED" })
        val after = repo.dao.tasksForDay(today)
        assertTrue("completed task kept", after.any { it.id == tasks.first().id && it.status == "DONE" })
        assertTrue(after.size >= 4)

        repo.startProgram(ModeMix.single(ModeType.MONK), 2, 30)
        assertEquals("monk resumed, not duplicated", 2, repo.dao.programs().size)
    }

    @Test fun c_habitsAndBackupRoundTrip() = runBlocking {
        onboard(ModeType.FLOW)
        val repo = app.repo
        val id = repo.saveHabit(com.infinitydesigners.mode.data.HabitEntity(name = "Read", kind = "BUILD", dailyTarget = 2, weeklyTarget = 5, unit = "pages", trait = "FOCUS", createdAt = 0, createdEpochDay = Clock.todayEpoch()))
        repo.logHabit(id, "DONE")
        repo.logHabit(id, "DONE")
        val file = File(app.cacheDir, "backup-test.json")
        Backup.export(app, repo, Uri.fromFile(file), "correct horse")
        assertFalse("backup is encrypted", file.readText().contains("\"habits\""))
        repo.deleteAll()
        assertTrue(repo.dao.habits().isEmpty())
        try { Backup.import(app, repo, Uri.fromFile(file), "wrong"); fail("expected wrong password") } catch (e: Backup.WrongPassword) { }
        Backup.import(app, repo, Uri.fromFile(file), "correct horse")
        assertEquals(1, repo.dao.habits().size)
        assertEquals(2, repo.dao.habitLogsSince(0).size)
        assertTrue(repo.settings().onboarded)
    }

    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun d_todayScreenShowsRoutine() {
        onboard(ModeType.BEAST)
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Beast Mode")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Reset").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("How are you feeling?")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Progress").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Development areas")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Modes").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("All modes")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Profile").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Your data")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun e_onboardingStartsWhenEmpty() {
        runBlocking { app.repo.deleteAll() }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Begin")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Begin").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Start assessment")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Start assessment").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Mostly good")).fetchSemanticsNodes().isNotEmpty() }
    }
}
