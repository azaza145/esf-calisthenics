package com.esf.calisthenics.core.designsystem.challenge

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.challenge.PoseReplayScript
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.SimScript

/**
 * Debug-only sensor simulator. On an emulator there is no real proximity sensor, pocket motion or
 * camera subject, so a script can stand in for the sensor: its values go into the same listeners
 * and detectors. Results made this way carry [LiveResult.simulated] and are never verified.
 * Only shown in debuggable builds.
 */
object SensorSimulator {
    var script by mutableStateOf<SimScript?>(null)
    var replay by mutableStateOf<PoseReplayScript?>(null)

    fun available(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** The script for [mode], if one is selected for it. */
    fun scriptFor(mode: SensorMode) = script?.takeIf { it.mode == mode }

    fun clear() { script = null; replay = null }
}

val SimColor = Color(0xFFFF8A65)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimulatorPanel(mode: SensorMode, modifier: Modifier = Modifier) {
    if (!SensorSimulator.available(LocalContext.current)) return
    val scripts = SimScript.forMode(mode)
    EsfCard(modifier.fillMaxWidth()) {
        Column {
            Text("DEBUG SIMULATOR (debug builds only)", style = MaterialTheme.typography.labelSmall, color = SimColor, fontWeight = FontWeight.Bold)
            Text(
                "Drives this mode with a scripted signal through the real detectors, for testing on an emulator. " +
                    "Simulated results are flagged and never count as verified.",
                style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
            )
            when {
                mode == SensorMode.CAMERA -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(SensorSimulator.replay == null, { SensorSimulator.replay = null }, label = { Text("Real camera") })
                        PoseReplayScript.entries.forEach { s ->
                            FilterChip(SensorSimulator.replay == s, { SensorSimulator.replay = s }, label = { Text("Replay: ${s.title}") })
                        }
                    }
                    SensorSimulator.replay?.let { Text("Expect: ${it.expect}", style = MaterialTheme.typography.bodySmall, color = SimColor) }
                }
                scripts.isEmpty() -> Text("Nothing to simulate in this mode.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                else -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(SensorSimulator.scriptFor(mode) == null, { SensorSimulator.script = null }, label = { Text("Real sensor") })
                        scripts.forEach { s -> FilterChip(SensorSimulator.script == s, { SensorSimulator.script = s }, label = { Text(s.title) }) }
                    }
                    SensorSimulator.scriptFor(mode)?.let { Text("Expect: ${it.expect}", style = MaterialTheme.typography.bodySmall, color = SimColor) }
                }
            }
        }
    }
}

@Composable
fun SimulatedBanner(text: String) {
    Text("⚙ SIMULATED · $text", color = SimColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
}
