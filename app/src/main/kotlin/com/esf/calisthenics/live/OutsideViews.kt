package com.esf.calisthenics.live

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.EsfApplication
import com.esf.calisthenics.MainActivity
import com.esf.calisthenics.R
import com.esf.calisthenics.core.domain.training.SessionLine
import com.esf.calisthenics.core.domain.training.SessionStep
import com.esf.calisthenics.core.domain.training.SessionSteps
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.OpenSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/**
 * The app outside the app: the workout under way as a notification, readable on the lock screen, and the home screen widget.
 * Both stay when Android closes the app; a tap on their button starts it again in the background for a moment.
 */
class OutsideViews(private val context: Context, private val c: AppContainer) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs by lazy { context.getSharedPreferences("esf_live", Context.MODE_PRIVATE) }
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    /** The switch in Settings. */
    var onLockScreen: Boolean
        get() = prefs.getBoolean("lock_screen", true)
        set(on) {
            prefs.edit().putBoolean("lock_screen", on).apply()
            scope.launch { refresh() }
        }

    /** The question of Android 13 and later was already asked from the pill. */
    var asked: Boolean
        get() = prefs.getBoolean("asked", false)
        set(yes) = prefs.edit().putBoolean("asked", yes).apply()

    val allowed: Boolean get() = manager.areNotificationsEnabled()

    fun start() {
        scope.launch {
            c.sessions.load()
            combine(c.sessions.open, c.observeAthlete()) { open, athlete -> athlete to open }.conflate().collect { (athlete, open) -> draw(athlete, open) }
        }
    }

    suspend fun refresh() = draw(c.athleteRepo.current(), c.sessions.open.value)

    private fun draw(athlete: Athlete?, open: OpenSession?) {
        val s = open?.takeIf { it.resumable(c.clock.nowMillis(), athlete?.workouts?.maxOfOrNull { w -> w.atMillis }) }
        if (s != null && onLockScreen && allowed) show(s) else manager.cancel(ID)
        TodayWidget.update(context, athlete, s, c)
    }

    private fun show(s: OpenSession) {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Workout under way", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "The exercise, the rest and a button for the next step, also on the lock screen"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        val line = SessionSteps.line(s.circuit, s.run)
        val now = System.currentTimeMillis()
        // The rest counts down; otherwise the time since the start.
        val clock = now + ((line.restUntil ?: s.run.startedAt) - c.clock.nowMillis())
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_workout)
            .setColor(context.getColor(R.color.esf_accent))
            .setContentTitle(line.title)
            .setContentText(line.detail)
            .setSubText(s.circuit.name)
            .setContentIntent(open(context, start = true))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, (line.progress * 100).toInt(), false)
            .setTimeoutAfter(OpenSession.KEEP_MS)
        if (s.run.endedAt == null) n.setWhen(clock).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(line.restUntil != null)
        button(context, line, s)?.let { n.addAction(Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_workout), line.button, it).build()) }
        manager.notify(ID, n.build())
    }

    companion object {
        private const val CHANNEL = "workout"
        private const val ID = 1
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        /** Opens the app; with [start], on the workout: the one under way, or else today's, which begins at once. */
        fun open(context: Context, start: Boolean = false): PendingIntent = PendingIntent.getActivity(
            context, if (start) 2 else 1,
            Intent(context, MainActivity::class.java).setAction(if (start) MainActivity.START_TODAY else Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS,
        )

        /** The next step without opening the app. */
        fun button(context: Context, line: SessionLine, s: OpenSession): PendingIntent? = line.step?.let {
            PendingIntent.getBroadcast(context, 3, Intent(context, StepReceiver::class.java).putExtra("step", it.name).putExtra("stamp", SessionSteps.stamp(s.run)), FLAGS)
        }
    }
}

/** The button of the notification and of the widget. */
class StepReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = (context.applicationContext as? EsfApplication)?.container ?: return
        val step = SessionStep.entries.firstOrNull { it.name == intent.getStringExtra("step") } ?: return
        val stamp = intent.getStringExtra("stamp") ?: return
        val pending = goAsync()
        c.outside.scope.launch {
            try {
                c.sessions.step(step, stamp)
                c.outside.refresh()
            } finally {
                pending.finish()
            }
        }
    }
}
