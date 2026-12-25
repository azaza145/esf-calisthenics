package com.esf.calisthenics.feature.training

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.challenge.CountBy
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.GearProfile

/** What each kind of workout is, in the fewest words. */
internal val CircuitMode.plain: String
    get() = when (this) {
        CircuitMode.STRENGTH -> "Fewer reps, harder moves"
        CircuitMode.ENDURANCE -> "More reps, short rest"
        CircuitMode.HYBRID -> "A mix of the two"
    }

/** "Change workout" on the first screen: the goal, the equipment and the counting, on one sheet. Every choice is kept at once. */
@Composable
fun WorkoutSheet(
    athlete: Athlete,
    mode: CircuitMode,
    workoutOf: (Athlete, CircuitMode) -> Circuit,
    countBy: CountBy,
    cameraReady: Boolean,
    onMode: (CircuitMode) -> Unit,
    onGear: (GearProfile) -> Unit,
    onCountBy: (CountBy) -> Unit,
    /** The plan in Train: the level and every exercise. */
    onMore: () -> Unit,
    onDone: () -> Unit,
) {
    val workout = remember(athlete, mode) { workoutOf(athlete, mode) }
    val moves = remember(workout) { workout.blocks.flatMap { b -> b.items.map { it.exercise } } }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
        Text("Change workout", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
        SectionHeader("Goal")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircuitMode.entries.forEach { m -> FilterChip(m == mode, { onMode(m) }, label = { Text(m.displayName) }) }
        }
        Text("${mode.plain}. About ${workout.estimatedMinutes} min, ${moves.size} exercises.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        GearCard(athlete, onGear)
        Spacer(Modifier.height(16.dp))
        CountCard(countBy, moves, cameraReady, onCountBy)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Done", fontWeight = FontWeight.Black) }
        TextButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) { Text("Change the level or see the exercises") }
    }
}
