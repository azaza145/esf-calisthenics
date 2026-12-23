package com.esf.calisthenics.core.designsystem.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.domain.training.MoveGuide
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.Exercise

/** The move, performed on a loop. With reduced motion, its main positions stand side by side instead. */
@Composable
fun MoveGuideLoop(guide: MoveGuide, name: String, modifier: Modifier = Modifier) {
    val still = LocalReducedMotion.current || guide.frames.size == 1
    val stage = modifier.clip(RoundedCornerShape(20.dp))
        .background(Brush.verticalGradient(listOf(Color(0xFFE9ECF2), Color(0xFFB9C1CF))))
        .semantics { contentDescription = "How to do $name. ${guide.view}." }
    if (still) {
        Row(stage, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            guide.frames.distinct().take(3).forEach { Figure(it, Modifier.weight(1f)) }
        }
        return
    }
    val time by produceState(0L, guide) {
        val start = withFrameMillis { it }
        while (true) withFrameMillis { value = it - start }
    }
    Box(stage) { Figure(guide.at(time), Modifier.matchParentSize()) }
}

@Composable
private fun Figure(pic: com.esf.calisthenics.core.domain.skills.Pictogram, modifier: Modifier) =
    SkillSilhouette(pic, modifier.height(190.dp).padding(8.dp), color = Color(0xFF15151F), propColor = Color(0xFF7A8499), limbColor = Color(0xFF2B5FD9))

/** Shows how to do each of [exercises]: pick one, watch it, read the three steps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoveGuideCard(title: String, exercises: List<Exercise>, modifier: Modifier = Modifier) {
    if (exercises.isEmpty()) return
    var picked by remember(exercises.map { it.id }) { mutableIntStateOf(0) }
    val x = exercises[picked]
    val guide = remember(x.id) { MoveGuides.of(x.id) }
    EsfCard(modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        if (exercises.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                exercises.forEachIndexed { i, e -> FilterChip(selected = i == picked, onClick = { picked = i }, label = { Text(e.name) }) }
            }
        } else {
            Text(x.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        if (guide == null) {
            Text(x.cue.ifBlank { "No guide for this exercise yet." }, color = EsfColors.TextMuted)
            return@EsfCard
        }
        MoveGuideLoop(guide, x.name, Modifier.fillMaxWidth().height(190.dp))
        Text(guide.view, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
        guide.steps.forEachIndexed { i, step ->
            Row(Modifier.padding(top = 4.dp)) {
                Text("${i + 1}", color = EsfColors.Accent, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(10.dp))
                Text(step, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
