package com.esf.calisthenics.core.designsystem.challenge

import android.content.Context
import android.hardware.Sensor
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.domain.challenge.ChallengeRule
import com.esf.calisthenics.core.domain.challenge.PocketCounter
import com.esf.calisthenics.core.domain.challenge.PocketCue
import com.esf.calisthenics.core.domain.challenge.PocketMove
import com.esf.calisthenics.core.domain.challenge.PocketPhase
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.SimulatedSignals
import kotlinx.coroutines.delay

/**
 * A set counted by the phone in the pocket. All of it happens in [PocketCounter], fed by the sensor itself and not by the
 * page: with the screen off the page is no longer drawn, and the set must go on, be heard and end all the same.
 */
@Composable
internal fun PocketPanel(
    key: String, cap: Int?, countdownSeconds: Int?, rule: ChallengeRule, perCycle: Int, logger: SensorLogger?, idleEndSeconds: Int, onDone: (LiveResult) -> Unit,
) {
    val counter = remember(key) {
        PocketCounter(
            rule.pocket, minRepMs = (rule.minRepSeconds * 1000).toLong(), cap = cap,
            idleEndMs = if (countdownSeconds == null) idleEndSeconds * 1000L else null, clockMs = countdownSeconds?.let { it * 1000L }, perCycle = perCycle,
        )
    }
    val trace = remember(key) { ArrayDeque<Float>() }
    val openedAt = remember(key) { sensorNow() }
    var tick by remember { mutableIntStateOf(0) }
    var t by remember { mutableLongStateOf(sensorNow()) }
    var finished by remember(key) { mutableStateOf(false) }
    val done by rememberUpdatedState(onDone)
    val sound = rememberCountSound()

    fun finish(pain: Boolean = false) {
        if (finished) return
        finished = true
        counter.stop()
        logger?.save("pocket")
        done(LiveResult(counter.reps.toDouble(), SensorMode.POCKET, pain, counter.capReached, counter.formStopped, counter.setEvents, counter.averageSmoothness, trust = counter.trust))
    }
    fun hear(cue: PocketCue?) {
        if (cue == null) return
        sound(cue)
        if (cue == PocketCue.DONE) finish()
    }

    PocketScreen()
    val script = SensorSimulator.scriptFor(SensorMode.POCKET)
    val hasSensor = rememberSensor(
        Sensor.TYPE_ACCELEROMETER, true, simulate = script?.let { s -> { at -> SimulatedSignals.accel(s, at, rule.pocket) } }, ownTime = true,
    ) { v, at, _ ->
        logger?.sample("accel", at, v)
        val before = counter.events.size
        val cue = counter.feed(v[0].toDouble(), v[1].toDouble(), v[2].toDouble(), at)
        for (i in before until counter.events.size) logger?.event(counter.events[i])
        trace.addLast(counter.level.toFloat()); if (trace.size > TRACE) trace.removeFirst()
        tick++
        hear(cue)
    }
    // Dark for a moment: the phone is in the pocket already.
    var nearSince by remember(key) { mutableStateOf<Long?>(null) }
    rememberSensor(Sensor.TYPE_PROXIMITY, script == null && counter.phase == PocketPhase.POCKETING) { v, _, range ->
        nearSince = if (v[0] < minOf(range, 5f)) nearSince ?: sensorNow() else null
    }
    LaunchedEffect(key) {
        while (true) {
            t = sensorNow()
            if (nearSince?.let { t - it > NEAR_MS } == true) counter.pocketed()
            hear(counter.tick(t))
            delay(100)
        }
    }

    tick // redraws the page with every reading
    when {
        !hasSensor -> Text("This phone has no motion sensor: count by taps.", color = EsfColors.Loss, textAlign = TextAlign.Center)
        t - (counter.lastReading ?: openedAt) > SILENT_MS -> Text("The motion sensor is silent. Stop, and count by taps.", color = EsfColors.Loss, textAlign = TextAlign.Center)
    }
    when (counter.phase) {
        PocketPhase.POCKETING -> Waiting("PUT THE PHONE AWAY", "${counter.pocketSecondsLeft(t).coerceAtLeast(1)}", rule.pocketPlace)
        PocketPhase.SETTLING -> Waiting("GET READY", "Hold still", "${rule.pocket.start}. It buzzes when you can go.")
        else -> {
            val last = counter.events.lastOrNull()
            Text(
                when {
                    countdownSeconds != null -> "${formatClock((countdownSeconds - (t - (counter.countingSince ?: t)) / 1000).coerceAtLeast(0))} left"
                    counter.reps == 0 || last == null -> "Go! Waiting for your first rep"
                    else -> "ends in ${(idleEndSeconds - (t - last.atMs) / 1000).coerceAtLeast(0)} s without a rep"
                },
                color = EsfColors.TextMuted, textAlign = TextAlign.Center,
            )
            LineText("${counter.reps}${cap?.let { " / $it" } ?: ""}", fontSize = 72.sp, fontWeight = FontWeight.Black, color = EsfColors.Accent)
            Text(if (rule.pocket == PocketMove.RHYTHM) "Counts by rhythm: the number follows a moment later" else "One beep for each rep", color = EsfColors.TextMuted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Trace(trace.toList())
            counter.averageSmoothness?.let { Text("Smoothness $it / 100", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
            last?.fault?.let { Text("No rep: $it", color = EsfColors.Loss, textAlign = TextAlign.Center) }
        }
    }
    Spacer(Modifier.height(8.dp))
    StopRow({ finish() }, { finish(pain = true) })
}

private const val TRACE = 150
private const val NEAR_MS = 700L
private const val SILENT_MS = 2_000L
private const val LONGEST_SET_MS = 15 * 60_000L

@Composable
private fun Waiting(label: String, big: String, info: String) {
    Spacer(Modifier.height(16.dp))
    Text(label, style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent, textAlign = TextAlign.Center)
    LineText(big, fontSize = 48.sp, fontWeight = FontWeight.Black)
    Text(info, color = EsfColors.TextMuted, textAlign = TextAlign.Center)
}

/** What the phone feels, so that it can be tried in the hand before it goes in the pocket. */
@Composable
private fun Trace(points: List<Float>) {
    Canvas(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF15151F))) {
        val mid = size.height / 2
        val step = size.width / TRACE
        for (i in 1 until points.size) {
            drawLine(EsfColors.Accent, Offset((i - 1) * step, mid - points[i - 1] * mid * 0.9f), Offset(i * step, mid - points[i] * mid * 0.9f), 3f)
        }
    }
}

/**
 * As in a phone call: the screen goes dark in the pocket, so that cloth can't press Stop, and comes back when the phone is taken out.
 * The phone itself stays awake, or the sensor would go to sleep with it.
 */
@Composable
private fun PocketScreen() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        fun hold(level: Int) = runCatching {
            if (!power.isWakeLockLevelSupported(level)) null
            else power.newWakeLock(level, "esf:pocket").apply { setReferenceCounted(false); acquire(LONGEST_SET_MS) }
        }.getOrNull()
        val dark = hold(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)
        val awake = hold(PowerManager.PARTIAL_WAKE_LOCK)
        onDispose {
            runCatching { dark?.takeIf { it.isHeld }?.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY) }
            runCatching { awake?.takeIf { it.isHeld }?.release() }
        }
    }
}

/** A sound and a buzz for each cue, told apart without looking. */
@Composable
fun rememberCountSound(): (PocketCue) -> Unit {
    val context = LocalContext.current
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }.getOrNull() }
    val vibrator = remember { context.getSystemService(Vibrator::class.java) }
    DisposableEffect(Unit) { onDispose { tone?.release() } }
    return remember {
        { cue ->
            val (sound, ms, buzz) = when (cue) {
                PocketCue.READY -> Triple(ToneGenerator.TONE_PROP_ACK, 300, longArrayOf(0, 150, 100, 150))
                PocketCue.REP -> Triple(ToneGenerator.TONE_DTMF_9, 120, longArrayOf(0, 40))
                PocketCue.NO_REP -> Triple(ToneGenerator.TONE_PROP_NACK, 200, longArrayOf(0, 30, 60, 30))
                PocketCue.DONE -> Triple(ToneGenerator.TONE_PROP_PROMPT, 500, longArrayOf(0, 500))
            }
            runCatching { tone?.startTone(sound, ms) }
            runCatching { vibrator?.vibrate(VibrationEffect.createWaveform(buzz, -1)) }
        }
    }
}
