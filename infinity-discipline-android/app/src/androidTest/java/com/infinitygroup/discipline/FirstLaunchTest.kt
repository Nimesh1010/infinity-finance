package com.infinitygroup.discipline

import android.view.WindowManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.runBlocking

/** The path a new user takes on a fresh install, through the real interface. */
class FirstLaunchTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun setUpScoreAndRestart() {
        rule.waitFor("Get started")
        rule.capture("01-welcome")
        rule.tap("Get started")
        rule.onNodeWithText("Name").performTextInput("Alex")
        rule.tap("Continue")
        rule.capture("02-rhythm")
        rule.tap("Continue")
        rule.capture("03-habits")
        rule.tap("Continue")
        rule.tap("Continue")
        rule.tap("Smoking")
        rule.onNodeWithText("Previous cigarettes per day").performScrollTo().performTextInput("2")
        rule.onNodeWithText("Price of one cigarette").performScrollTo().performTextInput("120")
        rule.capture("04-eliminate")
        rule.tap("Continue")
        rule.tap("Begin")

        // First day: every habit pending, no invented numbers.
        rule.waitFor("Daily discipline")
        rule.onNodeWithText("Alex", substring = true).assertExists()
        rule.capture("05-today-first")
        rule.tap("Add a priority")
        rule.onNodeWithText("What must get done?").performTextInput("Finish the brochure")
        rule.tap("Save")
        rule.waitFor("Finish the brochure")
        // Weights: nine habits without the unselected one total 85. Waking on time is 5 of 85.
        rule.tapIcon("Complete Wake up on time")
        rule.waitFor("6")
        // Focus: 120 of 240 minutes adds 7.5, so 12.5 of 85 rounds to 15.
        rule.tap("Focused work completed")
        rule.onNodeWithText("Amount completed").performTextInput("120")
        rule.tap("Save")
        rule.waitFor("15")

        // Rotation and process-independent state.
        rule.activityRule.scenario.recreate()
        rule.waitFor("Finish the brochure")
        rule.waitFor("15")

        // A private screen refuses screenshots, an ordinary one does not.
        rule.tap("Smoking")
        rule.waitFor("Confirm today was successful")
        rule.runOnUiThread { assertTrue(rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) }
        rule.tap("Confirm today was successful")
        rule.waitFor("Today is confirmed")
        rule.tapIcon("Back")
        rule.waitFor("Daily discipline")
        rule.runOnUiThread { assertEquals(0, rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) }
        rule.waitFor("32") // 27.5 of 85.

        val container = (rule.activity.application as InfinityApp).container
        runBlocking { assertEquals(9, container.repository.dao.habitsNow().size) }
    }
}
