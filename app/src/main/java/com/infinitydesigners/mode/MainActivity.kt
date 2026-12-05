package com.infinitydesigners.mode

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import com.infinitydesigners.mode.data.Settings
import com.infinitydesigners.mode.ui.AppRoot
import com.infinitydesigners.mode.ui.LocalNav
import com.infinitydesigners.mode.ui.LocalRepo
import com.infinitydesigners.mode.ui.Navigator
import com.infinitydesigners.mode.ui.Tab
import com.infinitydesigners.mode.ui.components.LocalHapticsEnabled
import com.infinitydesigners.mode.ui.screens.LockScreen
import com.infinitydesigners.mode.ui.screens.Onboarding
import com.infinitydesigners.mode.ui.screens.Splash
import com.infinitydesigners.mode.ui.theme.DarkPalette
import com.infinitydesigners.mode.ui.theme.ModeTheme

class MainActivity : FragmentActivity() {
    private var unlocked by mutableStateOf(false)
    private var stoppedAt = 0L
    private var lastSettings: Settings? = null
    private val nav = Navigator()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as ModeApp
        handleIntent(intent)

        setContent {
            val settings by app.repo.settingsFlow.collectAsState(initial = null)
            val s = settings
            lastSettings = s
            ModeTheme(s?.theme ?: "DARK") {
                CompositionLocalProvider(LocalRepo provides app.repo, LocalNav provides nav, LocalHapticsEnabled provides (s?.haptics ?: true)) {
                    Box(Modifier.fillMaxSize().background(DarkPalette.bg.copy(alpha = 0f))) {
                        when {
                            s == null -> Splash()
                            !s.onboarded -> Onboarding()
                            s.lockEnabled && !unlocked -> LockScreen(this@MainActivity, app.secure, s.biometric) { unlocked = true }
                            else -> {
                                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                                LaunchedEffect(Unit) {
                                    if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                AppRoot()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleIntent(i: Intent?) {
        when (i?.getStringExtra(EXTRA_TAB)) {
            "today" -> nav.home(Tab.TODAY)
            "reset" -> nav.home(Tab.RESET)
            "progress" -> nav.home(Tab.PROGRESS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        val timeout = (lastSettings?.lockTimeoutSec ?: 60) * 1000L
        if (stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > timeout) unlocked = false
    }

    companion object { const val EXTRA_TAB = "open_tab" }
}
