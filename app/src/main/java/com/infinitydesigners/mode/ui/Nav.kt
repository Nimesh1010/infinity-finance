package com.infinitydesigners.mode.ui

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.infinitydesigners.mode.data.Repository
import com.infinitydesigners.mode.engine.ModeType
import com.infinitydesigners.mode.engine.RecAction

enum class Tab(val label: String) { TODAY("Today"), MODES("Modes"), RESET("Reset"), PROGRESS("Progress"), PROFILE("Profile") }

sealed class Route {
    data class TaskDetail(val id: Long) : Route()
    data class AddTask(val day: Long) : Route()
    data class CheckIn(val kind: String) : Route()
    data class ModeDetail(val mode: ModeType) : Route()
    data object Hybrid : Route()
    data object ProgramSettings : Route()
    data class EmotionWheel(val taskId: Long? = null) : Route()
    data class Breathing(val pattern: String = "box", val taskId: Long? = null) : Route()
    data class Grounding(val taskId: Long? = null) : Route()
    /** kind = pmr, mindful, sleep, attention */
    data class GuidedSession(val kind: String, val taskId: Long? = null) : Route()
    data class ScreenFree(val minutes: Int = 10, val taskId: Long? = null) : Route()
    data class Restore(val taskId: Long? = null) : Route()
    data class BrainDump(val taskId: Long? = null) : Route()
    data class Journal(val prompt: String, val taskId: Long? = null) : Route()
    data class Focus(val minutes: Int = 25, val taskId: Long? = null) : Route()
    data object Thinking : Route()
    data class Pattern(val id: String) : Route()
    data class ThoughtRecord(val pattern: String, val taskId: Long? = null) : Route()
    data class History(val type: String) : Route()
    data object Habits : Route()
    data class HabitDetail(val id: Long) : Route()
    data class HabitEdit(val id: Long?) : Route()
    data object WeeklyReview : Route()
    data object ProfileReport : Route()
    data object Reassess : Route()
    data object Preferences : Route()
    data object Notifications : Route()
    data object Security : Route()
    data object DataPrivacy : Route()
    data object Support : Route()
    data object About : Route()
    data object Goals : Route()
}

class Navigator {
    val stack = mutableStateListOf<Route>()
    val tab = mutableStateOf(Tab.TODAY)

    fun push(r: Route) { stack.add(r) }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    /** Replace the current screen (e.g. after finishing an exercise). */
    fun replace(r: Route) { pop(); push(r) }
    fun home(t: Tab) { stack.clear(); tab.value = t }

    /** Opens a task's tool. The tool marks the task complete when finished. */
    fun openTool(tool: String, taskId: Long?) {
        val (kind, arg) = tool.split(":", limit = 2).let { it[0] to it.getOrNull(1) }
        when (kind) {
            "breathing" -> push(Route.Breathing(arg ?: "box", taskId))
            "grounding" -> push(Route.Grounding(taskId))
            "pmr", "mindful", "sleep", "attention" -> push(Route.GuidedSession(kind, taskId))
            "screenfree" -> push(Route.ScreenFree(arg?.toIntOrNull() ?: 10, taskId))
            "restore" -> push(Route.Restore(taskId))
            "braindump" -> push(Route.BrainDump(taskId))
            "journal" -> push(Route.Journal(arg ?: "Write freely.", taskId))
            "focus" -> push(Route.Focus(arg?.toIntOrNull() ?: 25, taskId))
            "thought" -> push(Route.ThoughtRecord(arg ?: "OVERTHINKING", taskId))
            "emotion" -> push(Route.EmotionWheel(taskId))
        }
    }

    fun openAction(a: RecAction) {
        when (a) {
            RecAction.OPEN_BREATHING -> push(Route.Breathing("coherent"))
            RecAction.OPEN_GROUNDING -> push(Route.Grounding())
            RecAction.OPEN_SLEEP -> push(Route.GuidedSession("sleep"))
            RecAction.OPEN_PMR -> push(Route.GuidedSession("pmr"))
            RecAction.OPEN_BRAINDUMP -> push(Route.BrainDump())
            RecAction.OPEN_EMOTION -> push(Route.EmotionWheel())
            RecAction.SWITCH_RECOVERY -> push(Route.ModeDetail(ModeType.RECOVERY))
            RecAction.OPEN_SUPPORT -> push(Route.Support)
            RecAction.OPEN_FOCUS -> push(Route.Focus(45))
            RecAction.OPEN_REVIEW -> push(Route.WeeklyReview)
            RecAction.NONE -> {}
        }
    }
}

val LocalNav = staticCompositionLocalOf<Navigator> { error("No navigator") }
val LocalRepo = staticCompositionLocalOf<Repository> { error("No repository") }
