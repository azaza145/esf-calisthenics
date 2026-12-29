package com.esf.calisthenics.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.challenge.FlowProgress
import com.esf.calisthenics.core.designsystem.challenge.SetFormCard
import com.esf.calisthenics.core.domain.challenge.FlowHistory
import com.esf.calisthenics.core.domain.growth.Entitlements
import com.esf.calisthenics.core.domain.growth.ProFeature

/**
 * What the Free Flow trainings add up to: each exercise over time, and the form of the last sets. Part of ESF Pro once it is
 * sold, open to everyone until then. The sets are kept in both cases, so nothing is lost before the athlete decides.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowHistoryScreen(c: AppContainer, onPro: () -> Unit, onBack: () -> Unit) {
    val g = growthOf(c)
    val now = c.clock.nowMillis()
    val moves = FlowHistory.moves(g)
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    Screen("History and form", "Free Flow", onBack) {
        if (moves.isEmpty()) return@Screen Text("Nothing here yet. Save a Free Flow training, then you see how each exercise goes on and how good your reps were.", color = EsfColors.TextMuted)
        if (c.money.selling && !Entitlements.has(g, ProFeature.ANALYTICS, now)) {
            EsfCard(Modifier.fillMaxWidth()) {
                Text(if (g.flow.size == 1) "Your set is kept on this phone." else "Your ${g.flow.size} sets are kept on this phone.", fontWeight = FontWeight.Bold)
                Text("ESF Pro shows how each exercise goes on from training to training, how far every rep went, your pace, and what to work on. Counting stays free.", modifier = Modifier.padding(top = 6.dp))
            }
            Button(onClick = onPro, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) { Text("See ESF Pro", fontWeight = FontWeight.Bold) }
            return@Screen
        }
        val move = moves.firstOrNull { it.name == picked } ?: moves.first()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            moves.forEach { m -> FilterChip(m == move, { picked = m.name }, label = { Text(m.title) }) }
        }
        val days = FlowHistory.days(g, move)
        FlowProgress(move, days, FlowHistory.months(g, move, now))
        SectionHeader("Form in the last training")
        val joints = unlocked(c, g, ProFeature.BIOMECHANICS)
        val height = athleteOf(c)?.body?.heightCm
        days.last().sets.forEachIndexed { i, s -> SetFormCard("Set ${i + 1}", move, s, joints, height) }
        athleteOf(c)?.let { PrintGallery(it, move, FlowHistory.prints(g, move)) }
        if (!joints) TextButton(onClick = onPro) { Text("★ ESF Ultra also reads your joints, left and right", color = EsfColors.Cyan) }
        Text(
            "Every rep starts at 10 and only loses points for something the camera saw: too short, bent arms, hips out of line, swinging, dropping, one side ahead. What it can't see costs nothing. It is a help for training, not an official judge. Every rep is compared with the others of its set. Two trainings can't be compared this way, because the phone never stands in the same place. The camera can be wrong: it sees points of your body, not muscles.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 8.dp),
        )
    }
}
