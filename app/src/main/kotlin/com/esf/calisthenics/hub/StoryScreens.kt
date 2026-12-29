package com.esf.calisthenics.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.BossPicture
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.avatar.driveColor
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.domain.story.BossRecord
import com.esf.calisthenics.core.domain.story.CaseFiles
import com.esf.calisthenics.core.domain.story.DailyQuest
import com.esf.calisthenics.core.domain.story.Gates
import com.esf.calisthenics.core.domain.story.PersonalCase
import com.esf.calisthenics.core.domain.story.PersonalCases
import com.esf.calisthenics.core.domain.story.Personalities
import com.esf.calisthenics.core.domain.story.Personality
import com.esf.calisthenics.core.domain.story.TrainingDrive
import com.esf.calisthenics.core.domain.story.PowerStats
import com.esf.calisthenics.core.domain.story.QuestKind
import com.esf.calisthenics.core.domain.story.QuestMove
import com.esf.calisthenics.core.domain.story.ShadowGrade
import com.esf.calisthenics.core.domain.story.ShadowSquad
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier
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
                Text(DailyQuest.kind(a, g, today).title, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                Text(
                    if (q.cleared) "Cleared ✓" else "${(DailyQuest.fraction(q) * 100).toInt()}%",
                    color = if (q.cleared) EsfColors.Win else EsfColors.Cyan, fontWeight = FontWeight.Bold,
                )
            }
            Text(QuestMove.entries.joinToString(" · ") { "${q.targets[it.name]}${if (it.unit == "s") " s" else ""} ${DailyQuest.title(a, it).lowercase()}" }, color = EsfColors.TextMuted, fontSize = 13.sp)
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
    val kind = DailyQuest.kind(a, g, today)
    val streak = DailyQuest.liveStreak(a, g, today)
    Screen(kind.title, if (streak > 0) "$streak-day quest streak" else "Start a quest streak", onBack) {
        Text(
            when (kind) {
                QuestKind.NORMAL -> "Sized from your own tests. Split it into as many sets as you like, any time today."
                QuestKind.RECOVERY ->
                    if (TrainingDays.days(a).size in 1..6) "It's a rest day: the quest is half size, and leaving it out costs nothing." else "Sunday is half size, so your body can catch up."
                QuestKind.COMEBACK -> "You missed a day, so today is half size. Clear it and your streak continues."
                QuestKind.EASY ->
                    if (Pauses.current(a) != null) "You're on a pause: nothing to do, and your streak is safe. If you feel up to it, today is half size."
                    else "Welcome back. The first quest after your pause is half size, so you start gently."
            },
            color = EsfColors.TextMuted,
        )
        JointCare.words(a)?.let { Text("Going easy on your $it, so some moves are different.", Modifier.padding(top = 6.dp), color = EsfColors.Win, fontSize = 13.sp) }
        Spacer(Modifier.height(12.dp))
        if (q.cleared) {
            EsfCard(Modifier.fillMaxWidth()) {
                Text("Quest cleared", color = EsfColors.Win, fontWeight = FontWeight.Black, fontSize = 20.sp)
                Text("+${DailyQuest.XP} XP · +${DailyQuest.gems(a)} gems. A new quest arrives tomorrow.", color = EsfColors.TextMuted)
            }
            Spacer(Modifier.height(10.dp))
        }
        QuestMove.entries.forEach { m ->
            val target = q.targets.getValue(m.name)
            val done = q.done[m.name] ?: 0
            EsfCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(DailyQuest.title(a, m), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("$done / $target ${m.unit}", fontWeight = FontWeight.Bold, color = if (done >= target) EsfColors.Win else EsfColors.OnBackground)
                }
                ProgressBar(done.toFloat() / target, Modifier.padding(vertical = 8.dp), height = 8.dp)
                if (!q.cleared) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onLog(m, -m.step) }, enabled = done > 0, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("−${m.step}") }
                    OutlinedButton(onClick = { onLog(m, m.step) }, enabled = done < target, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) { Text("+${m.step}") }
                    Button(onClick = { onLog(m, m.step * 2) }, enabled = done < target, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) { Text("+${m.step * 2}") }
                }
            }
        }
        Text(
            "You log these sets yourself, so the quest gives XP and gems but never changes your Elo. Stop if something hurts.",
            fontSize = 12.sp, color = EsfColors.TextMuted,
        )
        PersonalityCard(Personalities.of(a, g, today))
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

