package com.esf.calisthenics.feature.events

import androidx.compose.foundation.layout.heightIn
import com.esf.calisthenics.core.domain.OpenEdition
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LiveTestPanel
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.TierBadge
import com.esf.calisthenics.core.designsystem.VerifyGate
import com.esf.calisthenics.core.domain.elo.EloEngine
import com.esf.calisthenics.core.domain.events.BattleEvents
import com.esf.calisthenics.core.domain.usecase.EventMatchOutcome
import com.esf.calisthenics.core.model.EventKind
import com.esf.calisthenics.core.model.EventMatch
import com.esf.calisthenics.core.model.EventParticipant
import com.esf.calisthenics.core.model.EventRun
import com.esf.calisthenics.core.model.EventStatus

private fun statusColor(s: EventStatus) = when (s) {
    EventStatus.CHAMPION -> EsfColors.Gold
    EventStatus.RUNNER_UP -> EsfColors.readable(Color(0xFFCFD8DC))
    EventStatus.ELIMINATED -> EsfColors.Loss
    EventStatus.IN_PROGRESS -> EsfColors.Accent
    EventStatus.OPEN -> EsfColors.TextMuted
}

private fun fmtScore(kind: EventKind, v: Double?): String = when {
    v == null -> "–"
    kind.tests.size > 1 -> "%.0f pts".format(v)
    else -> "${v.toInt()} ${kind.tests.single().unit.short}"
}

@Composable
fun EventsScreen(viewModel: EventsViewModel, onVerify: () -> Unit, onLeave: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val athlete = state.athlete ?: return
    androidx.compose.runtime.CompositionLocalProvider(LocalMe provides athlete) { EventsContent(viewModel, onVerify, onLeave) }
}

private val LocalMe = androidx.compose.runtime.staticCompositionLocalOf<com.esf.calisthenics.core.model.Athlete?> { null }

@Composable
private fun participantAvatar(p: EventParticipant) =
    if (p.isYou) LocalMe.current?.let { com.esf.calisthenics.core.domain.avatar.AvatarEngine.forAthlete(it) }
        ?: com.esf.calisthenics.core.domain.avatar.AvatarEngine.forParticipant(p.id, p.rating, com.esf.calisthenics.core.domain.rivals.RivalSimulator.tierForRating(p.rating))
    else com.esf.calisthenics.core.domain.avatar.AvatarEngine.forParticipant(p.id, p.rating, com.esf.calisthenics.core.domain.rivals.RivalSimulator.tierForRating(p.rating))

@Composable
private fun EventsContent(viewModel: EventsViewModel, onVerify: () -> Unit, onLeave: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val athlete = state.athlete ?: return
    if (!OpenEdition.canCompete(athlete)) {
        VerifyGate("Battle events", "Weekly battle events", onVerify, Modifier.fillMaxSize().statusBarsPadding())
        return
    }
    BackHandler(enabled = state.selected != null) { if (state.testIndex != null) viewModel.abortMatch() else viewModel.back() }
    val scroll = rememberScrollState()
    LaunchedEffect(state.selectedKey, state.testIndex) { scroll.scrollTo(0) }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(20.dp)) {
        val run = state.selected
        if (run == null) {
            TextButton(onClick = onLeave) { Text("← Back", color = EsfColors.Cyan) }
            Board(state, viewModel)
        } else Detail(state, run, viewModel)
    }
    state.outcome?.let { OutcomeDialog(it, viewModel::dismissOutcome) }
}

