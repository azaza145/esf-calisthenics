package com.esf.calisthenics.core.designsystem.challenge

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.domain.challenge.BeatGrade
import com.esf.calisthenics.core.domain.challenge.ChallengeRule
import com.esf.calisthenics.core.domain.challenge.ChallengeType
import com.esf.calisthenics.core.domain.challenge.HoldTiltMonitor
import com.esf.calisthenics.core.domain.challenge.PocketRepDetector
import com.esf.calisthenics.core.domain.challenge.ProximityBeatCounter
import com.esf.calisthenics.core.domain.challenge.RepEvent
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.Tempo
import com.esf.calisthenics.core.domain.challenge.cleanTaps
import kotlinx.coroutines.delay
import kotlin.math.max

/** What a live set produced. [value] is reps or seconds at the variation that was tested. */
data class LiveResult(
    val value: Double,
    val mode: SensorMode,
    val stoppedForPain: Boolean = false,
    val capReached: Boolean = false,
    val formStopped: Boolean = false,
    val events: List<RepEvent> = emptyList(),
    val smoothness: Int? = null,
    val bestCombo: Int = 0,
    val score: Int = 0,
    /** Produced by the debug simulator: shown as simulated and never verified. */
    val simulated: Boolean = false,
)

/** Sensor time base: real elapsed time, never the (debug-scalable) app clock. */
fun sensorNow(): Long = SystemClock.elapsedRealtime()

/** Listens to one sensor while [enabled]; returns false when the phone has no such sensor. */
@Composable
fun rememberSensor(
    type: Int,
    enabled: Boolean,
    simulate: ((Long) -> FloatArray)? = null,
    onEvent: (FloatArray, Long, Float) -> Unit,
): Boolean {
    val cbSim by rememberUpdatedState(onEvent)
    val sim by rememberUpdatedState(simulate)
    if (simulate != null) {
        // Debug simulator: scripted values at 50 Hz instead of the hardware sensor (range 5 for proximity).
        LaunchedEffect(enabled) {
            if (!enabled) return@LaunchedEffect
            val t0 = sensorNow()
            while (true) {
                val now = sensorNow()
                sim?.let { cbSim(it(now - t0), now, 5f) }
                delay(com.esf.calisthenics.core.domain.challenge.SimulatedSignals.STEP_MS)
            }
        }
        return true
    }
    val context = LocalContext.current
    val sm = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensor = remember(type) { sm.getDefaultSensor(type) }
    val cb by rememberUpdatedState(onEvent)
    DisposableEffect(sensor, enabled) {
        if (sensor == null || !enabled) return@DisposableEffect onDispose { }
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) = cb(e.values.copyOf(), sensorNow(), e.sensor.maximumRange)
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(l) }
    }
    return sensor != null
}

/**
 * Tempo metronome: a low beep when the lowering starts, a high beep and a buzz at the bottom
 * (the moment to touch / pause), a low beep when pushing back up. No voice, so it works with the
 * screen out of sight.
 */
@Composable
fun TempoMetronome(tempo: Tempo, startMs: Long, enabled: Boolean) {
    val context = LocalContext.current
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 85) }.getOrNull() }
    val vib = remember { context.getSystemService(Vibrator::class.java) }
    DisposableEffect(Unit) { onDispose { tone?.release() } }
    LaunchedEffect(enabled, startMs, tempo) {
        if (!enabled) return@LaunchedEffect
        val period = (tempo.period * 1000).toLong()
        val marks = listOf(0L to false, (tempo.down * 1000).toLong() to true, ((tempo.down + tempo.pause) * 1000).toLong() to false)
        var cycle = 0L
        while (true) {
            for ((offset, bottom) in marks) {
                val at = startMs + cycle * period + offset
                val wait = at - sensorNow()
                if (wait > 0) delay(wait)
                if (bottom) {
                    tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 140)
                    runCatching { vib?.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE)) }
                } else tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
            }
            cycle++
        }
    }
}

