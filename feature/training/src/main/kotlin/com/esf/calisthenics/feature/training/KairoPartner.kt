package com.esf.calisthenics.feature.training

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.avatar3d.KairoStage
import com.esf.calisthenics.core.avatar3d.Portrait
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.companion.KairoCoach
import com.esf.calisthenics.core.domain.companion.KairoDay
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.CircuitItem

/** One short line of his, next to his face. */
@Composable
fun KairoSays(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(EsfColors.SurfaceHigh).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Portrait(Modifier.size(40.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 20.sp, color = EsfColors.OnBackground)
    }
}

/**
 * The athlete's break is his turn: one set of what they just did, as many as they did, over before the break is.
 * [logged]: their numbers of the round, exercise by exercise. [seconds]: how long the break still is.
 */
@Composable
internal fun KairoTurn(items: List<CircuitItem>, logged: List<Int>, round: Int, seconds: Int, /** What he has to say about a set the camera filmed. */ saw: String? = null) {
    // The exercise he does stays the same for the whole break. In a circuit he takes another one after each round.
    val at = remember(round) { (round - 1).mod(items.size) }
    val item = items[at]
    val did = logged.getOrNull(at)
    val set = remember(round, item.exercise.id) {
        MoveGuides.of(item.exercise.id)?.let { KairoCoach.hisSet(item.exercise, item.target, did, it.loopMillis, seconds) }
    }
    EsfCard(Modifier.fillMaxWidth()) {
        KairoSays(saw ?: KairoCoach.after(round, item.exercise, item.target, did ?: 0))
        if (set != null) {
            Text(
                "HIS SET · ${set.amount} ${item.exercise.unit.short} · ${item.exercise.name}", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
            )
            KairoStage(set, remember { KairoDay.light(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) }, Modifier.fillMaxWidth().height(DEMO_HEIGHT).clip(RoundedCornerShape(20.dp)), breakMillis = null)
        }
    }
}