@Composable
private fun Board(state: EventsUiState, vm: EventsViewModel) {
    val a = state.athlete ?: return
    val week = state.board.firstOrNull()?.week
    Text("BATTLE EVENTS", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
    Text("This week's battles", style = MaterialTheme.typography.headlineMedium)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${week?.label ?: ""} · your division ", Modifier.weight(1f, fill = false), color = EsfColors.TextMuted)
        TierBadge(a.tier)
    }
    Text(
        "8 athletes of your tier, seeded by Elo, single elimination. Every match is a rated game. " +
            "${BattleEvents.XP_PER_WIN} XP per win · champion +${BattleEvents.XP_CHAMPION} & badge · runner-up +${BattleEvents.XP_RUNNER_UP}.",
        style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 6.dp),
    )
    state.board.forEach { e ->
        Spacer(Modifier.height(12.dp))
        EsfCard(Modifier.fillMaxWidth().clickable(enabled = e.run != null) { vm.open(e.key) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.kind.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(e.kind.description, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                }
                Text(e.status.displayName.uppercase(), style = MaterialTheme.typography.labelSmall, color = statusColor(e.status))
            }
            Spacer(Modifier.height(10.dp))
            val run = e.run
            when {
                run == null -> Button(onClick = { vm.enter(e.kind) }, modifier = Modifier.fillMaxWidth()) { Text("Enter the bracket", fontWeight = FontWeight.Bold) }
                run.status == EventStatus.IN_PROGRESS -> {
                    val round = BattleEvents.roundName(BattleEvents.currentRound(run))
                    Button(onClick = { vm.open(e.key) }, modifier = Modifier.fillMaxWidth()) { Text("Continue: $round", fontWeight = FontWeight.Bold) }
                }
                else -> OutlinedButton(onClick = { vm.open(e.key) }, modifier = Modifier.fillMaxWidth()) {
                    Text("View bracket · +${run.xpEarned} XP · Elo ${signed(run.ratingAfter - run.ratingBefore)}")
                }
            }
        }
    }
    if (state.history.isNotEmpty()) {
        SectionHeader("History")
        state.history.forEach { r ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.open(r.key) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${r.kind.title} · week ${r.week}", fontWeight = FontWeight.SemiBold)
                    Text("${r.tier.displayName} division · +${r.xpEarned} XP", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                }
                Text(r.status.displayName, color = statusColor(r.status), fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun signed(d: Int) = if (d >= 0) "+$d" else "$d"

@Composable
private fun Detail(state: EventsUiState, run: EventRun, vm: EventsViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = if (state.testIndex != null) vm::abortMatch else vm::back) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Column {
            Text("${run.tier.displayName.uppercase()} DIVISION · WEEK ${run.week}", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
            Text(run.kind.title, style = MaterialTheme.typography.headlineMedium)
        }
    }
    val open = BattleEvents.yourOpenMatch(run)
    val testIndex = state.testIndex
    if (open != null && testIndex != null) {
        LiveMatch(state, run, open, testIndex, vm)
        return
    }

    Spacer(Modifier.height(8.dp))
    EsfCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(run.status.displayName, color = statusColor(run.status), fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            Text("+${run.xpEarned} XP · Elo ${signed(run.ratingAfter - run.ratingBefore)}", color = EsfColors.TextMuted)
        }
        if (open != null) {
            val rival = if (open.a.isYou) open.b else open.a
            val you = if (open.a.isYou) open.a else open.b
            Spacer(Modifier.height(8.dp))
            Text("${BattleEvents.roundName(open.round)}: (${you.seed}) you vs (${rival.seed}) ${rival.name} · Elo ${rival.rating}")
            Text(
                "Win chance ${(EloEngine.expectedScore(state.athlete?.rating ?: you.rating, rival.rating) * 100).toInt()}%. " + run.kind.description,
                style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = vm::startMatch, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text("Play the ${BattleEvents.roundName(open.round).lowercase()} live", fontWeight = FontWeight.Bold)
            }
        }
    }
    Bracket(run)
}

@Composable
private fun LiveMatch(state: EventsUiState, run: EventRun, match: EventMatch, testIndex: Int, vm: EventsViewModel) {
    val rival = if (match.a.isYou) match.b else match.a
    val test = run.kind.tests[testIndex]
    Spacer(Modifier.height(8.dp))
    Text(
        "${BattleEvents.roundName(match.round).uppercase()} VS ${rival.name.uppercase()} (${rival.rating})" +
            if (run.kind.tests.size > 1) " · TEST ${testIndex + 1} OF ${run.kind.tests.size}" else "",
        style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent,
    )
    Text(test.title, style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(8.dp))
    EsfCard(Modifier.fillMaxWidth()) { Text(test.instructions, style = MaterialTheme.typography.bodyMedium) }
    Spacer(Modifier.height(16.dp))
    LiveTestPanel(test = test, now = vm::now, onConfirm = { vm.record(test, it) })
    if (state.submitting) Text("Waiting for ${rival.name}…", color = EsfColors.TextMuted)
    Spacer(Modifier.height(12.dp))
    TextButton(onClick = vm::abortMatch) { Text("Not now (the match stays open)") }
}

@Composable
private fun Bracket(run: EventRun) {
    for (round in 0 until BattleEvents.ROUNDS) {
        val matches = run.matches.filter { it.round == round }.sortedBy { it.slot }
        SectionHeader(
            when (round) { 0 -> "Quarter-finals"; 1 -> "Semi-finals"; else -> "Final" },
        )
        if (matches.isEmpty()) Text("Waiting for the previous round", color = EsfColors.TextMuted, style = MaterialTheme.typography.bodySmall)
        matches.forEach { m -> MatchCard(run.kind, m) }
    }
    val final = run.matches.firstOrNull { it.round == BattleEvents.ROUNDS - 1 && it.played }
    if (final != null) {
        val champ = if (final.winnerId == final.a.id) final.a else final.b
        Spacer(Modifier.height(12.dp))
        EsfCard(Modifier.fillMaxWidth(), brush = EsfColors.tierBrush(com.esf.calisthenics.core.model.Tier.LEGEND)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.esf.calisthenics.core.designsystem.avatar.AvatarView(participantAvatar(champ), size = 64.dp)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = Color.Black)
                Spacer(Modifier.width(8.dp))
                Text("Champion: ${if (champ.isYou) "you!" else champ.name}", color = Color.Black, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun MatchCard(kind: EventKind, m: EventMatch) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp))
            .background(if (m.involves(BattleEvents.YOU_ID)) EsfColors.Accent.copy(alpha = 0.10f) else EsfColors.Surface)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Side(kind, m.a, m.scoreA, m.winnerId, m.played)
        Side(kind, m.b, m.scoreB, m.winnerId, m.played)
    }
}

