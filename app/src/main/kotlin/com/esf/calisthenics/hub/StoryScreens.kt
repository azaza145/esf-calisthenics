package com.esf.calisthenics.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.domain.story.CaseFiles
import com.esf.calisthenics.core.domain.story.DailyQuest
import com.esf.calisthenics.core.domain.story.PowerStats
import com.esf.calisthenics.core.domain.story.QuestKind
import com.esf.calisthenics.core.domain.story.QuestMove
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import kotlinx.coroutines.launch

/** Home shortcut: today's quest progress and this week's case. */
@Composable
fun StoryHomeCard(c: AppContainer, onQuest: () -> Unit, onCase: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    StoryHomeContent(athlete, growthOf(c), c.clock.nowMillis() / DAY_MS, onQuest, onCase)
}

@Composable
fun DailyQuestScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val scope = rememberCoroutineScope()
    DailyQuestContent(athlete, growthOf(c), c.clock.nowMillis() / DAY_MS, onBack) { move, n -> scope.launch { c.story.logQuest(move, n) } }
}

@Composable
fun CaseScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val scope = rememberCoroutineScope()
    CaseContent(athlete, growthOf(c), c.clock.nowMillis() / DAY_MS, onBack) { id -> scope.launch { c.story.accuse(id) } }
}

@Composable
internal fun StoryHomeContent(a: Athlete, g: GrowthState, today: Long, onQuest: () -> Unit, onCase: () -> Unit) {
    val q = DailyQuest.today(a, g, today)
    val week = Weekly.weekIndex(today)
    val case = CaseFiles.forWeek(week)
    Column(Modifier.padding(top = 12.dp)) {
        EsfCard(Modifier.fillMaxWidth().clickable(onClick = onQuest)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(DailyQuest.kind(g, today).title, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                Text(
                    if (q.cleared) "Cleared ✓" else "${(DailyQuest.fraction(q) * 100).toInt()}%",
                    color = if (q.cleared) EsfColors.Win else EsfColors.Cyan, fontWeight = FontWeight.Bold,
                )
            }
            Text(QuestMove.entries.joinToString(" · ") { "${q.targets[it.name]}${if (it.unit == "s") " s" else ""} ${it.displayName.lowercase()}" }, color = EsfColors.TextMuted, fontSize = 13.sp)
            ProgressBar(DailyQuest.fraction(q), Modifier.padding(top = 8.dp), height = 8.dp)
        }
        Spacer(Modifier.height(10.dp))
        EsfCard(Modifier.fillMaxWidth().clickable(onClick = onCase)) {
            val solved = CaseFiles.progress(g, week).solved
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(case.title, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                Text(
                    if (solved) "Solved ✓" else "${CaseFiles.cluesFound(a, g, week)}/${CaseFiles.CLUES} clues",
                    color = if (solved) EsfColors.Win else EsfColors.Gold, fontWeight = FontWeight.Bold,
                )
            }
            Text("This week's case. Each training day finds a clue.", color = EsfColors.TextMuted, fontSize = 13.sp)
        }
    }
}