/** What the last four weeks say about how this athlete trains, with the days and numbers behind it. */
@Composable
internal fun PersonalityCard(p: Personality) {
    val color = driveColor(p.drive)
    SectionHeader("Your training personality")
    EsfCard(Modifier.fillMaxWidth()) {
        Text(p.drive.title, color = color, fontWeight = FontWeight.Black, fontSize = 22.sp, lineHeight = 26.sp)
        p.before?.let { Text("${it.title} a week ago", color = EsfColors.TextMuted, fontSize = 12.sp) }
        if (p.drive != TrainingDrive.READING) Text(p.drive.line)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            p.days.chunked(7).forEach { week ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    week.forEach { on ->
                        Box(
                            Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(3.dp))
                                .background(if (on) color else EsfColors.OnBackground.copy(alpha = 0.12f)),
                        )
                    }
                }
            }
        }
        p.facts.forEach { Text(it, color = EsfColors.TextMuted, fontSize = 12.sp) }
        Text(p.next, color = EsfColors.Accent, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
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
                Text(if (open) clue else "Train another day to find this.", color = if (open) EsfColors.OnBackground else EsfColors.TextMuted)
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
            Button(onClick = { picked?.let(onAccuse) }, enabled = canAccuse && picked != null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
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

// --- gates, shadow squad and the athlete's own case -------------------------------------------

/** The Hub's adventure section. */
@Composable
internal fun StoryTiles(a: Athlete, g: GrowthState, today: Long, go: (String) -> Unit) {
    val week = Weekly.weekIndex(today)
    val squad = remember(a) { ShadowSquad.of(a) }
    val mine = remember(a) { PersonalCases.investigate(a) }
    SectionHeader("Adventure")
    HubTile(
        DailyQuest.kind(a, g, today).title,
        if (DailyQuest.today(a, g, today).cleared) "Cleared today ✓ · see your status" else "Four moves sized for you · +${DailyQuest.XP} XP",
        EsfColors.Cyan,
    ) { go(HubRoutes.QUEST) }
    val gate = remember(a, week) { Gates.gate(a, a.tier, week) }
    HubTile(
        "Gates: ${gate.place}",
        when {
            Gates.canClaim(a, g, gate.id) -> "Cleared ✓ · collect ${Gates.gems(a.tier)} gems"
            Gates.bestClear(a, gate.id) != null -> "Cleared ✓ · new gates next week"
            else -> "Two stages, then ${gate.boss}"
        },
        EsfColors.Loss,
    ) { go(HubRoutes.GATES) }
    HubTile(
        "Shadow squad · ${squad.size}",
        squad.firstOrNull()?.let { "Led by your ${it.name} ${it.grade.displayName.lowercase()}" } ?: "Beat your old best and your past self joins you",
        EsfColors.Sakura,
    ) { go(HubRoutes.SQUAD) }
    HubTile(
        "Case of the week: ${CaseFiles.forWeek(week).title}",
        if (CaseFiles.progress(g, week).solved) "Solved ✓ · read what happened and why"
        else "${CaseFiles.cluesFound(a, g, week)} of ${CaseFiles.CLUES} clues found · train to find more",
        EsfColors.Gold,
    ) { go(HubRoutes.CASE) }
    HubTile(
        "Your own case",
        when (mine) {
            is PersonalCase.Open -> "Your ${mine.exercise} has stopped improving. See why."
            is PersonalCase.AllClear -> "Nothing is stuck. Every move is still improving."
            is PersonalCase.NeedsMoreData -> "The detective needs more of your workouts"
        },
        EsfColors.Win,
    ) { go(HubRoutes.MY_CASE) }
}

@Composable
fun GatesScreen(c: AppContainer, onBack: () -> Unit, onEnter: (Circuit) -> Unit) {
    val athlete = athleteOf(c) ?: return
    val scope = rememberCoroutineScope()
    GatesContent(athlete, growthOf(c), c.generateCircuit.selectableTiers(athlete), c.clock.nowMillis() / DAY_MS, onBack, onEnter) { id -> scope.launch { c.story.claimGate(id) } }
}

@Composable
fun SquadScreen(c: AppContainer, onBack: () -> Unit) {
    SquadContent(athleteOf(c) ?: return, onBack)
}

@Composable
fun MyCaseScreen(c: AppContainer, onBack: () -> Unit) {
    MyCaseContent(athleteOf(c) ?: return, onBack)
}

@Composable
internal fun GatesContent(a: Athlete, g: GrowthState, tiers: List<Tier>, today: Long, onBack: () -> Unit, onEnter: (Circuit) -> Unit, onClaim: (String) -> Unit) {
    val week = Weekly.weekIndex(today)
    val gates = remember(a, week, tiers) { tiers.map { Gates.gate(a, it, week) } }
    val records = remember(a, week) { Gates.records(a, week) }
    Screen(gates.first().place, "Gates · close in ${Weekly.endsInDays(today * DAY_MS)} d", onBack) {
        BossPicture(records.first().boss, Modifier.fillMaxWidth().height(shareOfHeight(0.42f, 180.dp, 420.dp)).clip(RoundedCornerShape(20.dp)))
        Text(records.first().boss.title, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 10.dp))
        Text(records.first().boss.line, fontStyle = FontStyle.Italic, color = EsfColors.TextMuted, modifier = Modifier.padding(bottom = 10.dp))
        Text("Fight through two stages, then beat ${gates.first().boss}. Hit every target within ${Gates.TIME_LIMIT_SECONDS / 60} minutes to clear the gate.", color = EsfColors.TextMuted)
        Spacer(Modifier.height(12.dp))
        gates.forEach { gate ->
            val best = Gates.bestClear(a, gate.id)
            EsfCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(gate.rank, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Black, color = EsfColors.tier(gate.tier), modifier = Modifier.width(48.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${gate.rank}-rank gate" + if (gate.tier == a.tier) " · your level" else "", fontWeight = FontWeight.Bold)
                        Text("${gate.tier.displayName} · about ${gate.circuit.estimatedMinutes} min · ${Gates.gems(gate.tier)} gems", color = EsfColors.TextMuted, fontSize = 13.sp)
                    }
                }
                gate.circuit.blocks.forEach { b ->
                    Text(b.name, fontWeight = FontWeight.Bold, color = if (b === gate.circuit.blocks.last()) EsfColors.Loss else EsfColors.OnBackground, modifier = Modifier.padding(top = 10.dp))
                    Text("${b.rounds} rounds: " + b.items.joinToString(", ") { "${it.target} ${if (it.exercise.unit == MeasureUnit.SECONDS) "s " else ""}${it.exercise.name.lowercase()}" }, color = EsfColors.TextMuted, fontSize = 13.sp)
                }
                Spacer(Modifier.height(12.dp))
                if (best != null) Text("Cleared in ${formatClock(best.elapsedSeconds.toLong())}", color = EsfColors.Win, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                if (Gates.canClaim(a, g, gate.id)) {
                    Button(onClick = { onClaim(gate.id) }, Modifier.fillMaxWidth()) { Text("Collect ${Gates.gems(gate.tier)} gems", fontWeight = FontWeight.Bold) }
                } else if (gate.tier == a.tier && best == null) {
                    Button(onClick = { onEnter(gate.circuit) }, Modifier.fillMaxWidth()) { Text("Enter the gate", fontWeight = FontWeight.Bold) }
                } else {
                    OutlinedButton(onClick = { onEnter(gate.circuit) }, Modifier.fillMaxWidth()) { Text(if (best != null) "Try for a faster time" else "Enter the gate") }
                }
            }
        }
        Text("Gems are paid once per gate each week. Gates give XP but never change your Elo.", fontSize = 12.sp, color = EsfColors.TextMuted)
        SectionHeader("The four opponents")
        records.forEach { OpponentRow(it) }
    }
}

/** One opponent and what the athlete did against it. In the dark until its first gate is cleared or its week has come. */
@Composable
private fun OpponentRow(r: BossRecord) {
    val here = r.weeksAway == 0
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        BossPicture(r.boss, Modifier.size(84.dp).clip(RoundedCornerShape(16.dp)), met = here || r.wins > 0)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(r.boss.title, fontWeight = FontWeight.Bold)
            Text(if (here) "Here this week" else "${r.boss.place} opens in ${r.weeksAway} week${if (r.weeksAway == 1) "" else "s"}", color = EsfColors.TextMuted, fontSize = 13.sp)
            Text(
                if (r.wins == 0) "Not beaten yet" else "Beaten ${r.wins}× · best ${r.bestRank}-rank · fastest ${formatClock((r.fastestSeconds ?: 0).toLong())}",
                color = if (r.wins == 0) EsfColors.TextMuted else EsfColors.Win, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            )
        }
    }
}