private enum class LivePhase { READY, CALIBRATING, RUNNING }

/**
 * One live set, measured in the chosen [mode]. Ends on Stop, Pain / stop, the cap, the countdown,
 * [idleEndSeconds] without a rep, or two form breaks in a row.
 */
@Composable
fun LiveChallengePanel(
    key: String,
    rule: ChallengeRule,
    mode: SensorMode,
    tempo: Tempo,
    isHold: Boolean,
    unitShort: String,
    cap: Int?,
    countdownSeconds: Int?,
    hint: String?,
    logger: SensorLogger?,
    onDone: (LiveResult) -> Unit,
    idleEndSeconds: Int = 10,
    onCancel: (() -> Unit)? = null,
) {
    var phase by remember(key, mode) { mutableStateOf(LivePhase.READY) }
    var startedAt by remember(key, mode) { mutableLongStateOf(0L) }
    var metronome by remember(key) { mutableStateOf(rule.type == ChallengeType.DYNAMIC) }
    val simulated = SensorSimulator.scriptFor(mode) != null
    val doneRaw by rememberUpdatedState(onDone)
    val done: (LiveResult) -> Unit = { r -> doneRaw(r.copy(simulated = simulated)) }
    val needsCalibration = mode == SensorMode.TOUCH_TO_SCORE || mode == SensorMode.POCKET || mode == SensorMode.HOLD_TILT

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, textAlign = TextAlign.Center)
        when (phase) {
            LivePhase.READY -> {
                Spacer(Modifier.height(8.dp))
                Text(mode.howTo, style = MaterialTheme.typography.bodyMedium, color = EsfColors.TextMuted, textAlign = TextAlign.Center)
                if (!isHold && rule.type == ChallengeType.DYNAMIC) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Metronome ${tempo.label}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.size(8.dp))
                        Switch(checked = metronome, onCheckedChange = { metronome = it })
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { startedAt = sensorNow(); phase = if (needsCalibration) LivePhase.CALIBRATING else LivePhase.RUNNING },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text(if (needsCalibration) "Start (2 s calibration)" else if (isHold) "Start hold" else "Start", fontWeight = FontWeight.Bold) }
                if (onCancel != null) androidx.compose.material3.TextButton(onClick = onCancel) { Text("Back to rules / change mode") }
            }
            LivePhase.CALIBRATING, LivePhase.RUNNING -> {
              SensorSimulator.scriptFor(mode)?.let { SimulatedBanner(it.title + ": " + it.expect) }
              when (mode) {
                SensorMode.TOUCH_TO_SCORE -> TouchToScore(key, rule, tempo, cap, phase, metronome, logger, idleEndSeconds,
                    onCalibrated = { startedAt = sensorNow(); phase = LivePhase.RUNNING }, onDone = done)
                SensorMode.POCKET -> PocketPanel(key, cap, countdownSeconds, phase, metronome, tempo, rule, logger, idleEndSeconds,
                    onCalibrated = { startedAt = sensorNow(); phase = LivePhase.RUNNING }, onDone = done)
                SensorMode.HOLD_TILT -> HoldTiltPanel(key, cap, phase, logger,
                    onCalibrated = { startedAt = sensorNow(); phase = LivePhase.RUNNING }, onDone = done)
                else -> TapPanel(key, rule, isHold, unitShort, cap, countdownSeconds, metronome, tempo, startedAt, idleEndSeconds, onDone = done)
              }
            }
        }
    }
}

@Composable
private fun Calibrating(text: String, startedAt: Long, onDone: () -> Unit) {
    var left by remember { mutableIntStateOf(2) }
    LaunchedEffect(startedAt) {
        while (sensorNow() - startedAt < 2000) { left = (2 - (sensorNow() - startedAt) / 1000).toInt().coerceAtLeast(1); delay(100) }
        onDone()
    }
    Spacer(Modifier.height(16.dp))
    Text("CALIBRATING", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
    Text("$left", fontSize = 64.sp, fontWeight = FontWeight.Black)
    Text(text, color = EsfColors.TextMuted, textAlign = TextAlign.Center)
}

@Composable
private fun StopRow(onStop: () -> Unit, onPain: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onStop) { Text("Stop") }
        PainStopButton(onPain)
    }
}