@Composable
internal fun DailyQuestContent(a: Athlete, g: GrowthState, today: Long, onBack: () -> Unit, onLog: (QuestMove, Int) -> Unit) {
    val q = DailyQuest.today(a, g, today)
    val kind = DailyQuest.kind(g, today)
    val streak = DailyQuest.liveStreak(g, today)
    Screen(kind.title, if (streak > 0) "$streak-day quest streak" else "Start a quest streak", onBack) {
        Text(
            when (kind) {
                QuestKind.NORMAL -> "Sized from your own tests. Split it into as many sets as you like, any time today."
                QuestKind.RECOVERY -> "Sunday is half size, so your body can catch up."
                QuestKind.COMEBACK -> "You missed a day, so today is half size. Clear it and your streak continues."
            },
            color = EsfColors.TextMuted,
        )
        Spacer(Modifier.height(12.dp))
        if (q.cleared) {
            EsfCard(Modifier.fillMaxWidth()) {
                Text("Quest cleared", color = EsfColors.Win, fontWeight = FontWeight.Black, fontSize = 20.sp)
                Text("+${DailyQuest.XP} XP · +${DailyQuest.GEMS} gems. A new quest arrives tomorrow.", color = EsfColors.TextMuted)
            }
            Spacer(Modifier.height(10.dp))
        }
        QuestMove.entries.forEach { m ->
            val target = q.targets.getValue(m.name)
            val done = q.done[m.name] ?: 0
            EsfCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.displayName, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("$done / $target ${m.unit}", fontWeight = FontWeight.Bold, color = if (done >= target) EsfColors.Win else EsfColors.OnBackground)
                }
                ProgressBar(done.toFloat() / target, Modifier.padding(vertical = 8.dp), height = 8.dp)
                if (!q.cleared) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onLog(m, -m.step) }, enabled = done > 0) { Text("−${m.step}") }
                    OutlinedButton(onClick = { onLog(m, m.step) }, enabled = done < target, modifier = Modifier.weight(1f)) { Text("+${m.step}") }
                    Button(onClick = { onLog(m, m.step * 2) }, enabled = done < target, modifier = Modifier.weight(1f)) { Text("+${m.step * 2}") }
                }
            }
        }
        Text(
            "You log these sets yourself, so the quest gives XP and gems but never changes your Elo. Stop if something hurts.",
            fontSize = 12.sp, color = EsfColors.TextMuted,
        )
        SectionHeader("Your status")
        EsfCard(Modifier.fillMaxWidth()) {
            PowerStats.of(a, g, today).forEach { s ->
                Row(Modifier.padding(top = 6.dp)) {
                    Text(s.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${s.value}", fontWeight = FontWeight.Black, color = EsfColors.Cyan)
                }
                ProgressBar(s.value / 100f, Modifier.padding(vertical = 4.dp), height = 6.dp)
                Text(s.why, color = EsfColors.TextMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun CaseContent(a: Athlete, g: GrowthState, today: Long, onBack: () -> Unit, onAccuse: (String) -> Unit) {
    val week = Weekly.weekIndex(today)
    val case = CaseFiles.forWeek(week)
    val p = CaseFiles.progress(g, week)
    val found = if (p.solved) CaseFiles.CLUES else CaseFiles.cluesFound(a, g, week)
    val canAccuse = !p.solved && found >= CaseFiles.CLUES_TO_ACCUSE
    var picked by remember(week, p) { mutableStateOf<String?>(null) }
    Screen(case.title, "Case of the week · ${Weekly.endsInDays(today * DAY_MS)} d left", onBack) {
        Text(case.scene, color = EsfColors.OnBackground)

        if (p.solved) {
            Spacer(Modifier.height(14.dp))
            EsfCard(Modifier.fillMaxWidth()) {
                Text("Case solved · +${p.xp} XP · +${CaseFiles.GEMS} gems", color = EsfColors.Win, fontWeight = FontWeight.Black)
                Reveal("What happened", case.what)
                Reveal("Why", case.why)
                Reveal("In your training", case.fix)
            }
        }

        SectionHeader("Clues · $found of ${CaseFiles.CLUES}")
        case.clues.forEachIndexed { i, clue ->
            val open = i < found
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text("${i + 1}", fontWeight = FontWeight.Black, color = if (open) EsfColors.Gold else EsfColors.TextMuted, modifier = Modifier.width(24.dp))
                Text(if (open) clue else "Hidden. Train on another day this week to find it.", color = if (open) EsfColors.OnBackground else EsfColors.TextMuted)
            }
        }
        if (!p.solved) Text("Clear the daily quest or finish a workout: one clue per training day.", fontSize = 12.sp, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))

        SectionHeader("Suspects")
        case.suspects.forEach { s ->
            val cleared = s.id in p.wrong
            val guilty = p.solved && s.id == case.culprit
            val accent = when { guilty -> EsfColors.Win; s.id == picked -> EsfColors.Gold; else -> EsfColors.OnBackground.copy(alpha = 0.12f) }
            Column(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(EsfColors.Surface)
                    .border(if (guilty || s.id == picked) 2.dp else 1.dp, accent, RoundedCornerShape(16.dp))
                    .clickable(enabled = canAccuse && !cleared) { picked = s.id }.padding(14.dp),
            ) {
                Text(
                    s.name + when { guilty -> " · guilty"; cleared -> " · innocent"; else -> "" },
                    fontWeight = FontWeight.Bold, color = if (cleared) EsfColors.TextMuted else EsfColors.OnBackground,
                )
                if (cleared || (p.solved && !guilty)) Text(s.alibi, color = EsfColors.TextMuted, fontSize = 13.sp)
            }
        }
        if (!p.solved) {
            Spacer(Modifier.height(10.dp))
            Button(onClick = { picked?.let(onAccuse) }, enabled = canAccuse && picked != null, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(
                    when {
                        !canAccuse -> "Find ${CaseFiles.CLUES_TO_ACCUSE - found} more clue${if (CaseFiles.CLUES_TO_ACCUSE - found == 1) "" else "s"} to accuse"
                        picked == null -> "Choose a suspect"
                        else -> "Accuse for ${CaseFiles.xpFor(found, p.wrong.size)} XP"
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
            Text("Fewer clues means more XP. A wrong accusation costs 20 XP of the reward.", fontSize = 12.sp, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Reveal(label: String, text: String) {
    Text(label, color = EsfColors.Cyan, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
    Text(text)
}