@Composable
internal fun SquadContent(a: Athlete, onBack: () -> Unit) {
    val squad = remember(a) { ShadowSquad.of(a) }
    val waiting = remember(a) { ShadowSquad.waiting(a) }
    fun amount(n: Int, u: MeasureUnit) = "$n ${u.short}"
    Screen("Shadow squad", if (squad.isEmpty()) "No shadows yet" else "${squad.size} past sel${if (squad.size == 1) "f" else "ves"} beaten", onBack) {
        Text("Beat your best round on any exercise in a workout, and the athlete you used to be joins you. Beat it again to promote that shadow.", color = EsfColors.TextMuted)
        Spacer(Modifier.height(12.dp))
        squad.forEach { s ->
            EsfCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(s.grade.displayName, fontWeight = FontWeight.Bold, color = if (s.grade == ShadowGrade.COMMANDER) EsfColors.Gold else EsfColors.Sakura)
                }
                Text("Beaten at ${amount(s.beaten, s.unit)} · ${s.wins} win${if (s.wins == 1) "" else "s"}", color = EsfColors.TextMuted, fontSize = 13.sp)
                Text("Next to beat: ${amount(s.best, s.unit)}", color = EsfColors.Cyan, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        if (squad.isEmpty() && waiting.isEmpty()) {
            EsfCard(Modifier.fillMaxWidth()) {
                Text("Your ${if (a.workouts.isEmpty()) "first" else "next"} workout sets the bests to beat.", fontWeight = FontWeight.Bold)
                Text("Finish one in the Train tab, then come back stronger.", color = EsfColors.TextMuted)
            }
        }
        if (waiting.isNotEmpty()) {
            SectionHeader("Still standing")
            waiting.take(12).forEach { w ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(w.name, modifier = Modifier.weight(1f))
                    Text("beat ${amount(w.best, w.unit)}", color = EsfColors.TextMuted)
                }
            }
        }
    }
}