// ---------------------------------------------------------------- Tap

@Composable
private fun TapPanel(
    key: String, rule: ChallengeRule, isHold: Boolean, unitShort: String, cap: Int?, countdownSeconds: Int?,
    metronome: Boolean, tempo: Tempo, startedAt: Long, idleEndSeconds: Int, onDone: (LiveResult) -> Unit,
) {
    val taps = remember(key) { mutableStateListOf<Long>() }
    var t by remember { mutableLongStateOf(sensorNow()) }
    var finished by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { while (true) { t = sensorNow(); delay(150) } }
    val reps = cleanTaps(taps, rule.minRepSeconds).size
    fun finish(value: Double, pain: Boolean = false, capHit: Boolean = false) {
        if (finished) return
        finished = true
        onDone(LiveResult(value, SensorMode.TAP, stoppedForPain = pain, capReached = capHit))
    }
    TempoMetronome(tempo, startedAt, metronome && !isHold)
    if (isHold) {
        val secs = (t - startedAt) / 1000
        LaunchedEffect(secs) { if (cap != null && secs >= cap) finish(cap.toDouble(), capHit = true) }
        Text(formatClock(secs), fontSize = 64.sp, fontWeight = FontWeight.Black, color = EsfColors.Accent)
        Text("holding…", color = EsfColors.TextMuted)
        Spacer(Modifier.height(12.dp))
        BigButton("STOP", EsfColors.Loss) { finish(((sensorNow() - startedAt) / 1000).toDouble()) }
        PainStopButton({ finish(((sensorNow() - startedAt) / 1000).toDouble(), pain = true) })
    } else {
        LaunchedEffect(t) {
            when {
                cap != null && reps >= cap -> finish(cap.toDouble(), capHit = true)
                countdownSeconds != null && t - startedAt >= countdownSeconds * 1000L -> finish(reps.toDouble())
                countdownSeconds == null && taps.isNotEmpty() && t - taps.last() >= idleEndSeconds * 1000L -> finish(reps.toDouble())
            }
        }
        val sub = when {
            countdownSeconds != null -> "${formatClock(countdownSeconds - (t - startedAt) / 1000)} left"
            taps.isEmpty() -> "waiting for your first rep"
            else -> "ends in ${(idleEndSeconds - (t - taps.last()) / 1000).coerceAtLeast(0)} s without a rep"
        }
        Text(sub, color = EsfColors.TextMuted)
        Spacer(Modifier.height(8.dp))
        BigButton("TAP\n$reps${cap?.let { " / $it" } ?: ""} $unitShort", EsfColors.Accent) { taps += sensorNow() }
        Spacer(Modifier.height(8.dp))
        StopRow({ finish(reps.toDouble()) }, { finish(reps.toDouble(), pain = true) })
    }
}

// ---------------------------------------------------------------- Touch-to-Score

