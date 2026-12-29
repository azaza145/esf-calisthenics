package com.esf.calisthenics.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.avatar3d.MoveDemo
import com.esf.calisthenics.core.avatar3d.MuscleMap
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.designsystem.isNarrow
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.body.Analysis
import com.esf.calisthenics.core.domain.body.Anatomy
import com.esf.calisthenics.core.domain.body.BestMove
import com.esf.calisthenics.core.domain.body.Duel
import com.esf.calisthenics.core.domain.body.GameReview
import com.esf.calisthenics.core.domain.body.Mark
import com.esf.calisthenics.core.domain.body.MuscleSecrets
import com.esf.calisthenics.core.domain.body.NextMove
import com.esf.calisthenics.core.domain.body.TeamState
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Entitlements
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BodyGoal
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MuscleFocus
import com.esf.calisthenics.core.model.SkillFamily
import com.esf.calisthenics.core.model.Tier
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Most muscles brought forward at once. With more, nothing comes first any more. */
internal const val MOST_CHOSEN = 3

/** True when the athlete can use [f]: it is theirs, or nothing is sold yet. */
internal fun unlocked(c: AppContainer, g: GrowthState, f: ProFeature): Boolean = !c.money.selling || Entitlements.has(g, f, c.clock.nowMillis())

/** Read again when a workout is saved, a choice changes or the hour does: recovery goes on by itself. */
@Composable
internal fun analysisOf(c: AppContainer, a: Athlete, f: MuscleFocus): Analysis? {
    val now = c.clock.nowMillis()
    return produceState<Analysis?>(null, a, f, now / 3_600_000L) { value = withContext(Dispatchers.Default) { NextMove.analyse(a, f, now) } }.value
}

/** On Home, right after the training of the day: how the body stands and the best move from here. */
@Composable
fun NextMoveCard(c: AppContainer, onOpen: () -> Unit) {
    val a = athleteOf(c) ?: return
    val g = growthOf(c)
    val an = analysisOf(c, a, g.focus)
    NextMoveCardContent(a.tier, an, unlocked(c, g, ProFeature.NEXT_MOVE), onOpen)
}

