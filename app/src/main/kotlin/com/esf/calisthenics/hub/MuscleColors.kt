package com.esf.calisthenics.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.body.Anatomy
import com.esf.calisthenics.core.domain.body.MuscleState
import com.esf.calisthenics.core.domain.body.NextMove
import com.esf.calisthenics.core.domain.body.Ready
import com.esf.calisthenics.core.model.Tier

/** What the colours on the body say. */
internal enum class Heat(val title: String) { NATURAL("Natural"), WORK("Last 7 days"), READY("Recovery") }

/** The colours laid over the 3D body. It always stands on a dark ground, so they are the same by day and by night. */
internal object MuscleColors {
    val chosen = Color(0xFFC7FF3D)
    private val quiet = Color(0xFF6B5461)
    private val none = Color(0xFF565C78)
    private val full = Color(0xFFFF9A2E)

    fun of(r: Ready): Color = when (r) {
        Ready.FRESH -> Color(0xFF3FA9F5)
        Ready.RECOVERING -> Color(0xFFFFC94D)
        Ready.TIRED -> Color(0xFFF0476A)
    }

    /** From no work, a cool grey, to a full week, orange. */
    fun work(share: Double): Color = androidx.compose.ui.graphics.lerp(none, full, share.toFloat().coerceIn(0f, 1f))

    fun dot(heat: Heat, s: MuscleState?, tier: Tier): Color? = when {
        s == null || heat == Heat.NATURAL -> null
        heat == Heat.WORK -> work(NextMove.share(s, tier))
        else -> of(s.state)
    }

    fun tints(heat: Heat, muscles: Map<String, MuscleState>, tier: Tier, chosen: String? = null, starred: Collection<String> = emptyList()): Map<String, FloatArray> {
        val out = HashMap<String, FloatArray>()
        // What nobody trains, the face for one, stays grey: red flesh would read as "tired".
        if (heat != Heat.NATURAL) for (m in Anatomy.all) out[m.id] = (dot(heat, muscles[m.id], tier) ?: none).over(if (chosen == null) 0.86f else 0.5f)
        if (chosen != null) {
            if (heat == Heat.NATURAL) Anatomy.all.forEach { out[it.id] = quiet.over(0.5f) }
            out[chosen] = this.chosen.over(0.92f)
        } else if (heat == Heat.NATURAL) starred.forEach { out[it] = this.chosen.over(0.75f) }
        return out
    }

    private fun Color.over(much: Float) = floatArrayOf(red, green, blue, much)

    val stage = Brush.verticalGradient(listOf(Color(0xFF1B1D2A), Color(0xFF262838)))
}

/** The colours in words, for those who can't tell them apart and for everybody else. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeatLegend(heat: Heat, modifier: Modifier = Modifier, color: Color = EsfColors.TextMuted) {
    when (heat) {
        Heat.NATURAL -> Unit
        Heat.WORK -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Text("No work", fontSize = 12.sp, color = color)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.width(72.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Brush.horizontalGradient(listOf(MuscleColors.work(0.0), MuscleColors.work(1.0)))))
            Spacer(Modifier.width(8.dp))
            Text("A full week", fontSize = 12.sp, color = color)
        }
        Heat.READY -> FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Ready.entries.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(MuscleColors.of(r)))
                    Spacer(Modifier.width(5.dp))
                    Text(r.title, fontSize = 12.sp, color = color)
                }
            }
        }
    }
}