@Composable
private fun Side(kind: EventKind, p: EventParticipant, score: Double?, winnerId: String?, played: Boolean) {
    val won = winnerId == p.id
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${p.seed}", Modifier.width(24.dp), color = EsfColors.TextMuted, fontWeight = FontWeight.Bold)
        com.esf.calisthenics.core.designsystem.avatar.AvatarView(participantAvatar(p), size = 34.dp, animate = false)
        Spacer(Modifier.width(8.dp))
        Text(
            if (p.isYou) "${p.name} (you)" else p.name,
            Modifier.weight(1f),
            fontWeight = if (won) FontWeight.Black else FontWeight.Normal,
            color = when { !played -> EsfColors.OnBackground; won -> EsfColors.Win; else -> EsfColors.TextMuted },
        )
        Text("${p.rating}", color = EsfColors.TextMuted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.width(12.dp))
        Text(if (played && score != null) fmtScore(kind, score) else if (played) (if (won) "W" else "L") else "", Modifier.width(64.dp), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun OutcomeDialog(o: EventMatchOutcome, onDismiss: () -> Unit) {
    val r = o.result
    val m = r.match
    val (you, rival) = if (m.a.isYou) (m.scoreA to m.scoreB) else (m.scoreB to m.scoreA)
    val rivalName = if (m.a.isYou) m.b.name else m.a.name
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Button(onClick = onDismiss) { Text("OK") } },
        title = {
            Text(
                when (r.run.status) {
                    EventStatus.CHAMPION -> "Champion!"
                    EventStatus.RUNNER_UP -> "Runner-up"
                    else -> if (r.won) "Victory" else "Knocked out"
                },
                color = if (r.won) EsfColors.Win else EsfColors.Loss,
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (r.run.status == EventStatus.CHAMPION) {
                    LocalMe.current?.let { me ->
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            com.esf.calisthenics.core.designsystem.avatar.AvatarView(
                                com.esf.calisthenics.core.domain.avatar.AvatarEngine.forAthlete(me), size = 140.dp,
                            )
                        }
                    }
                }
                Text("${BattleEvents.roundName(m.round)}: you ${fmtScore(r.run.kind, you)} vs $rivalName ${fmtScore(r.run.kind, rival)}")
                Text("Elo ${o.ratingBefore} → ${o.ratingAfter} (${signed(o.ratingAfter - o.ratingBefore)})", fontWeight = FontWeight.Bold)
                if (r.xp > 0) Text("+${r.xp} XP", color = EsfColors.Accent)
                o.badge?.let { Text("Badge unlocked: $it", color = EsfColors.Gold, fontWeight = FontWeight.Bold) }
                if (r.won && r.run.status == EventStatus.IN_PROGRESS) Text("Next: ${BattleEvents.roundName(m.round + 1)}", color = EsfColors.TextMuted)
            }
        },
    )
}