@Composable
internal fun NextMoveCardContent(tier: Tier, an: Analysis?, open: Boolean, onOpen: () -> Unit) {
    EsfCard(Modifier.fillMaxWidth().padding(top = 12.dp).clickable(onClickLabel = "Open Next Move", onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val tints = remember(an, tier) { MuscleColors.tints(Heat.WORK, an?.muscles.orEmpty(), tier) }
            Row(Modifier.clip(RoundedCornerShape(14.dp)).background(MuscleColors.stage).padding(6.dp)) {
                MuscleMap(false, tints, Modifier.size(46.dp, 92.dp))
                if (!isNarrow()) MuscleMap(true, tints, Modifier.size(46.dp, 92.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("♟ NEXT MOVE", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
                val best = an?.moves?.firstOrNull()
                Text(if (best == null) "Your muscles, read like chess" else if (open) best.exercise.name else an.headline, fontWeight = FontWeight.Black, fontSize = 17.sp, lineHeight = 21.sp)
                Text(
                    when {
                        an == null -> ""
                        an.games == 0 -> "See your muscles in 3D and what to train first."
                        best != null && open -> best.why
                        else -> "See your best moves."
                    },
                    color = EsfColors.TextMuted, fontSize = 13.sp,
                )
            }
        }
    }
}

/** The analysis: how the week stands on the body, the best moves from here and the last workouts with their marks. */
@Composable
fun NextMoveScreen(c: AppContainer, onBody: (String?) -> Unit, onPlay: (Circuit) -> Unit, onPro: () -> Unit, onBack: () -> Unit) {
    val a = athleteOf(c) ?: return
    val g = growthOf(c)
    val scope = rememberCoroutineScope()
    NextMoveContent(
        a, g.focus, analysisOf(c, a, g.focus), unlocked(c, g, ProFeature.NEXT_MOVE), c.clock.nowMillis(),
        onFocus = { f -> scope.launch { c.growth.update { it.copy(focus = f) } } }, onBody, onPlay, onPro, onBack,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NextMoveContent(
    a: Athlete, focus: MuscleFocus, an: Analysis?, open: Boolean, now: Long, onFocus: (MuscleFocus) -> Unit,
    onBody: (String?) -> Unit, onPlay: (Circuit) -> Unit, onPro: () -> Unit, onBack: () -> Unit,
) = Screen(NextMove.NAME, "Your training, read like chess", onBack) {
    var heat by rememberSaveable { mutableStateOf(Heat.WORK) }
    val tints = remember(an, heat, focus) { MuscleColors.tints(heat, an?.muscles.orEmpty(), a.tier) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MuscleColors.stage).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(shareOfHeight(0.32f, 170.dp, 360.dp)).semantics { contentDescription = "Your muscles from the front and the back" }, horizontalArrangement = Arrangement.Center) {
            MuscleMap(false, tints, Modifier.fillMaxHeight(), onMuscle = { onBody(it) })
            Spacer(Modifier.width(12.dp))
            MuscleMap(true, tints, Modifier.fillMaxHeight(), onMuscle = { onBody(it) })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            listOf(Heat.WORK, Heat.READY).forEach { h -> StageChip(h.title, heat == h) { heat = h } }
        }
        HeatLegend(heat, Modifier.padding(top = 4.dp), Color.White.copy(alpha = 0.75f))
    }
    Button(onClick = { onBody(null) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 52.dp)) { Text("Open the 3D body", fontWeight = FontWeight.Bold) }
    if (an == null) return@Screen

    EsfCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text("YOUR POSITION THIS WEEK", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
        Row(verticalAlignment = Alignment.Bottom) {
            LineText("${an.position}", fontSize = cappedSp(40f), fontWeight = FontWeight.Black, color = EsfColors.Accent)
            Text(" of 100", color = EsfColors.TextMuted, modifier = Modifier.padding(bottom = 6.dp))
        }
        ProgressBar(an.position / 100f, Modifier.padding(vertical = 6.dp))
        Text(an.headline, fontWeight = FontWeight.Bold)
        Text("100 means every part of your body had a good training week in the last 7 days.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    }

    if (!open) {
        ProTeaser(
            "Your analysis is ready",
            listOfNotNull(
                "Your 3 best next moves, with sets, reps and the reason",
                an.reviews.size.takeIf { it > 0 }?.let { if (it == 1) "Your last workout, every exercise marked like a chess move" else "Your last $it workouts, every exercise marked like a chess move" },
                an.duels.count { !it.even }.takeIf { it > 0 }?.let { "$it balance${if (it == 1) "" else "s"} to correct" },
                an.stuck.size.takeIf { it > 0 }?.let { "$it exercise${if (it == 1) "" else "s"} that stopped growing, and what to do" },
                "All 102 muscles: what they give you, how to feel them, how to stretch them",
            ),
            onPro,
        )
        return@Screen
    }

    SectionHeader("Best moves from here")
    val look = remember(a) { AvatarEngine.forAthlete(a) }
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    an.moves.forEachIndexed { i, m ->
        MoveCard(i + 1, m, remember(a, m.exercise.id) { NextMove.follow(a, m.exercise).words }, shown == m.exercise.id, { shown = if (shown == m.exercise.id) null else m.exercise.id }, onBody) {
            if (MoveGuides.of(m.exercise.id) != null) MoveDemo(look, m.exercise, Modifier.fillMaxWidth().height(shareOfHeight(0.29f, 130.dp, 380.dp)).padding(top = 10.dp))
            MoveGuides.of(m.exercise.id)?.steps?.forEachIndexed { n, s -> Text("${n + 1}  $s", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
    }
    an.waiting.forEach { s ->
        val name = Anatomy.of(s.id).name.lowercase()
        Text("Your $name, which you chose, ${if (name.endsWith("s")) "are" else "is"} still tired. Back in the plan ${inHours(s.wait)}.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
    }
    if (an.moves.isEmpty()) Text("Everything you could train is still recovering. Today rest is the best move.", color = EsfColors.TextMuted)
    else {
        Button(onClick = { onPlay(NextMove.line(an.moves)) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp)) { Text("Play this line", fontWeight = FontWeight.Bold) }
        Text("Opens it as a workout: XP yes, Elo unchanged.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    }

    SectionHeader("What you train for")
    PlanCard(a, focus, onFocus, onBody)
    an.path?.let { p ->
        val skill = SkillCatalog.find(p.skillId)
        EsfCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("The way to ${skill?.name ?: "your skill"}", fontWeight = FontWeight.Bold)
            ProgressBar(p.progress, Modifier.padding(vertical = 8.dp))
            val s = p.current
            Text(
                if (s == null) "Every step is done. Time to try the skill itself, fresh."
                else "Step ${p.steps.indexOf(s) + 1} of ${p.steps.size}: ${s.goal} ${s.exercise.unit.short} ${s.exercise.name}. Your best: ${s.best ?: 0}.",
            )
            OutlinedButton(onClick = { onPlay(p.workout) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) { Text("Train this step") }
        }
    }

    SectionHeader("Balance")
    EsfCard(Modifier.fillMaxWidth()) {
        if (an.duels.all { it.a + it.b < 4 }) Text("Fills up with your workouts: which side of your body is ahead of the other.", color = EsfColors.TextMuted)
        else an.duels.forEachIndexed { i, d -> if (i > 0) Spacer(Modifier.height(14.dp)); DuelBar(d) }
    }

    if (an.reviews.isNotEmpty()) {
        SectionHeader("Your last workouts, move by move")
        var opened by rememberSaveable { mutableStateOf<String?>(an.reviews.first().workout.id) }
        an.reviews.forEach { r ->
            ReviewCard(r, now, opened == r.workout.id) { opened = if (opened == r.workout.id) null else r.workout.id }
        }
    }

    if (an.stuck.isNotEmpty()) {
        SectionHeader("Stopped growing")
        an.stuck.take(4).forEach { s ->
            EsfCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Text("${s.exercise.name}: ${s.best} ${s.exercise.unit.short}", fontWeight = FontWeight.Bold)
                Text("No new best in ${s.sessions} workouts.", color = EsfColors.TextMuted, fontSize = 13.sp)
                Text(s.advice, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }

    SectionHeader("Sets this week")
    EsfCard(Modifier.fillMaxWidth()) {
        an.teams.sortedBy { it.share }.forEach { t -> TeamRow(t) { onBody(t.team.muscles.first()) } }
        Text("A set for the main muscle counts 1, for a helper 0.5. The second number is a good week for your level.", color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }

    val secret = remember(focus.goal, now / DAY_MS) { MuscleSecrets.ofDay(focus.goal, now / DAY_MS) }
    val links = LocalUriHandler.current
    SectionHeader("Secret of the day")
    EsfCard(Modifier.fillMaxWidth()) {
        Text("🗝 ${secret.title}", fontWeight = FontWeight.Black, fontSize = 17.sp, lineHeight = 22.sp)
        Text(secret.text, modifier = Modifier.padding(top = 6.dp))
        TextButton(onClick = { runCatching { links.openUri(secret.url) } }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("Read the study: ${secret.source}", fontSize = 13.sp) }
    }
    Text(
        "Next Move reads the workouts, tests and Free Flow sets on this phone. Which muscle works how much, and how fast it recovers, are estimates, not measurements. It is no medical advice: with pain, see a doctor.",
        color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp),
    )
}

/** A small choice on the dark ground of the body. */
@Composable
internal fun StageChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.heightIn(min = 48.dp).clip(shape).clickable(onClick = onClick, role = androidx.compose.ui.semantics.Role.RadioButton)
            .semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, fontSize = cappedSp(13f), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = if (selected) Color(0xFF14161F) else Color.White,
            modifier = Modifier.clip(shape).background(if (selected) Color.White else Color.White.copy(alpha = 0.14f)).padding(horizontal = 13.dp, vertical = 7.dp),
        )
    }
}

/** What Pro would show here, with the athlete's own numbers. */
@Composable
internal fun ColumnScope.ProTeaser(title: String, lines: List<String>, onPro: () -> Unit) {
    EsfCard(Modifier.fillMaxWidth().padding(top = 12.dp), brush = androidx.compose.ui.graphics.Brush.linearGradient(listOf(EsfColors.Gold.copy(alpha = 0.28f), EsfColors.Surface))) {
        Text("★ $title", fontWeight = FontWeight.Black, fontSize = 18.sp, lineHeight = 23.sp)
        lines.forEach { Row(Modifier.padding(top = 6.dp)) { Text("✓", color = EsfColors.Accent, fontWeight = FontWeight.Black, modifier = Modifier.width(22.dp)); Text(it, Modifier.weight(1f)) } }
        Button(onClick = onPro, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) { Text("See ESF Pro", fontWeight = FontWeight.Bold) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveCard(n: Int, m: BestMove, follows: String, open: Boolean, onToggle: () -> Unit, onBody: (String?) -> Unit, how: @Composable () -> Unit) {
    EsfCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Hide how it is done" else "See how it is done", onClick = onToggle)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(if (n == 1) EsfColors.Accent else EsfColors.SurfaceHigh), contentAlignment = Alignment.Center) {
                    Text("$n", fontSize = cappedSp(16f), lineHeight = cappedSp(19f), maxLines = 1, fontWeight = FontWeight.Black, color = if (n == 1) EsfColors.OnAccent else EsfColors.OnBackground)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.exercise.name, fontWeight = FontWeight.Black, fontSize = 17.sp, lineHeight = 21.sp)
                    Text("${m.sets} × ${m.amount} ${m.exercise.unit.short} · rest ${m.restSeconds} s", color = EsfColors.Cyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                if (m.gain > 0) Text("+${m.gain}", fontWeight = FontWeight.Black, color = EsfColors.Win, modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = "Your position wins ${m.gain} points" })
            }
            Text(m.why, modifier = Modifier.padding(top = 6.dp))
            Text(follows, color = EsfColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            m.main.distinct().take(2).forEach { id -> FilterChip(false, { onBody(id) }, label = { Text(Anatomy.of(id).name, fontSize = 13.sp) }) }
        }
        if (open) how()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanCard(a: Athlete, focus: MuscleFocus, onFocus: (MuscleFocus) -> Unit, onBody: (String?) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    EsfCard(Modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BodyGoal.entries.forEach { FilterChip(focus.goal == it, { onFocus(focus.copy(goal = it)) }, label = { Text(it.title) }) }
        }
        Text(focus.goal.detail + ".", color = EsfColors.TextMuted, fontSize = 13.sp)
        Text("Muscles to bring forward", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            focus.muscles.mapNotNull { Anatomy.find(it) }.forEach { m ->
                InputChip(true, { onFocus(focus.copy(muscles = focus.muscles - m.id)) }, label = { Text(m.name) }, trailingIcon = { Text("✕", Modifier.semantics { contentDescription = "Take ${m.name} away" }) })
            }
            if (focus.muscles.size < MOST_CHOSEN) FilterChip(false, { onBody(null) }, label = { Text(if (focus.muscles.isEmpty()) "+ Choose on the 3D body" else "+ Add") })
        }
        Text("A skill to reach", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        val skill = focus.skill?.let { SkillCatalog.find(it) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (skill != null) InputChip(true, { onFocus(focus.copy(skill = null)) }, label = { Text(skill.name) }, trailingIcon = { Text("✕", Modifier.semantics { contentDescription = "Take ${skill.name} away" }) })
            FilterChip(choosing, { choosing = !choosing }, label = { Text(if (skill == null) "+ Choose a skill" else "Change") })
        }
        if (choosing) SkillFamily.entries.forEach { family ->
            Text(family.displayName, color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SkillCatalog.skills.filter { it.family == family && !(it.hiddenUntilEligible && a.tier < it.minTier) && !a.hasSkill(it.id) }.forEach { s ->
                    FilterChip(focus.skill == s.id, { onFocus(focus.copy(skill = s.id)); choosing = false }, label = { Text(s.name) })
                }
            }
        }
    }
}

/** Two sides on one bar, like the bar beside a chess board. */
@Composable
private fun DuelBar(d: Duel) {
    Column(Modifier.fillMaxWidth()) {
        if (isNarrow()) {
            Text("${d.first} ${d.a.roundToInt()}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("${d.second} ${d.b.roundToInt()}", fontSize = 14.sp)
        } else Row {
            LineText("${d.first} ${d.a.roundToInt()}", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            LineText("${d.b.roundToInt()} ${d.second}", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(16.dp).clip(RoundedCornerShape(5.dp)).background(EsfColors.OnBackground.copy(alpha = 0.16f)).border(1.dp, EsfColors.OnBackground.copy(alpha = 0.4f), RoundedCornerShape(5.dp))) {
            Box(Modifier.fillMaxWidth(d.share.coerceIn(0.03f, 0.97f)).fillMaxHeight().background(EsfColors.OnBackground))
            Box(Modifier.align(Alignment.Center).width(3.dp).fillMaxHeight().background(EsfColors.Accent))
        }
        Text(if (d.even) "Even" else "${if (d.lead > 0) d.first else d.second} ahead. ${d.advice}", color = if (d.even) EsfColors.Win else EsfColors.TextMuted, fontSize = 13.sp)
    }
}

@Composable
internal fun markColor(m: Mark): Color = when (m) {
    Mark.BRILLIANT -> EsfColors.Cyan
    Mark.GREAT -> EsfColors.Accent
    Mark.GOOD -> EsfColors.Win
    Mark.BOOK -> EsfColors.TextMuted
    Mark.INACCURACY -> EsfColors.Gold
    Mark.MISTAKE -> EsfColors.Loss
}

internal fun inHours(h: Int): String = if (h < 2) "in an hour" else if (h < 30) "in about $h hours" else "in about ${(h / 24.0).roundToInt().coerceAtLeast(2)} days"

internal fun daysAgo(at: Long, now: Long): String = when (val d = now / DAY_MS - at / DAY_MS) {
    0L -> "Today"
    1L -> "Yesterday"
    else -> "$d days ago"
}

@Composable
private fun ReviewCard(r: GameReview, now: Long, open: Boolean, onToggle: () -> Unit) {
    val narrow = isNarrow()
    EsfCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(onClickLabel = if (open) "Hide the marks" else "Show the marks", onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.workout.circuitName, fontWeight = FontWeight.Bold)
                Text(daysAgo(r.workout.atMillis, now) + (r.accuracy?.takeIf { narrow }?.let { " · $it% accuracy" } ?: ""), color = EsfColors.TextMuted, fontSize = 13.sp)
            }
            if (!narrow) Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
                r.accuracy?.let { LineText("$it%", fontSize = cappedSp(20f), fontWeight = FontWeight.Black) }
                Text(if (r.accuracy != null) "accuracy" else if (open) "▴" else "▾", color = EsfColors.TextMuted, fontSize = 12.sp)
            }
        }
        if (open) r.moves.forEach { m ->
            Row(Modifier.padding(top = 10.dp)) {
                val color = markColor(m.mark)
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Text(m.mark.sign, fontSize = cappedSp(13f), lineHeight = cappedSp(16f), maxLines = 1, softWrap = false, fontWeight = FontWeight.Black, color = color)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.log.name, fontWeight = FontWeight.Bold)
                    Text(m.mark.title, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(m.why, color = EsfColors.TextMuted, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun TeamRow(t: TeamState, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "See this muscle", onClick = onClick).padding(vertical = 6.dp)) {
        Row {
            Text(t.team.title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(if (t.week > t.target) "${NextMove.half(t.week)}, ${NextMove.half(t.target)} is enough" else "${NextMove.half(t.week)} of ${NextMove.half(t.target)}", color = EsfColors.TextMuted, fontSize = 14.sp)
        }
        ProgressBar(t.share.toFloat(), Modifier.padding(top = 4.dp), height = 8.dp)
    }
}
