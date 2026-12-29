package com.esf.calisthenics.feature.training

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.challenge.LiveChallengePanel
import com.esf.calisthenics.core.designsystem.challenge.LiveResult
import com.esf.calisthenics.core.designsystem.challenge.SimulatorPanel
import com.esf.calisthenics.core.domain.challenge.CountBy
import com.esf.calisthenics.core.domain.challenge.PoseExercise
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.Tempo
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.usecase.Verification
import com.esf.calisthenics.core.model.CircuitItem
import com.esf.calisthenics.core.model.MeasureUnit

/** The camera counter, which lives with the level test. The app hands it over, so that features don't depend on each other. */
class CameraCounter(
    val ready: Boolean,
    val panel: @Composable (key: String, pose: PoseExercise, perCycle: Int, cap: Int, exercise: com.esf.calisthenics.core.model.Exercise, onDone: (LiveResult) -> Unit, onCancel: () -> Unit) -> Unit,
)

/** One exercise of the current round being counted by the phone. */
data class LiveSet(
    val item: Int,
    val mode: SensorMode,
    /** One leg at a time: the first side's count while the second side is being done. */
    val firstSide: LiveResult? = null,
    /** App-clock time. */
    val openedAt: Long = 0,
)

/** Shown in place of the round while [live] is being counted. The workout's clocks keep running. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LiveSetContent(item: CircuitItem, live: LiveSet, countBy: CountBy, round: Int, camera: CameraCounter, vm: TrainingViewModel) {
    BackHandler { vm.closeLive() }
    val x = item.exercise
    val plan = WorkoutCounting.plan(x)
    val side = if (!plan.perSide) null else if (live.firstSide == null) "LEFT SIDE" else "RIGHT SIDE"
    Text("ROUND $round · COUNT LIVE", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
    Text(x.name, style = MaterialTheme.typography.headlineMedium)
    side?.let { Text(it, fontWeight = FontWeight.Black, color = EsfColors.Accent) }
    live.firstSide?.let { Text("Left side: ${it.value.toInt()}. Now the right side.", color = EsfColors.TextMuted) }
    Spacer(Modifier.height(8.dp))
    Text("Counted by", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        plan.modes.forEach { m ->
            FilterChip(
                selected = m == live.mode, enabled = m != SensorMode.CAMERA || camera.ready,
                onClick = { vm.setLiveMode(m) }, label = { Text(m.title) },
            )
        }
    }
    // Another way for this exercise only, unless the athlete wants it for the rest too.
    CountBy.of(live.mode)?.takeIf { it != countBy }?.let { by ->
        TextButton(onClick = { vm.countBy(by) }) { Text("Use ${by.title.lowercase()} for every exercise", color = EsfColors.Accent) }
    }
    if (plan.pose == null) Text("The camera can't count this movement.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
    EsfCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("Counts when: ${plan.rule.targetPoint}", style = MaterialTheme.typography.bodySmall)
        if (plan.byRhythm(live.mode)) Text("Counted by its rhythm, give or take 1. It counts the reps, it doesn't judge them.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        else if (live.mode != SensorMode.TAP) Text("No rep: ${plan.rule.noCount}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        Text("Ends by itself at ${item.target} ${x.unit.short}${if (plan.perSide) " per side" else ""}.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
    }
    val key = "$round-${live.item}-${x.id}-$side-${live.mode}"
    val pose = plan.pose
    Column(Modifier.fillMaxWidth()) {
        if (live.mode == SensorMode.CAMERA && pose != null) camera.panel(key, pose, plan.perCycle, item.target, x, vm::liveDone, vm::closeLive)
        else LiveChallengePanel(
            key = key, rule = plan.rule, mode = live.mode, tempo = Tempo(), isHold = x.unit == MeasureUnit.SECONDS, unitShort = x.unit.short,
            cap = item.target, countdownSeconds = null, hint = null, logger = null, onDone = vm::liveDone,
            idleEndSeconds = Verification.IDLE_END_SECONDS, perCycle = plan.perCycle, onMode = vm::setLiveMode,
        )
    }
    OutlinedButton(onClick = vm::closeLive, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Back to the round") }
    SimulatorPanel(live.mode, Modifier.padding(top = 12.dp))
}
