package com.esf.calisthenics.live

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.EsfApplication
import com.esf.calisthenics.R
import com.esf.calisthenics.core.designsystem.fillingAthleteImage
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.domain.training.SessionSteps
import com.esf.calisthenics.core.domain.training.TrainingWeek
import com.esf.calisthenics.core.domain.training.recommendedMode
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.OpenSession
import kotlinx.coroutines.launch

/** Today's workout on the home screen, in one tap, next to the athlete that fills up over the week. During a workout: the next step. */
class TodayWidget : AppWidgetProvider() {
    /** Also every few hours, so that a new day and a new week show. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = redraw(context)

    /** Made bigger or smaller by the user, or the phone was turned. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = redraw(context)

    private fun redraw(context: Context) {
        val c = (context.applicationContext as? EsfApplication)?.container ?: return
        val pending = goAsync()
        c.outside.scope.launch { try { c.outside.refresh() } finally { pending.finish() } }
    }

    companion object {
        private val FULL = Color(0xFFC6FF3D)
        private val EMPTY = Color(0xFF34314F)

        private class Content(val kicker: String, val title: String, val detail: String, val button: String?, val tap: android.app.PendingIntent?, val fullness: Float, val days: String, val progress: Int?)

        fun update(context: Context, athlete: Athlete?, open: OpenSession?, c: AppContainer) {
            val manager = AppWidgetManager.getInstance(context) ?: return // null on the few devices without widgets
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
            if (ids.isEmpty()) return
            val content = content(context, athlete, open, c)
            val small = views(context, content, wide = false)
            val wide = views(context, content, wide = true)
            for (id in ids) {
                val views = if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(SizeF(100f, 40f) to small, SizeF(220f, 100f) to wide))
                else {
                    val o = manager.getAppWidgetOptions(id)
                    if (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= 220 && o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) >= 100) wide else small
                }
                manager.updateAppWidget(id, views)
            }
        }

        private fun content(context: Context, a: Athlete?, open: OpenSession?, c: AppContainer): Content {
            val today = c.clock.nowMillis() / DAY_MS
            val trained = a?.let { TrainingWeek.trained(it, today) } ?: List(7) { false }
            val goal = a?.let(TrainingDays::perWeek) ?: TrainingWeek.FULL_DAYS
            val fullness = TrainingWeek.fullness(trained, goal)
            val days = "${trained.count { it }} of $goal days"
            if (a?.assessment == null) return Content("ESF Calisthenics", "Find your level", "7 short questions", "Start", OutsideViews.open(context), fullness, days, null)
            if (open != null) {
                val line = SessionSteps.line(open.circuit, open.run)
                return Content("Workout under way", line.title, line.detail, line.button, OutsideViews.button(context, line, open) ?: OutsideViews.open(context), fullness, days, (line.progress * 100).toInt())
            }
            if (Pauses.current(a) != null) return Content("Your training is paused", "Get well soon", "Your streaks are safe", null, null, fullness, days, null)
            val mode = a.recommendedMode()
            val name = "${a.tier.displayName} ${mode.displayName}"
            if (a.lastWorkoutEpochDay == today) return Content("Today's training is done", name, "Rest counts too", null, null, fullness, days, null)
            // A rest day they chose, unless a missed workout can be done today.
            if (!TrainingDays.planned(a, today) && TrainingDays.missed(a, today)?.let { TrainingDays.freeDay(a, it, today) } != today) {
                val next = TrainingDays.next(a, today)?.let { "Next: ${TrainingWeek.say(it, today)}" } ?: "Rest counts too"
                return Content("Rest counts too", "Rest day", next, null, null, fullness, days, null)
            }
            return Content("Your workout today", name, "about ${c.generateCircuit(a, a.tier, mode).estimatedMinutes} min", "Start", OutsideViews.open(context, start = true), fullness, days, null)
        }

        private fun views(context: Context, w: Content, wide: Boolean) = RemoteViews(context.packageName, if (wide) R.layout.widget_wide else R.layout.widget_small).apply {
            setTextViewText(R.id.title, w.title)
            setOnClickPendingIntent(R.id.root, OutsideViews.open(context))
            setViewVisibility(R.id.button, if (w.button == null) View.GONE else View.VISIBLE)
            w.button?.let { setTextViewText(R.id.button, it) }
            w.tap?.let { setOnClickPendingIntent(R.id.button, it) }
            if (!wide) return@apply
            setTextViewText(R.id.kicker, w.kicker)
            setTextViewText(R.id.detail, w.detail)
            setTextViewText(R.id.days, w.days)
            // Twice the size in dp at most: the pictures of a widget share a small allowance.
            setImageViewBitmap(R.id.figure, fillingAthleteImage(w.fullness, (96 * context.resources.displayMetrics.density.coerceAtMost(2f)).toInt(), FULL, EMPTY).asAndroidBitmap())
            setContentDescription(R.id.figure, "Your athlete: ${w.days}")
            setViewVisibility(R.id.progress, if (w.progress == null) View.GONE else View.VISIBLE)
            w.progress?.let { setProgressBar(R.id.progress, 100, it, false) }
        }
    }
}
