package com.esf.calisthenics.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.MeasureUnit
import kotlinx.coroutines.delay

fun formatClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/** Re-reads [now] every 200 ms while [running]; returns the latest value. */
@Composable
fun rememberTicker(now: () -> Long, running: Boolean = true): Long {
    var t by remember { mutableLongStateOf(now()) }
    LaunchedEffect(running) {
        while (running) {
            t = now()
            delay(200)
        }
    }
    return if (running) t else now()
}

private enum class Phase { READY, RUNNING, DONE }

/**
 * A test done live in the app, so the result is measured, not typed:
 *  - rep tests: big tap-to-count button; auto-ends [idleEndSeconds] after the last rep (Stop ends it any time);
 *  - timed rep tests ([countdownSeconds], e.g. burpees in 3:00): tap-to-count against a countdown;
 *  - holds: start/stop stopwatch.
 * [now] is the app clock (so debug builds can speed timers up).
 */
@Composable
fun LiveTestPanel(
    test: AssessmentTest,
    now: () -> Long,
    onConfirm: (Double) -> Unit,
    modifier: Modifier = Modifier,
    idleEndSeconds: Int = 10,
    countdownSeconds: Int? = if (test == AssessmentTest.BURPEES_3MIN) 180 else null,
    hint: String? = null,
) = LiveCounterPanel(
    key = test.name, isHold = test.unit == MeasureUnit.SECONDS, unitShort = test.unit.short,
    now = now, onConfirm = onConfirm, modifier = modifier, idleEndSeconds = idleEndSeconds,
    countdownSeconds = countdownSeconds, hint = hint,
)

/** Same as [LiveTestPanel] for any movement: hold stopwatch, tap counter, or tap counter against a countdown. */
@Composable
fun LiveCounterPanel(
    key: String,
    isHold: Boolean,
    unitShort: String,
    now: () -> Long,
    onConfirm: (Double) -> Unit,
    modifier: Modifier = Modifier,
    idleEndSeconds: Int = 10,
    countdownSeconds: Int? = null,
    hint: String? = null,
) {
    var phase by remember(key) { mutableStateOf(Phase.READY) }
    var count by remember(key) { mutableIntStateOf(0) }
    var startedAt by remember(key) { mutableLongStateOf(0L) }
    var lastTapAt by remember(key) { mutableLongStateOf(0L) }
    var result by remember(key) { mutableStateOf(0.0) }
    val t = rememberTicker(now, phase == Phase.RUNNING)
    if (phase == Phase.RUNNING) KeepScreenOn()

    fun finish(value: Double) { result = value; phase = Phase.DONE }

    // Auto-end conditions, re-checked on every tick.
    LaunchedEffect(t, phase) {
        if (phase == Phase.RUNNING && !isHold) {
            if (countdownSeconds != null && t - startedAt >= countdownSeconds * 1000L) finish(count.toDouble())
            else if (countdownSeconds == null && count > 0 && t - lastTapAt >= idleEndSeconds * 1000L) finish(count.toDouble())
        }
    }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            Spacer(Modifier.height(12.dp))
        }
        when (phase) {
            Phase.READY -> {
                Text(
                    when {
                        isHold -> "Get in position, press Start, and Stop when you break form."
                        countdownSeconds != null -> "Tap once for every rep. The clock stops you at ${formatClock(countdownSeconds.toLong())}."
                        else -> "Tap once for every rep. The test ends $idleEndSeconds s after your last rep."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = EsfColors.TextMuted,
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { startedAt = now(); lastTapAt = startedAt; count = 0; phase = Phase.RUNNING },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text(if (isHold) "Start hold" else "Start", fontWeight = FontWeight.Bold) }
            }
            Phase.RUNNING -> if (isHold) {
                Text(formatClock((t - startedAt) / 1000), fontSize = 64.sp, fontWeight = FontWeight.Black, color = EsfColors.Accent)
                Text("holding…", color = EsfColors.TextMuted)
                Spacer(Modifier.height(16.dp))
                BigRoundButton("STOP", EsfColors.Loss) { finish(((now() - startedAt) / 1000).toDouble()) }
            } else {
                val sub = if (countdownSeconds != null) "${formatClock(countdownSeconds - (t - startedAt) / 1000)} left"
                else if (count == 0) "waiting for your first rep"
                else "ends in ${(idleEndSeconds - (t - lastTapAt) / 1000).coerceAtLeast(0)} s without a rep"
                Text(sub, color = EsfColors.TextMuted)
                Spacer(Modifier.height(12.dp))
                BigRoundButton("TAP\n$count", EsfColors.Accent) { count++; lastTapAt = now() }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { finish(count.toDouble()) }) { Text("Stop") }
            }
            Phase.DONE -> {
                Text("${result.toInt()} $unitShort", fontSize = 56.sp, fontWeight = FontWeight.Black)
                Text("measured live", color = EsfColors.TextMuted)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { phase = Phase.READY }, Modifier.weight(1f)) { Text("Redo") }
                    Button(onClick = { onConfirm(result) }, Modifier.weight(1f)) { Text("Confirm", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun BigRoundButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(200.dp).clip(CircleShape).background(color).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = EsfColors.OnAccent, fontSize = 36.sp, fontWeight = FontWeight.Black, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 40.sp)
    }
}