@Composable
private fun TouchToScore(
    key: String, rule: ChallengeRule, tempo: Tempo, cap: Int?, phase: LivePhase, metronome: Boolean,
    logger: SensorLogger?, idleEndSeconds: Int, onCalibrated: () -> Unit, onDone: (LiveResult) -> Unit,
) {
    var counter by remember(key) { mutableStateOf<ProximityBeatCounter?>(null) }
    var startMs by remember(key) { mutableLongStateOf(0L) }
    var tick by remember { mutableIntStateOf(0) }
    var last by remember(key) { mutableStateOf<RepEvent?>(null) }
    var finished by remember(key) { mutableStateOf(false) }
    var calibStart by remember(key) { mutableLongStateOf(sensorNow()) }
    var t by remember { mutableLongStateOf(sensorNow()) }
    LaunchedEffect(key) { while (true) { t = sensorNow(); delay(33) } }

    fun feed(near: Boolean, at: Long) {
        logger?.sample("proximity", at, floatArrayOf(if (near) 1f else 0f))
        val ev = counter?.feed(near, at) ?: return
        logger?.event(ev)
        last = ev; tick++
    }
    val simScript = SensorSimulator.scriptFor(SensorMode.TOUCH_TO_SCORE)
    val hasSensor = rememberSensor(
        Sensor.TYPE_PROXIMITY, phase == LivePhase.RUNNING,
        simulate = simScript?.let { sc -> { t -> floatArrayOf(if (com.esf.calisthenics.core.domain.challenge.SimulatedSignals.near(sc, tempo, t)) 0f else 5f) } },
    ) { v, at, range ->
        feed(v[0] < minOf(range, 5f) && v[0] < range, at)
    }
    if (phase == LivePhase.CALIBRATING) {
        Calibrating("Phone flat under your face. Get into the top of the push-up and hold still.", calibStart) {
            startMs = sensorNow(); counter = ProximityBeatCounter(tempo, startMs, minRepMs = (rule.minRepSeconds * 1000).toLong()); onCalibrated()
        }
        return
    }
    val c = counter ?: return
    TempoMetronome(tempo, startMs, metronome)
    fun finish(pain: Boolean = false, capHit: Boolean = false) {
        if (finished) return
        finished = true
        logger?.save("touch_to_score")
        onDone(LiveResult(c.reps.toDouble(), SensorMode.TOUCH_TO_SCORE, pain, capHit, c.stopped, c.events.toList(), null, c.bestCombo, c.score))
    }
    val lastAttempt = c.events.lastOrNull()?.atMs ?: startMs
    LaunchedEffect(tick, t / 500) {
        when {
            cap != null && c.reps >= cap -> finish(capHit = true)
            c.stopped -> finish()
            t - lastAttempt > idleEndSeconds * 1000L + (tempo.period * 1000).toLong() -> finish()
        }
    }
    // Boss bar: one hit per clean rep; at zero the next variation takes over.
    val boss = cap ?: 15
    Text("BOSS · ${rule.type.title.uppercase()}", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
    ProgressBar(1f - (c.reps.toFloat() / boss).coerceIn(0f, 1f), Modifier.fillMaxWidth(), height = 10.dp)
    Text("${max(0, boss - c.reps)} clean reps to beat it", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
    Spacer(Modifier.height(10.dp))
    val ph = c.phase(t).toFloat()
    val downFrac = (tempo.down / tempo.period).toFloat()
    // Ring closes on the target as the bottom beat approaches.
    Box(
        Modifier.size(240.dp).clip(CircleShape).background(Color(0xFF15151F)).pointerInput(key) {
            // Nose / chin touch on the screen counts like the proximity sensor.
            awaitEachGesture {
                awaitFirstDown(); feed(true, sensorNow())
                waitForUpOrCancellation(); feed(false, sensorNow())
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(240.dp)) {
            val r = size.minDimension / 2
            drawCircle(EsfColors.Accent.copy(alpha = 0.25f), r * 0.32f)
            val k = if (ph <= downFrac) 1f - ph / downFrac else 0f
            drawCircle(EsfColors.Accent, r * (0.32f + 0.62f * k), style = Stroke(6.dp.toPx()))
            drawCircle(Color.White, r * 0.32f, Offset(r, r), style = Stroke(2.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${c.reps}", fontSize = 56.sp, fontWeight = FontWeight.Black)
            last?.let {
                Text(it.grade.title.uppercase(), fontWeight = FontWeight.Black, color = when (it.grade) {
                    BeatGrade.PERFECT -> Color(0xFF69F0AE); BeatGrade.GOOD -> EsfColors.Accent; BeatGrade.MISS -> EsfColors.Loss
                })
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("Combo ×${c.combo} · Score ${c.score}", fontWeight = FontWeight.Bold)
    if (!hasSensor) Text("No proximity sensor: touch the circle with your nose or chin.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
    last?.fault?.let { Text(it, color = EsfColors.Loss, style = MaterialTheme.typography.bodySmall) }
    Spacer(Modifier.height(8.dp))
    StopRow({ finish() }, { finish(pain = true) })
}

// ---------------------------------------------------------------- Pocket

@Composable
private fun PocketPanel(
    key: String, cap: Int?, countdownSeconds: Int?, phase: LivePhase, metronome: Boolean, tempo: Tempo,
    rule: ChallengeRule, logger: SensorLogger?, idleEndSeconds: Int, onCalibrated: () -> Unit, onDone: (LiveResult) -> Unit,
) {
    val det = remember(key) { PocketRepDetector(minRepMs = (rule.minRepSeconds * 1000).toLong()) }
    var tick by remember { mutableIntStateOf(0) }
    var startMs by remember(key) { mutableLongStateOf(0L) }
    var finished by remember(key) { mutableStateOf(false) }
    val trace = remember(key) { ArrayDeque<Float>() }
    var calibStart by remember(key) { mutableLongStateOf(sensorNow()) }
    var t by remember { mutableLongStateOf(sensorNow()) }
    LaunchedEffect(key) { while (true) { t = sensorNow(); delay(100) } }
    val hasSensor = rememberSensor(
        Sensor.TYPE_ACCELEROMETER, true,
        simulate = SensorSimulator.scriptFor(SensorMode.POCKET)?.let { sc -> { t -> com.esf.calisthenics.core.domain.challenge.SimulatedSignals.accel(sc, t) } },
    ) { v, at, _ ->
        logger?.sample("accel", at, v)
        // During calibration the detector only learns gravity.
        val ev = det.feed(v[0].toDouble(), v[1].toDouble(), v[2].toDouble(), at)
        if (phase == LivePhase.RUNNING && ev != null) logger?.event(ev)
        trace.addLast(det.vertical.toFloat()); if (trace.size > 120) trace.removeFirst()
        tick++
    }
    if (phase == LivePhase.CALIBRATING) {
        Calibrating("Phone snug in your pocket. Stand (or hang) still.", calibStart) { startMs = sensorNow(); onCalibrated() }
        return
    }
    TempoMetronome(tempo, startMs, metronome)
    // Reps counted during calibration don't count.
    val baseline = remember(key) { det.events.size }
    val events = det.events.drop(baseline)
    val reps = events.count { it.counted }
    fun finish(pain: Boolean = false, capHit: Boolean = false) {
        if (finished) return
        finished = true
        logger?.save("pocket")
        onDone(LiveResult(reps.toDouble(), SensorMode.POCKET, pain, capHit, det.stopped, events, det.averageSmoothness))
    }
    val lastRep = events.lastOrNull()?.atMs
    LaunchedEffect(t / 300, tick / 25) {
        when {
            cap != null && reps >= cap -> finish(capHit = true)
            det.stopped -> finish()
            countdownSeconds != null && t - startMs >= countdownSeconds * 1000L -> finish()
            countdownSeconds == null && lastRep != null && t - lastRep >= idleEndSeconds * 1000L -> finish()
        }
    }
    if (!hasSensor) Text("This phone has no motion sensor: use Tap mode.", color = EsfColors.Loss)
    Text(
        when {
            countdownSeconds != null -> "${formatClock(countdownSeconds - (t - startMs) / 1000)} left"
            lastRep == null -> "waiting for your first rep"
            else -> "ends in ${(idleEndSeconds - (t - lastRep) / 1000).coerceAtLeast(0)} s without a rep"
        },
        color = EsfColors.TextMuted,
    )
    Text("$reps${cap?.let { " / $it" } ?: ""}", fontSize = 72.sp, fontWeight = FontWeight.Black, color = EsfColors.Accent)
    Text("reps measured by motion", color = EsfColors.TextMuted)
    Canvas(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF15151F))) {
        val pts = trace.toList()
        if (pts.size > 1) {
            val mid = size.height / 2
            for (i in 1 until pts.size) {
                val x0 = (i - 1) * size.width / 120; val x1 = i * size.width / 120
                drawLine(EsfColors.Accent, Offset(x0, mid - pts[i - 1].coerceIn(-4f, 4f) * mid / 4), Offset(x1, mid - pts[i].coerceIn(-4f, 4f) * mid / 4), 3f)
            }
        }
    }
    det.averageSmoothness?.let { Text("Smoothness $it / 100", fontWeight = FontWeight.Bold) }
    events.lastOrNull()?.fault?.let { Text("No rep: $it", color = EsfColors.Loss) }
    Spacer(Modifier.height(8.dp))
    StopRow({ finish() }, { finish(pain = true) })
}

// ---------------------------------------------------------------- Hold

@Composable
private fun HoldTiltPanel(
    key: String, cap: Int?, phase: LivePhase, logger: SensorLogger?, onCalibrated: () -> Unit, onDone: (LiveResult) -> Unit,
) {
    val mon = remember(key) { HoldTiltMonitor() }
    var tick by remember { mutableIntStateOf(0) }
    var finished by remember(key) { mutableStateOf(false) }
    var calibStart by remember(key) { mutableLongStateOf(sensorNow()) }
    val hasGravity = rememberSensor(
        Sensor.TYPE_GRAVITY, true,
        simulate = SensorSimulator.scriptFor(SensorMode.HOLD_TILT)?.let { sc -> { t -> com.esf.calisthenics.core.domain.challenge.SimulatedSignals.gravity(sc, t) } },
    ) { v, at, _ -> onGravity(mon, phase, v, at, logger); tick++ }
    // Phones without a gravity sensor: the accelerometer is close enough for a still hold.
    rememberSensor(Sensor.TYPE_ACCELEROMETER, !hasGravity) { v, at, _ -> onGravity(mon, phase, v, at, logger); tick++ }
    if (phase == LivePhase.CALIBRATING) {
        Calibrating("Phone flat on your thigh or torso. Get into the exact hold position now.", calibStart) { mon.finishCalibration(); onCalibrated() }
        return
    }
    fun finish(pain: Boolean = false, capHit: Boolean = false) {
        if (finished) return
        finished = true
        logger?.save("hold")
        onDone(LiveResult((mon.heldMs / 1000).toDouble(), SensorMode.HOLD_TILT, pain, capHit, mon.stopped))
    }
    val secs = mon.heldMs / 1000
    LaunchedEffect(tick / 10) {
        when {
            cap != null && secs >= cap -> finish(capHit = true)
            mon.stopped -> finish()
        }
    }
    Text(formatClock(secs), fontSize = 72.sp, fontWeight = FontWeight.Black, color = if (mon.inside) EsfColors.Accent else EsfColors.Loss)
    Text(
        if (mon.inside) "In position · clock running" else "Out of position (${mon.angle.toInt()}°) · clock paused",
        color = if (mon.inside) EsfColors.TextMuted else EsfColors.Loss, fontWeight = FontWeight.Bold,
    )
    Text("Form breaks ${mon.breaks} / 2", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
    Spacer(Modifier.height(8.dp))
    StopRow({ finish() }, { finish(pain = true) })
}

private fun onGravity(mon: HoldTiltMonitor, phase: LivePhase, v: FloatArray, at: Long, logger: SensorLogger?) {
    logger?.sample("gravity", at, v)
    if (phase == LivePhase.CALIBRATING) mon.calibrate(v[0].toDouble(), v[1].toDouble(), v[2].toDouble())
    else mon.feed(v[0].toDouble(), v[1].toDouble(), v[2].toDouble(), at)
}

@Composable
private fun BigButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(200.dp).clip(CircleShape).background(color).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = EsfColors.OnAccent, fontSize = 30.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, lineHeight = 34.sp)
    }
}
