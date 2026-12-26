package com.infinitygroup.discipline

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.infinitygroup.discipline.ui.AppRoot
import com.infinitygroup.discipline.ui.components.SecureWindow
import com.infinitygroup.discipline.ui.theme.InfinityTheme
import com.infinitygroup.discipline.ui.theme.isDark

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The recent-apps preview never shows content, while screenshots stay possible on ordinary screens.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        val container = (application as InfinityApp).container
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(null)
            settings?.let { s ->
                val dark = isDark(s.theme)
                LaunchedEffect(dark) {
                    val clear = android.graphics.Color.TRANSPARENT
                    val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                    enableEdgeToEdge(style, style)
                }
                LaunchedEffect(s.blockScreenshots) {
                    SecureWindow.always = s.blockScreenshots
                    SecureWindow.apply(window)
                }
                InfinityTheme(s.theme) { AppRoot(container, s) }
            }
        }
    }

    companion object {
        /** Starts again with nothing held in memory, after a restore or a full erase. */
        fun restart(ctx: Context) {
            val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: return
            ctx.startActivity(Intent.makeRestartActivityTask(intent.component))
            Runtime.getRuntime().exit(0)
        }
    }
}
