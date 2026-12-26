package com.infinitygroup.discipline

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import java.io.File

typealias Rule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

fun Rule.waitFor(text: String, substring: Boolean = false) =
    waitUntil(20_000) { onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty() }

/** Scrolls when the target is inside a scrolling page, then taps it. */
fun Rule.tap(text: String) {
    waitFor(text)
    val node = onAllNodesWithText(text).onFirst()
    runCatching { node.performScrollTo() }
    node.performClick()
    waitForIdle()
}

fun Rule.tapIcon(description: String) {
    waitUntil(20_000) { onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty() }
    val node = onAllNodesWithContentDescription(description).onFirst()
    runCatching { node.performScrollTo() }
    node.performClick()
    waitForIdle()
}

/** Draws the view directly, because private screens rightly refuse ordinary screenshots. */
fun Rule.capture(name: String) {
    waitForIdle()
    Thread.sleep(250)
    waitForIdle()
    runOnUiThread {
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File(activity.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/** Bottom navigation items are the selectable nodes, unlike section headings with the same words. */
fun Rule.tab(text: String) {
    onAllNodes(hasText(text) and isSelectable()).onLast().performClick()
    waitForIdle()
}
