package com.esf.calisthenics.hub

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.BuildConfig
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.growth.LevelRoad
import com.esf.calisthenics.core.domain.xp.XpEngine
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import kotlinx.coroutines.launch

@Composable
fun LevelScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val scope = rememberCoroutineScope()
    LevelContent(athlete, growthOf(c), onBack) { scope.launch { c.growth.update { LevelRoad.claimAll(athlete, it) } } }
}

/** What each stage of levels asks and gives, and the rewards of every level. */
@Composable
internal fun LevelContent(a: Athlete, g: GrowthState, onBack: () -> Unit, onClaim: () -> Unit) {
    val p = XpEngine.progress(a.totalXp)
    val stage = LevelRoad.stage(p.level)
    val ready = LevelRoad.ready(a, g)
    Screen("Level ${p.level}", stage.name, onBack) {
        ProgressBar(p.fraction, height = 10.dp)
        Text("${p.xpIntoLevel} / ${p.xpForNextLevel} XP to level ${p.level + 1}. Every level asks for 40 XP more than the one before.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        if (ready.isNotEmpty()) Button(onClick = onClaim, Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text("Collect ${ready.size} level reward${if (ready.size == 1) "" else "s"}: ${ready.sumOf { it.gems }} gems")
        }
        SectionHeader("Stages")
        LevelRoad.stages.forEach { s ->
            val now = s.index == stage.index
            EsfCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row {
                    Text(s.name, Modifier.weight(1f), fontWeight = FontWeight.Black, color = if (now) EsfColors.Accent else EsfColors.OnBackground)
                    Text(if (now) "You are here" else "Level ${s.fromLevel}", color = if (now) EsfColors.Accent else EsfColors.TextMuted, fontSize = 13.sp)
                }
                Text(
                    if (s.index == 0) "Daily quest sized from your tests, for ${s.questGems} gems."
                    else "Harder: daily quest +${s.questLoadPercent}%. More back: ${s.questGems} gems a quest, ${s.discountPercent}% off gem prices" +
                        // Without Pro on sale, camera tests have no weekly limit.
                        (if (BuildConfig.SELLING) ", ${s.freeTests} free camera test${if (s.freeTests == 1) "" else "s"} a week." else "."),
                    color = EsfColors.TextMuted, fontSize = 13.sp,
                )
            }
        }
        SectionHeader("Rewards")
        LevelRoad.rewards.forEach { r ->
            val claimed = LevelRoad.claimed(g, r)
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text("${r.level}", Modifier.width(36.dp), fontWeight = FontWeight.Black, color = if (r.level <= p.level) EsfColors.Accent else EsfColors.TextMuted)
                Text(r.label, Modifier.weight(1f), color = if (r.level <= p.level) EsfColors.OnBackground else EsfColors.TextMuted)
                if (claimed) Text("✓", color = EsfColors.Win) else if (r.level <= p.level) Text("Ready", color = EsfColors.Accent)
            }
        }
        Column(Modifier.padding(top = 10.dp)) {
            Text("Levels come from training only. They never change your scores or your Elo.", color = EsfColors.TextMuted, fontSize = 12.sp)
        }
    }
}
