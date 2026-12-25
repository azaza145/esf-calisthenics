package com.esf.calisthenics.feature.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.avatar3d.MoveDemo
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.Exercise

internal val DEMO_HEIGHT: androidx.compose.ui.unit.Dp @Composable get() = com.esf.calisthenics.core.designsystem.shareOfHeight(0.29f, 130.dp, 380.dp)

/** The exercises in their order; tap one to go straight to it. */
@Composable
internal fun MoveChips(names: List<String>, picked: Int, onPick: (Int) -> Unit) {
    val row = rememberLazyListState()
    LaunchedEffect(picked) { row.animateScrollToItem(picked) }
    LazyRow(Modifier.fillMaxWidth(), row, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(names) { i, name -> FilterChip(selected = i == picked, onClick = { onPick(i) }, label = { Text(name) }) }
    }
}

/** Before a block and during a rest: the athlete shows every exercise, one after the other. */
@Composable
internal fun MovesPreview(title: String, exercises: List<Exercise>, athlete: AvatarSpec?) {
    if (exercises.isEmpty()) return
    var picked by remember(exercises.map { it.id }) { mutableIntStateOf(0) }
    val x = exercises[picked]
    EsfCard(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        if (exercises.size > 1) MoveChips(exercises.map { it.name }, picked) { picked = it }
        else Text(x.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        MoveDemo(athlete, x, Modifier.fillMaxWidth().height(DEMO_HEIGHT))
        if (exercises.size > 1) {
            val next = (picked + 1) % exercises.size
            OutlinedButton(onClick = { picked = next }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Next: ${exercises[next].name}", maxLines = 1)
            }
        }
        Steps(x)
    }
}

/** How to do an exercise and how the phone counts it. */
@Composable
internal fun HowToCard(x: Exercise) {
    EsfCard(Modifier.fillMaxWidth()) {
        Text("DO IT LIKE THIS", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        Steps(x)
        val plan = remember(x.id, x.custom) { WorkoutCounting.plan(x) }
        Text("COUNTED BY", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent, modifier = Modifier.padding(top = 14.dp))
        Text(
            if (plan.modes.any { it != SensorMode.TAP }) "Press Count live and choose: ${plan.modes.joinToString { it.title }}."
            else "Press Count live and tap once per clean rep, or set the number yourself.",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp),
        )
        if (plan.perSide) Text("One side at a time. The weaker side counts.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        Text("No rep: ${plan.rule.noCount}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
internal fun Steps(x: Exercise) {
    val guide = remember(x.id) { MoveGuides.of(x.id) }
    if (guide == null) {
        Text(x.cue.ifBlank { "No guide for this exercise yet." }, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))
        return
    }
    guide.steps.forEachIndexed { i, step ->
        Row(Modifier.padding(top = 6.dp)) {
            Text("${i + 1}", color = EsfColors.Accent, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            Text(step, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (x.cue.isNotBlank()) Text("Key point: ${x.cue}", style = MaterialTheme.typography.bodySmall, color = EsfColors.Cyan, modifier = Modifier.padding(top = 8.dp))
}
