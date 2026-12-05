package com.infinitydesigners.mode.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.infinitydesigners.mode.ui.components.rememberHaptic
import com.infinitydesigners.mode.ui.screens.*
import com.infinitydesigners.mode.ui.theme.P

private fun Tab.icon(): ImageVector = when (this) {
    Tab.TODAY -> Icons.Outlined.WbSunny
    Tab.MODES -> Icons.Outlined.Explore
    Tab.RESET -> Icons.Outlined.Spa
    Tab.PROGRESS -> Icons.Outlined.Insights
    Tab.PROFILE -> Icons.Outlined.Person
}

@Composable
fun AppRoot() {
    val nav = LocalNav.current
    val top = nav.stack.lastOrNull()
    val tab by nav.tab

    BackHandler(enabled = top != null || tab != Tab.TODAY) {
        if (top != null) nav.pop() else nav.tab.value = Tab.TODAY
    }

    Column(Modifier.fillMaxSize().background(P.c.bg)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val target: Any = top ?: tab
            AnimatedContent(
                targetState = target,
                transitionSpec = { (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 12 }) togetherWith fadeOut(tween(150)) },
                label = "screen",
            ) { state ->
                when (state) {
                    is Tab -> when (state) {
                        Tab.TODAY -> TodayScreen()
                        Tab.MODES -> ModesScreen()
                        Tab.RESET -> ResetScreen()
                        Tab.PROGRESS -> ProgressScreen()
                        Tab.PROFILE -> ProfileScreen()
                    }
                    is Route -> RouteScreen(state)
                    else -> {}
                }
            }
        }
        if (top == null) BottomBar(tab) { nav.tab.value = it }
    }
}

@Composable
private fun RouteScreen(r: Route) {
    when (r) {
        is Route.TaskDetail -> TaskDetailScreen(r.id)
        is Route.AddTask -> AddTaskScreen(r.day)
        is Route.CheckIn -> CheckInScreen(r.kind)
        is Route.ModeDetail -> ModeDetailScreen(r.mode)
        Route.Hybrid -> HybridScreen()
        Route.ProgramSettings -> ProgramSettingsScreen()
        is Route.EmotionWheel -> EmotionWheelScreen(r.taskId)
        is Route.Breathing -> BreathingScreen(r.pattern, r.taskId)
        is Route.Grounding -> GroundingScreen(r.taskId)
        is Route.GuidedSession -> GuidedSessionScreen(r.kind, r.taskId)
        is Route.ScreenFree -> ScreenFreeScreen(r.minutes, r.taskId)
        is Route.Restore -> RestoreScreen(r.taskId)
        is Route.BrainDump -> BrainDumpScreen(r.taskId)
        is Route.Journal -> JournalScreen(r.prompt, r.taskId)
        is Route.Focus -> FocusScreen(r.minutes, r.taskId)
        Route.Thinking -> ThinkingScreen()
        is Route.Pattern -> PatternScreen(r.id)
        is Route.ThoughtRecord -> ThoughtRecordScreen(r.pattern, r.taskId)
        is Route.History -> HistoryScreen(r.type)
        Route.Habits -> HabitsScreen()
        is Route.HabitDetail -> HabitDetailScreen(r.id)
        is Route.HabitEdit -> HabitEditScreen(r.id)
        Route.WeeklyReview -> WeeklyReviewScreen()
        Route.ProfileReport -> ProfileReportScreen()
        Route.Reassess -> ReassessScreen()
        Route.Preferences -> PreferencesScreen()
        Route.Notifications -> NotificationsScreen()
        Route.Security -> SecurityScreen()
        Route.DataPrivacy -> DataScreen()
        Route.Support -> SupportScreen()
        Route.About -> AboutScreen()
        Route.Goals -> GoalsScreen()
    }
}

@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    val haptic = rememberHaptic()
    Column(Modifier.fillMaxWidth().background(P.c.bg2)) {
        HorizontalDivider(color = P.c.border.copy(alpha = 0.6f), thickness = 1.dp)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (t in Tab.entries) {
                val sel = t == current
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Tab) { if (!sel) { haptic(); onSelect(t) } }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) P.c.accent.copy(alpha = 0.14f) else P.c.bg2).padding(horizontal = 14.dp, vertical = 4.dp),
                    ) { Icon(t.icon(), t.label, tint = if (sel) P.c.accent else P.c.text2, modifier = Modifier.size(22.dp)) }
                    Spacer(Modifier.height(2.dp))
                    Text(t.label, style = MaterialTheme.typography.labelSmall, color = if (sel) P.c.text else P.c.text2)
                }
            }
        }
    }
}
