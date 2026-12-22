package com.esf.calisthenics

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.esf.calisthenics.core.designsystem.EsfTheme

class MainActivity : ComponentActivity() {
    private val container get() = (application as EsfApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Exit: the logo zooms toward the viewer and fades, revealing the app (skipped with reduced motion).
        splash.setOnExitAnimationListener { provider ->
            val reduced = android.provider.Settings.Global.getFloat(
                contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
            ) == 0f
            if (reduced) { provider.remove(); return@setOnExitAnimationListener }
            provider.iconView.animate().scaleX(1.6f).scaleY(1.6f).alpha(0f).setDuration(380L)
                .setInterpolator(android.view.animation.AnticipateInterpolator()).start()
            provider.view.animate().alpha(0f).setStartDelay(120L).setDuration(380L).withEndAction { provider.remove() }.start()
        }
        enableEdgeToEdge()
        applyDebugTimescale(intent)
        com.esf.calisthenics.core.designsystem.EsfThemeState.load(this)
        setContent {
            EsfTheme {
                // Status / navigation bar icons follow the app's own Night / Day theme, not the phone's.
                val dark = com.esf.calisthenics.core.designsystem.EsfThemeState.dark
                androidx.compose.runtime.LaunchedEffect(dark) {
                    val t = android.graphics.Color.TRANSPARENT
                    enableEdgeToEdge(
                        statusBarStyle = if (dark) androidx.activity.SystemBarStyle.dark(t) else androidx.activity.SystemBarStyle.light(t, t),
                        navigationBarStyle = if (dark) androidx.activity.SystemBarStyle.dark(t) else androidx.activity.SystemBarStyle.light(t, t),
                    )
                }
                EsfApp(container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        applyDebugTimescale(intent)
    }

    /** Debuggable builds only: `--ef timescale 10` runs every timer 10× faster (for emulator testing). */
    private fun applyDebugTimescale(intent: Intent?) {
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (!debuggable || intent?.hasExtra("timescale") != true) return
        container.clock.setScale(intent.getFloatExtra("timescale", 1f).toDouble())
    }
}
