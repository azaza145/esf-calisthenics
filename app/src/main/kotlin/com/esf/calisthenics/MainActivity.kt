package com.esf.calisthenics

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.lifecycle.lifecycleScope
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.esf.calisthenics.hub.CHANGED_LINK
import com.esf.calisthenics.hub.LinkSays
import com.esf.calisthenics.hub.readLink
import com.esf.calisthenics.hub.takeEvent
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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
            if (reduced) { provider.remove(); styleSystemBars(); return@setOnExitAnimationListener }
            // Android can show the splash without its icon, when the app is reopened after being closed in the background: reading it then throws.
            runCatching { provider.iconView }.getOrNull()?.animate()?.scaleX(1.6f)?.scaleY(1.6f)?.alpha(0f)?.setDuration(380L)
                ?.setInterpolator(android.view.animation.AnticipateInterpolator())?.start()
            provider.view.animate().alpha(0f).setStartDelay(120L).setDuration(380L).withEndAction { provider.remove(); styleSystemBars() }.start()
        }
        enableEdgeToEdge()
        applyDebugTimescale(intent)
        handleLink(intent)
        warmUpAthlete()
        com.esf.calisthenics.core.designsystem.EsfThemeState.load(this)
        setContent {
            EsfTheme {
                // Status / navigation bar icons follow the app's own Night / Day theme, not the phone's.
                val dark = com.esf.calisthenics.core.designsystem.EsfThemeState.dark
                androidx.compose.runtime.LaunchedEffect(dark) { styleSystemBars() }
                EsfApp(container, debugRoute = remember { debugRoute(intent) })
            }
        }
    }

    /** The 3D athlete of Home is made ready while the first screen is still being built, and kept for the next time, also after a new look. */
    private fun warmUpAthlete() {
        if (com.esf.calisthenics.core.designsystem.avatar.AvatarDrawing.plain || debugRoute(intent) != null) return
        lifecycleScope.launch {
            container.athleteRepo.athlete
                .map { a -> a?.takeIf { it.isAssessed && it.prefs != null }?.let { com.esf.calisthenics.core.domain.avatar.AvatarEngine.forAthlete(it) } }
                .distinctUntilChanged()
                .collectLatest { if (it != null) com.esf.calisthenics.core.avatar3d.Avatar3D.warmUp(applicationContext, it) }
        }
    }

    /** Also after the splash screen goes: removing it puts the theme's own bar colours back, white icons on a white page by day. */
    private fun styleSystemBars() {
        val t = android.graphics.Color.TRANSPARENT
        val style = if (com.esf.calisthenics.core.designsystem.EsfThemeState.dark) androidx.activity.SystemBarStyle.dark(t) else androidx.activity.SystemBarStyle.light(t, t)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        applyDebugTimescale(intent)
        handleLink(intent)
    }

    /** esf://challenge?... from a friend: stored in the inbox and shown on the Hub. esf://event?... goes to Your events. A link that was changed only shows why nothing was taken from it. */
    private fun handleLink(intent: Intent?) {
        if (intent?.action == START_TODAY) {
            container.startToday.value = true
            setIntent(Intent(intent).setAction(Intent.ACTION_MAIN)) // or turning a closed app back on would start it again
            return
        }
        val data = intent?.dataString ?: return
        if (!data.startsWith("esf://")) return
        container.readingLink = true
        kotlinx.coroutines.MainScope().launch {
            when (val said = container.readLink(data)) {
                is LinkSays.Event -> container.takeEvent(said)
                is LinkSays.News -> container.incomingFriend.value = said.friend
                is LinkSays.Board -> container.incomingClub.value = said.crew
                is LinkSays.Challenge -> {
                    container.incomingChallenge.value = said.payload
                    container.growth.update { com.esf.calisthenics.core.domain.growth.ChallengeLink.receive(it, said.payload, container.clock.nowMillis()) }
                }
                LinkSays.Changed -> container.linkNote.value = CHANGED_LINK
                LinkSays.Nothing -> container.linkNote.value = "This link can't be read. Ask for the message again and copy all of it."
            }
            container.readingLink = false
        }
    }

    companion object {
        /** The widget's Start button. */
        const val START_TODAY = "com.esf.calisthenics.START_TODAY"
    }

    /** Debuggable builds only: `--es route hub_quest` opens a screen directly (for the emulator check). */
    private fun debugRoute(intent: Intent?): String? =
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) intent?.getStringExtra("route") else null

    /** Debuggable builds only: `--ef timescale 10` runs every timer 10× faster (for emulator testing).
     *  `--ez plain_athletes true` draws athletes as circles, also in the release build but there on emulators only: CI's has no real GPU.
     *  `--ez software_3d true`, under the same conditions, draws the 3D athlete even without a real GPU. */
    private fun applyDebugTimescale(intent: Intent?) {
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val emulator = android.os.Build.HARDWARE in setOf("ranchu", "goldfish")
        if ((debuggable || emulator) && intent?.hasExtra("plain_athletes") == true) com.esf.calisthenics.core.designsystem.avatar.AvatarDrawing.plain = true
        if ((debuggable || emulator) && intent?.hasExtra("software_3d") == true) com.esf.calisthenics.core.avatar3d.Avatar3D.allowSoftwareGpu()
        if (!debuggable || intent?.hasExtra("timescale") != true) return
        container.clock.setScale(intent.getFloatExtra("timescale", 1f).toDouble())
    }
}
