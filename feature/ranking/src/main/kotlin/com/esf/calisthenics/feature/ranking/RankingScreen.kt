package com.esf.calisthenics.feature.ranking

import androidx.compose.foundation.layout.heightIn
import com.esf.calisthenics.core.domain.OpenEdition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.NumberStepper
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.elo.EloTitle
import com.esf.calisthenics.core.model.LeaderboardEntry
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.DuelOutcome
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.isNarrow
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RankingScreen(
    viewModel: RankingViewModel, onVerify: () -> Unit,
    /** Under the athletes nearby: tournaments and the level check (owned by the app module). */
    more: @Composable () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val me = state.me ?: return
    if (!OpenEdition.canCompete(me)) {
        com.esf.calisthenics.core.designsystem.VerifyGate(
            "Elo ranking", "The leaderboard and head-to-head duels", onVerify,
            Modifier.fillMaxSize().statusBarsPadding(),
        )
        return
    }

    var choosing by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(20.dp)) {
        item {
            Text("Elo ranking", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            EsfCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("Your place", color = EsfColors.TextMuted)
                        LineText("${state.entries.firstOrNull { it.isYou }?.rank ?: "–"} of ${state.entries.size}", fontSize = 28.sp, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Elo ${me.rating}", color = EsfColors.Accent, fontWeight = FontWeight.Black)
                        Text(EloTitle.of(me.rating).displayName, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = { choosing = true }, enabled = state.rivals.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text("Start a duel", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                }
            }
            SectionHeader("Around you")
            state.around.forEach { EntryRow(it, me) { viewModel.openDuel(it) } }
            SectionHeader("More")
            more()
            SectionHeader("Exercise ranks")
            ExerciseRanksCard(me)
            SectionHeader("Everyone")
            Text("Tap an athlete to challenge them to a duel.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(state.filter == null, { viewModel.setFilter(null) }, label = { Text("All") })
                Tier.entries.forEach { t -> FilterChip(state.filter == t, { viewModel.setFilter(t) }, label = { Text(t.displayName) }) }
            }
            Spacer(Modifier.height(8.dp))
        }
        items(state.visible, key = { it.id }) { e -> EntryRow(e, me) { viewModel.openDuel(e) } }
    }

    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text("Start a duel") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Pick a rival. You both do the same test, and the best score wins Elo.", color = EsfColors.TextMuted)
                Spacer(Modifier.height(8.dp))
                state.rivals.forEach { (e, how) -> EntryRow(e, me, "Elo ${e.rating}, $how") { choosing = false; viewModel.openDuel(e) } }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text("Cancel") } },
    )

    state.draft?.let { d ->
        AlertDialog(
            onDismissRequest = viewModel::closeDuel,
            title = { Text("Duel ${d.rival.name}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Their Elo ${d.rival.rating}. Your win chance ${(d.expectedWin * 100).toInt()}%.", color = EsfColors.TextMuted)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssessmentTest.entries.forEach { t ->
                            FilterChip(d.test == t, { viewModel.setTest(t) }, label = { Text(t.title) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Do the test now, then enter your result:")
                    NumberStepper(d.yourResult, viewModel::setResult, d.test.unit.short)
                }
            },
            confirmButton = { Button(onClick = viewModel::fight, enabled = d.yourResult > 0 && !state.fighting) { Text("Submit") } },
            dismissButton = { TextButton(onClick = viewModel::closeDuel) { Text("Cancel") } },
        )
    }

    state.lastDuel?.let { r ->
        val delta = r.ratingAfter - r.ratingBefore
        AlertDialog(
            onDismissRequest = viewModel::dismissResult,
            title = {
                Text(
                    when (r.outcome) { DuelOutcome.WIN -> "Victory"; DuelOutcome.DRAW -> "Draw"; DuelOutcome.LOSS -> "Defeat" },
                    color = when (r.outcome) { DuelOutcome.WIN -> EsfColors.Win; DuelOutcome.DRAW -> EsfColors.OnBackground; DuelOutcome.LOSS -> EsfColors.Loss },
                )
            },
            text = {
                Column {
                    Text("${r.test.title}: you ${r.yourResult.toInt()} vs ${r.rivalName} ${r.rivalResult.toInt()}")
                    Text("Elo ${r.ratingBefore} → ${r.ratingAfter} (${if (delta >= 0) "+" else ""}$delta)", fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = { Button(onClick = viewModel::dismissResult) { Text("OK") } },
        )
    }
}

/** One athlete of the ranking; a tap challenges them. With [sub], the line under the name says that instead. */
@Composable
private fun EntryRow(e: LeaderboardEntry, me: com.esf.calisthenics.core.model.Athlete, sub: String? = null, onDuel: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (e.isYou) EsfColors.Accent.copy(alpha = 0.15f) else EsfColors.Surface)
            .clickable(enabled = !e.isYou, onClick = onDuel)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineText(
            "#${e.rank}", modifier = Modifier.width(48.dp), fontSize = 16.sp, fontWeight = FontWeight.Black,
            color = when (e.rank) { 1 -> EsfColors.Gold; 2 -> EsfColors.readable(Color(0xFFCFD8DC)); 3 -> EsfColors.readable(Color(0xFFFFAB76)); else -> EsfColors.TextMuted },
        )
        com.esf.calisthenics.core.designsystem.avatar.AvatarView(
            if (e.isYou) com.esf.calisthenics.core.domain.avatar.AvatarEngine.forAthlete(me)
            else com.esf.calisthenics.core.domain.avatar.AvatarEngine.forParticipant(e.id, e.rating, e.tier),
            size = if (isNarrow()) 32.dp else 44.dp, animate = false,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            LineText(if (e.isYou) "${e.name} (you)" else e.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(sub ?: "${e.country} · ${EloTitle.of(e.rating).displayName}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        }
        if (sub == null) Text(e.rating.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** Ranks I..V per exercise: best result next to the target for the next rank. */
@Composable
private fun ExerciseRanksCard(me: com.esf.calisthenics.core.model.Athlete) {
    val rows = com.esf.calisthenics.core.domain.ranks.ExerciseRanks.table(me)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(EsfColors.Surface).padding(14.dp),
    ) {
        Text("Best result / next target", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        Spacer(Modifier.height(8.dp))
        rows.forEach { r ->
            val unit = if (r.test.unit == com.esf.calisthenics.core.model.MeasureUnit.SECONDS) "s" else ""
            fun n(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else ((v * 10).toInt() / 10.0).toString()
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(r.test.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(
                    (r.best?.let { n(it) + unit } ?: "–") + " / " + (r.nextTarget?.let { n(it) + unit } ?: "MAX"),
                    style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                )
                Spacer(Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(5) { i ->
                        Spacer(
                            Modifier.width(7.dp).height(14.dp).clip(RoundedCornerShape(2.dp))
                                .background(if (i < r.rank) EsfColors.Accent else EsfColors.TextMuted.copy(alpha = 0.25f)),
                        )
                    }
                }
                Text(
                    r.roman, Modifier.width(40.dp), fontWeight = FontWeight.Black,
                    color = if (r.rank == 5) EsfColors.Gold else if (r.rank == 0) EsfColors.TextMuted else EsfColors.OnBackground,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
    }
}
