package com.infinitygroup.discipline.ui

import androidx.compose.ui.res.stringResource
import com.infinitygroup.discipline.R
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.infinitygroup.discipline.AppContainer
import com.infinitygroup.discipline.MainActivity
import com.infinitygroup.discipline.data.AppSettings
import com.infinitygroup.discipline.ui.components.ConfirmDialog
import com.infinitygroup.discipline.ui.components.InfinityMark
import com.infinitygroup.discipline.ui.components.SideButton
import com.infinitygroup.discipline.ui.screens.AboutScreen
import com.infinitygroup.discipline.ui.screens.BackupScreen
import com.infinitygroup.discipline.ui.screens.GoalEditScreen
import com.infinitygroup.discipline.ui.screens.GoalsScreen
import com.infinitygroup.discipline.ui.screens.HabitDetailScreen
import com.infinitygroup.discipline.ui.screens.HabitEditScreen
import com.infinitygroup.discipline.ui.screens.HabitsScreen
import com.infinitygroup.discipline.ui.screens.LockScreen
import com.infinitygroup.discipline.ui.screens.NotificationsScreen
import com.infinitygroup.discipline.ui.screens.OnboardingScreen
import com.infinitygroup.discipline.ui.screens.PersonalScreen
import com.infinitygroup.discipline.ui.screens.PrivacyScreen
import com.infinitygroup.discipline.ui.screens.ProfileScreen
import com.infinitygroup.discipline.ui.screens.ProgressScreen
import com.infinitygroup.discipline.ui.screens.RecoveryScreen
import com.infinitygroup.discipline.ui.screens.SetbackScreen
import com.infinitygroup.discipline.ui.screens.TodayScreen
import com.infinitygroup.discipline.ui.screens.TrackerEditScreen
import com.infinitygroup.discipline.ui.screens.TrackerScreen
import com.infinitygroup.discipline.ui.screens.UrgeScreen
import com.infinitygroup.discipline.ui.screens.WeightsScreen
import com.infinitygroup.discipline.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class DbState { OPENING, READY, FAILED }

@Composable
fun AppRoot(container: AppContainer, settings: AppSettings) {
    val db by produceState(DbState.OPENING) {
        value = withContext(Dispatchers.IO) { if (container.openError == null) DbState.READY else DbState.FAILED }
    }
    val locked by container.lock.locked.collectAsStateWithLifecycle()
    val saved = rememberSaveableStateHolder()
    // With no PIN there is nothing to unlock.
    LaunchedEffect(settings.pinRecord) { if (settings.pinRecord == null) container.lock.unlock() }
    Surface(Modifier.fillMaxSize(), color = LocalPalette.current.background) {
        when {
            db == DbState.OPENING -> Box(Modifier.fillMaxSize(), Alignment.Center) { InfinityMark() }
            db == DbState.FAILED -> DatabaseFailed(container)
            !settings.onboarded -> OnboardingScreen()
            locked && settings.pinRecord != null -> LockScreen(container, settings)
            // Kept while locked, so unlocking returns to the same place.
            else -> saved.SaveableStateProvider("main") { MainNavigation() }
        }
    }
}

@Composable
private fun DatabaseFailed(container: AppContainer) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.your_records_could_not_be_opened), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.the_encryption_key_held_by_this))
        SideButton(stringResource(R.string.try_again)) { MainActivity.restart(ctx) }
        SideButton(stringResource(R.string.erase_and_start_again), danger = true) { confirm = true }
    }
    if (confirm) ConfirmDialog(
        stringResource(R.string.erase_all_records), stringResource(R.string.everything_stored_by_infinity_on_this), stringResource(R.string.erase), { confirm = false },
    ) { scope.launch { container.eraseEverything(); MainActivity.restart(ctx) } }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

@Composable
private fun MainNavigation() {
    val nav = rememberNavController()
    val tabs = listOf(
        Tab("today", stringResource(R.string.today), Icons.Outlined.Today), Tab("habits", stringResource(R.string.habits), Icons.Outlined.Checklist),
        Tab("progress", stringResource(R.string.progress), Icons.AutoMirrored.Outlined.ShowChart), Tab("goals", stringResource(R.string.goals), Icons.Outlined.Flag),
        Tab("profile", stringResource(R.string.profile), Icons.Outlined.PersonOutline),
    )
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    Scaffold(
        containerColor = LocalPalette.current.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { if (route == null || tabs.any { it.route == route }) TabBar(tabs, route, nav) },
    ) { inner -> Routes(nav, Modifier.padding(inner)) }
}

@Composable
private fun TabBar(tabs: List<Tab>, route: String?, nav: NavHostController) {
    val p = LocalPalette.current
    NavigationBar(containerColor = p.surface, tonalElevation = 0.dp) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = route == tab.route,
                onClick = {
                    nav.navigate(tab.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, null) },
                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = p.accent, selectedTextColor = p.accent, indicatorColor = p.card,
                    unselectedIconColor = p.muted, unselectedTextColor = p.muted,
                ),
            )
        }
    }
}

@Composable
private fun Routes(nav: NavHostController, modifier: Modifier) {
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
    val back: () -> Unit = { nav.popBackStack() }
    val id = listOf(navArgument("id") { type = NavType.LongType })
    NavHost(nav, "today", modifier, enterTransition = { fadeIn(tween(220)) }, exitTransition = { fadeOut(tween(160)) }) {
        composable("today") { TodayScreen(go) }
        composable("habits") { HabitsScreen(go) }
        composable("progress") { ProgressScreen(go) }
        composable("goals") { GoalsScreen(go) }
        composable("profile") { ProfileScreen(go) }

        composable("habit/{id}", id) { HabitDetailScreen(it.arguments!!.getLong("id"), go, back) }
        composable("habit-edit/{id}", id) { HabitEditScreen(it.arguments!!.getLong("id"), back) }
        composable("weights") { WeightsScreen(back) }

        composable("recovery") { RecoveryScreen(go, back) }
        composable("tracker/{id}", id) { TrackerScreen(it.arguments!!.getLong("id"), go, back) }
        composable("tracker-edit/{id}", id) { TrackerEditScreen(it.arguments!!.getLong("id"), back) { nav.popBackStack("recovery", false) || nav.popBackStack("today", false) } }
        composable("setback/{id}", id) { SetbackScreen(it.arguments!!.getLong("id"), back) }
        composable("urge") {
            UrgeScreen(back) { tracker ->
                nav.popBackStack()
                nav.navigate("setback/$tracker")
            }
        }

        composable("goal-edit/{id}", id) { GoalEditScreen(it.arguments!!.getLong("id"), back) }

        composable("personal") { PersonalScreen(back) }
        composable("notifications") { NotificationsScreen(back) }
        composable("privacy") { PrivacyScreen(back) }
        composable("backup") { BackupScreen(back) }
        composable("about") { AboutScreen(back) }
    }
}
