package com.esf.calisthenics.feature.ranking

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.core.designsystem.Dot
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.NumberStepper
import com.esf.calisthenics.core.domain.elo.EloTitle
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.DuelOutcome
import com.esf.calisthenics.core.model.Tier

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RankingScreen(viewModel: RankingViewModel, onVerify: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val me = state.me ?: return
    if (!me.verified) {
        com.esf.calisthenics.core.designsystem.VerifyGate(
            "Elo ranking", "The leaderboard and head-to-head duels", onVerify,
            Modifier.fillMaxSize().statusBarsPadding(),
        )
        return
    }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(20.dp)) {
        item {
            Text("LEADERBOARD", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
            Text("Elo ranking", style = MaterialTheme.typography.headlineMedium)
            state.me?.let { me ->
                val rank = state.entries.firstOrNull { it.isYou }?.rank
                Text(
                    "You are #$rank of ${state.entries.size} · ${me.rating} · ${EloTitle.of(me.rating).displayName}",
                    color = EsfColors.TextMuted,
                )
            }
            Text("Tap an athlete to challenge them to a duel.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(state.filter == null, { viewModel.setFilter(null) }, label = { Text("All") })
                Tier.entries.forEach { t -> FilterChip(state.filter == t, { viewModel.setFilter(t) }, label = { Text(t.displayName) }) }
            }
            Spacer(Modifier.height(8.dp))
        }
        items(state.visible, key = { it.id }) { e ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (e.isYou) EsfColors.Accent.copy(alpha = 0.15f) else EsfColors.Surface)
                    .clickable(enabled = !e.isYou) { viewModel.openDuel(e) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "#${e.rank}", modifier = Modifier.width(48.dp), fontWeight = FontWeight.Black,
                    color = when (e.rank) { 1 -> Color(0xFFFFD54F); 2 -> Color(0xFFCFD8DC); 3 -> Color(0xFFFFAB76); else -> EsfColors.TextMuted },
                )
                com.esf.calisthenics.core.designsystem.avatar.AvatarView(
                    if (e.isYou) com.esf.calisthenics.core.domain.avatar.AvatarEngine.forAthlete(me)
                    else com.esf.calisthenics.core.domain.avatar.AvatarEngine.forParticipant(e.id, e.rating, e.tier),
                    size = 44.dp, animate = false,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (e.isYou) "${e.name} (you)" else e.name, fontWeight = FontWeight.SemiBold)
                    Text("${e.country} · ${EloTitle.of(e.rating).displayName}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                }
                Text(e.rating.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }

    state.draft?.let { d ->
        AlertDialog(
            onDismissRequest = viewModel::closeDuel,
            title = { Text("Duel ${d.rival.name}") },
            text = {
                Column {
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
            confirmButton = { Button(onClick = viewModel::fight) { Text("Submit") } },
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