@Composable
internal fun MyCaseContent(a: Athlete, onBack: () -> Unit) {
    when (val case = remember(a) { PersonalCases.investigate(a) }) {
        is PersonalCase.NeedsMoreData -> Screen("Your own case", "The detective is watching", onBack) {
            Text("The detective reads your workout log to find out why an exercise stops improving. There isn't enough to read yet.", color = EsfColors.TextMuted)
            Spacer(Modifier.height(12.dp))
            EsfCard(Modifier.fillMaxWidth()) {
                Text("${case.sessionsLeft} more session${if (case.sessionsLeft == 1) "" else "s"} with the same exercise", fontWeight = FontWeight.Bold)
                Text("Repeat a circuit you like, and the case opens by itself.", color = EsfColors.TextMuted)
            }
        }
        is PersonalCase.AllClear -> Screen("Your own case", "Nothing to solve", onBack) {
            EsfCard(Modifier.fillMaxWidth()) {
                Text("You're still improving", color = EsfColors.Win, fontWeight = FontWeight.Black, fontSize = 20.sp)
                Text("The detective checked ${case.exercises} exercise${if (case.exercises == 1) "" else "s"} and found a recent new best on each one.", color = EsfColors.TextMuted)
            }
        }
        is PersonalCase.Open -> Screen("The Stuck ${case.exercise}", "Your own case", onBack) {
            Text("Your best is ${case.best} ${case.unit.short}, and the last ${case.stuckSessions} sessions didn't beat it. The detective checked your log.", color = EsfColors.OnBackground)
            Spacer(Modifier.height(14.dp))
            EsfCard(Modifier.fillMaxWidth()) {
                Text(if (case.what != null) "Most likely cause" else "No cause found in your log", color = EsfColors.Gold, fontWeight = FontWeight.Black)
                case.what?.let { Reveal("What happened", it) }
                Reveal("Why", case.why)
                Reveal("In your training", case.fix)
            }
            SectionHeader("Evidence from your log")
            case.leads.forEach { l ->
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(EsfColors.Surface)
                        .border(if (l.guilty) 2.dp else 1.dp, if (l.guilty) EsfColors.Gold else EsfColors.OnBackground.copy(alpha = 0.12f), RoundedCornerShape(16.dp)).padding(14.dp),
                ) {
                    Text(l.name + if (l.guilty) " · most likely" else "", fontWeight = FontWeight.Bold)
                    Text(l.evidence, color = EsfColors.TextMuted, fontSize = 13.sp)
                }
            }
            Text("This reads only what you logged. For pain or an injury, see a professional.", fontSize = 12.sp, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
