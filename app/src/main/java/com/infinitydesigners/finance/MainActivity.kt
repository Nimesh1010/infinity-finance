package com.infinitydesigners.finance

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.infinitydesigners.finance.ui.AppRoot
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.LocalHideMoney
import com.infinitydesigners.finance.ui.screens.LockScreen
import com.infinitydesigners.finance.ui.screens.SetupScreen
import com.infinitydesigners.finance.ui.theme.InfinityTheme

class MainActivity : FragmentActivity() {
    private val vm: MainViewModel by viewModels()
    private var unlocked by mutableStateOf(false)
    private var stoppedAt = 0L
    var quickAdd by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        quickAdd = intent?.getBooleanExtra(EXTRA_QUICK_ADD, false) == true

        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val s = settings
            InfinityTheme(s?.theme ?: "LIGHT") {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when {
                        s == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        !s.setupDone -> SetupScreen(vm)
                        s.lockEnabled && !unlocked -> LockScreen(this@MainActivity, (application as FinanceApp).secure) { unlocked = true }
                        else -> {
                            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                            LaunchedEffect(Unit) {
                                if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            CompositionLocalProvider(LocalHideMoney provides s.hideValues) {
                                AppRoot(vm, this@MainActivity)
                            }
                        }
                    }
                    LaunchedEffect(s?.blockScreenshots) {
                        if (s?.blockScreenshots == true) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_QUICK_ADD, false)) quickAdd = true
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        val timeout = (vm.settings.value?.lockTimeoutSec ?: 60) * 1000L
        if (stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > timeout) unlocked = false
    }

    companion object { const val EXTRA_QUICK_ADD = "quick_add" }
}
