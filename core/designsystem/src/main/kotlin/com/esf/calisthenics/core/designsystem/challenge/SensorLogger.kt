package com.esf.calisthenics.core.designsystem.challenge

import android.content.Context
import com.esf.calisthenics.core.domain.challenge.RepEvent
import java.io.File
import java.util.Locale

/**
 * Opt-in sensor log for training a future rep-quality model (see docs/AI_PLAN.md).
 * Anonymous: no name, id or location, only timestamps relative to the set's start, raw sensor values and
 * the labels the rules gave each rep (clean / no rep + fault). Files stay on the phone in
 * Android/data/com.esf.calisthenics/files/sensor_logs/ until the athlete copies or deletes them.
 */
class SensorLogger(private val context: Context, private val test: String) {
    private val samples = StringBuilder()
    private val events = StringBuilder()
    private var t0: Long? = null
    private var n = 0

    private fun rel(t: Long): Long { val s = t0 ?: t.also { t0 = it }; return t - s }

    fun sample(sensor: String, t: Long, v: FloatArray) {
        if (n++ > 60_000) return // ~10 min at 100 Hz is plenty for one set
        if (samples.isNotEmpty()) samples.append(',')
        samples.append("[\"").append(sensor).append("\",").append(rel(t))
        v.take(3).forEach { samples.append(',').append(String.format(Locale.US, "%.4f", it)) }
        samples.append(']')
    }

    fun event(e: RepEvent) {
        if (events.isNotEmpty()) events.append(',')
        val label = when { e.counted -> "clean"; e.fault?.contains("Kip", true) == true -> "kip"; e.fault?.contains("Swing", true) == true -> "swing"; else -> "half_rep" }
        events.append("{\"t\":").append(rel(e.atMs)).append(",\"label\":\"").append(label).append("\",\"grade\":\"").append(e.grade.name).append("\"}")
    }

    /** Writes the set to a JSON file; returns it, or null when nothing was recorded. */
    fun save(mode: String): File? {
        if (n == 0) return null
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "sensor_logs").apply { mkdirs() }
        val f = File(dir, "${System.currentTimeMillis()}_${test}_$mode.json")
        f.writeText("{\"schema\":1,\"test\":\"$test\",\"mode\":\"$mode\",\"columns\":[\"sensor\",\"t_ms\",\"x\",\"y\",\"z\"],\"samples\":[$samples],\"reps\":[$events]}")
        return f
    }

    companion object {
        private const val PREFS = "esf_sensor_logging"
        fun enabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", false)
        fun setEnabled(context: Context, on: Boolean) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }
}
