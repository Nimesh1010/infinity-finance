package com.postclock

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.postclock.data.Repo
import com.postclock.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Drives both country pickers through the real setup screens on a fresh install (the app has no INTERNET permission). */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SetupFlowTest {
    @get:Rule val notifications: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    @get:Rule val compose = createEmptyComposeRule()

    private fun ComposeTestRule.waitForText(text: String, timeout: Long = 15_000) =
        waitUntil(timeout) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeTestRule.waitForTag(tag: String, timeout: Long = 15_000) =
        waitUntil(timeout) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeTestRule.search(field: String, q: String) {
        onNodeWithTag("setup-list").performScrollToNode(hasTestTag(field))
        onNodeWithTag(field).performTextClearance()
        if (q.isNotEmpty()) onNodeWithTag(field).performTextInput(q)
        waitForIdle()
        if (q.isNotEmpty()) onNodeWithTag("setup-list").performScrollToNode(hasTestTag(field.removeSuffix("-search") + "-result-0"))
    }

    @Test
    fun pickersPersistOfflineAndSecondProfileIsSeparate() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("app must work offline", PackageManager.PERMISSION_DENIED,
            ctx.packageManager.checkPermission(Manifest.permission.INTERNET, ctx.packageName))
        val repo = Repo.get(ctx)
        val catalog = repo.catalog
        assertEquals(249, catalog.all.map { it.iso2 }.toSet().size)
        listOf("US", "LK", "GB").forEach { assertTrue(catalog.get(it) != null) }

        var scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForText("Where is your page or channel based?")
        compose.onNodeWithTag("page-pop-US").assertIsDisplayed()

        // Search: USA and U.S. both return United States first.
        for (q in listOf("USA", "U.S.")) {
            compose.search("page-search", q)
            compose.onNodeWithTag("page-result-0").assert(hasText("United States"))
        }
        compose.search("page-search", "Sri Lanka")
        compose.onNodeWithTag("page-result-0").performClick()
        compose.onNodeWithTag("page-result-0").assertIsSelected()
        compose.onNodeWithTag("continue").assert(hasText("Confirm Sri Lanka")).performClick()

        // Targets: United States + United Kingdom.
        compose.waitForText("Which countries do you want to reach?")
        compose.search("target-search", "USA")
        compose.onNodeWithTag("target-result-0").performClick()
        compose.search("target-search", "UK")
        compose.onNodeWithTag("target-result-0").assert(hasText("United Kingdom")).performClick()
        compose.onNodeWithTag("chip-US").assertExists()
        compose.onNodeWithTag("chip-GB").assertExists()
        compose.search("target-search", "")
        compose.onNodeWithText("Eastern (New York)", substring = true).assertExists()

        // Back, search again, change the page country: audiences survive.
        compose.onNodeWithTag("back").performClick()
        compose.waitForText("Where is your page or channel based?")
        compose.search("page-search", "Canada")
        compose.onNodeWithTag("page-result-0").performClick()
        compose.onNodeWithTag("continue").performClick()
        compose.waitForTag("chip-US")
        compose.onNodeWithTag("chip-GB").assertExists()
        compose.onNodeWithTag("continue").assert(hasText("Continue (2 selected)")).performClick()

        // Formats, then turn on reminders.
        compose.waitForText("What do you want to post?")
        compose.onNodeWithTag("setup-list").performScrollToNode(hasTestTag("platform-TIKTOK"))
        compose.onNodeWithTag("platform-TIKTOK").performClick()
        compose.onNodeWithTag("setup-list").performScrollToNode(hasTestTag("format-TT_VIDEO"))
        compose.onNodeWithTag("format-TT_VIDEO").performClick()
        compose.onNodeWithTag("continue").performClick()
        compose.waitForText("Turn on reminders")
        compose.onNodeWithTag("continue").performClick()
        compose.waitForTag("open-settings")

        // Relaunch: both audiences and the page country persist.
        scenario.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForTag("open-settings")
        val first = runBlocking { repo.profiles() }.single()
        assertEquals("CA", first.pageCountry)
        assertEquals(listOf("US", "GB"), first.audiences.map { it.code })
        assertTrue(first.pageCountryConfirmed)

        // Second profile: Fiji, which only has regional/global data.
        compose.onNodeWithTag("open-settings").performClick()
        compose.waitForTag("settings-list")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("add-profile"))
        compose.onNodeWithTag("add-profile").performClick()
        compose.waitForText("Where is your page or channel based?")
        compose.search("page-search", "Fiji")
        compose.onNodeWithTag("page-result-0").assert(hasText("Fiji")).performClick()
        compose.onNodeWithTag("continue").performClick()
        compose.waitForText("Which countries do you want to reach?")
        compose.onNodeWithTag("chip-US").assertDoesNotExist()
        compose.search("target-search", "fji")
        compose.onNodeWithTag("target-result-0").assert(hasText("Fiji")).performClick()
        compose.onNodeWithTag("continue").performClick()
        compose.waitForText("What do you want to post?")
        compose.onNodeWithTag("setup-list").performScrollToNode(hasTestTag("platform-FACEBOOK"))
        compose.onNodeWithTag("platform-FACEBOOK").performClick()
        compose.onNodeWithTag("setup-list").performScrollToNode(hasTestTag("format-FB_PHOTO"))
        compose.onNodeWithTag("format-FB_PHOTO").performClick()
        compose.onNodeWithTag("continue").performClick()
        compose.waitForTag("tier-label")
        val labelled = compose.onAllNodesWithText("Regional study", substring = true).fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodesWithText("Global benchmark", substring = true).fetchSemanticsNodes().isNotEmpty()
        assertTrue("Fiji schedule shows a labelled fallback", labelled)
        compose.onNodeWithTag("continue").performClick()
        compose.waitUntil(15_000) { runBlocking { repo.profiles() }.size == 2 }

        val profiles = runBlocking { repo.profiles() }
        val fiji = profiles.single { it.pageCountry == "FJ" }
        assertNotEquals(first.id, fiji.id)
        assertEquals(listOf("FJ"), fiji.audiences.map { it.code })
        val again = profiles.single { it.id == first.id }
        assertEquals(listOf("US", "GB"), again.audiences.map { it.code })
        scenario.close()
    }
}
