package com.esf.calisthenics.core.designsystem.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.domain.training.MoveGuide

/** The move, performed on a loop, on the same dark ground as the 3D athlete who takes over. With reduced motion, its main positions stand side by side instead. */
@Composable
fun MoveGuideLoop(guide: MoveGuide, name: String, modifier: Modifier = Modifier, /** Where the move is, when somebody else keeps the time. */ clock: (() -> Int)? = null) {
    val still = LocalReducedMotion.current || guide.frames.size == 1
    val stage = modifier.clip(RoundedCornerShape(20.dp))
        .background(Brush.verticalGradient(listOf(Color(0xFF1B1D2A), Color(0xFF262838))))
        .semantics { contentDescription = "How to do $name. ${guide.view}." }
    if (still) {
        Row(stage, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            guide.frames.distinct().take(3).forEach { Figure(it, Modifier.weight(1f)) }
        }
        return
    }
    if (clock != null) {
        Box(stage) { Timed(guide, clock, Modifier.matchParentSize()) }
        return
    }
    val time by produceState(0L, guide) {
        val start = withFrameMillis { it }
        while (true) withFrameMillis { value = it - start }
    }
    Box(stage) { Figure(guide.at(time), Modifier.matchParentSize()) }
}

/** Its own function, so that only the figure is drawn again on every frame. */
@Composable
private fun Timed(guide: MoveGuide, clock: () -> Int, modifier: Modifier) = Figure(guide.at(clock().toLong()), modifier)

@Composable
private fun Figure(pic: com.esf.calisthenics.core.domain.skills.Pictogram, modifier: Modifier) =
    SkillSilhouette(pic, modifier.fillMaxHeight().padding(8.dp), color = Color(0xFFE6E9F2), propColor = Color(0xFF8A94A8), limbColor = Color(0xFF7DA2FF))
