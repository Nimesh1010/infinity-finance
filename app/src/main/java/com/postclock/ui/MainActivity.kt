package com.postclock.ui

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.postclock.alarm.Notifier
import com.postclock.core.AppSettings
import com.postclock.core.Occurrence
import com.postclock.core.Profile
import com.postclock.data.Repo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UiState(
    val loaded: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val profiles: List<Profile> = emptyList(),
    val occurrences: List<Occurrence> = emptyList(),
    val warnings: List<String> = emptyList(),
    val draft: Profile? = null
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repo.get(app)

    val state: StateFlow<UiState> = combine(repo.settingsFlow, repo.profilesFlow, repo.occurrencesFlow, repo.warnings, repo.draftFlow) { s, p, o, w, d ->
        UiState(true, s, p, o, w, d)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState())

    init {
        viewModelScope.launch(Dispatchers.IO) { runCatching { repo.refresh(full = false) } }
    }

    fun run(block: suspend Repo.() -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { runCatching { repo.block() } }
    }
}

sealed interface Screen {
    data object Home : Screen
    data class Post(val id: String) : Screen
    data object Settings : Screen
    data class EditProfile(val id: String?, val step: Int) : Screen
    data object AddReminder : Screen
}

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val openId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openId.value = intent?.getStringExtra(Notifier.EXTRA_OCC)
        com.postclock.core.Fmt.h24 = android.text.format.DateFormat.is24HourFormat(this)
        vm.repo.catalog
        setContent { PostClockTheme { AppRoot(vm, openId) } }
    }

    override fun onResume() {
        super.onResume()
        com.postclock.core.Fmt.h24 = android.text.format.DateFormat.is24HourFormat(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Notifier.EXTRA_OCC)?.let { openId.value = it }
    }
}

@Composable
fun AppRoot(vm: MainViewModel, openId: MutableState<String?>) {
    val state by vm.state.collectAsStateWithLifecycle()
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val pendingOpen = openId.value

    LaunchedEffect(pendingOpen, state.loaded) {
        if (pendingOpen != null && state.loaded && state.settings.onboarded) {
            stack.clear(); stack.add(Screen.Home); stack.add(Screen.Post(pendingOpen))
            openId.value = null
        }
    }

    if (!state.loaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (!state.settings.onboarded) {
        SetupFlow(vm, state, existing = null, onboarding = true, startStep = 0, onDone = {})
        return
    }

    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1) { pop() }

    when (val top = stack.last()) {
        Screen.Home -> DashboardScreen(vm, state, onOpen = { push(Screen.Post(it)) }, onSettings = { push(Screen.Settings) },
            onAdd = { push(Screen.AddReminder) }, onEditProfile = { push(Screen.EditProfile(it, 3)) })
        is Screen.Post -> PostScreen(vm, state, top.id, onBack = { pop() })
        Screen.Settings -> SettingsScreen(vm, state, onBack = { pop() }, onEditProfile = { id, step -> push(Screen.EditProfile(id, step)) })
        is Screen.EditProfile -> SetupFlow(vm, state, existing = state.profiles.firstOrNull { it.id == top.id }, onboarding = false,
            startStep = if (top.id == null) 0 else top.step, onDone = { pop() })
        Screen.AddReminder -> AddReminderScreen(vm, state, onBack = { pop() })
    }
}
