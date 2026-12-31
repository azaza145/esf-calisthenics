package com.esf.calisthenics.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.isNarrow
import com.esf.calisthenics.core.domain.growth.RealBoard
import com.esf.calisthenics.core.domain.growth.RealBoard.Board
import com.esf.calisthenics.core.domain.growth.RealBoard.Proof
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.model.Tier

/** Compete, first tab: only people who exist. Everybody can see it, also before the level check. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RealPeopleScreen(c: AppContainer, go: (String) -> Unit) {
    val me = athleteOf(c) ?: return
    val g = growthOf(c)
    val now = c.clock.nowMillis()
    var board by rememberSaveable { mutableStateOf(Board.WEEK) }
    var world by rememberSaveable { mutableStateOf(false) }
    val lines = RealBoard.of(board, me, g, now)
    val others = RealBoard.others(me, g, now)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("NO MADE-UP RIVALS HERE", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        Text("Real people", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (others == 0) "Your friends, your club and judged matches. Nobody is here yet."
            else "$others ${if (others == 1) "person" else "people"} from your friends and your club, and whoever a judge saw in a match.",
            color = EsfColors.TextMuted,
        )
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Board.entries.forEach { b -> FilterChip(!world && board == b, { board = b; world = false }, label = { Text(b.title) }) }
            if (c.world.on) FilterChip(world, { world = true }, label = { Text("Worldwide") })
        }
        if (world) { WorldPart(c, me, g, now); Spacer(Modifier.height(24.dp)); return@Column }
        if (board == Board.WEEK) Weekly.current(now).let {
            Text("⚡ ${it.title}", fontWeight = FontWeight.Black, fontSize = 18.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 6.dp))
            val days = Weekly.endsInDays(now)
            Text("${it.rule}. Ends in $days day${if (days == 1) "" else "s"}.", fontSize = 14.sp)
        }
        Text(board.about, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        if (lines.isEmpty()) EsfCard(Modifier.fillMaxWidth()) {
            Text(if (board == Board.JUDGED) "No judged result yet" else "No result this week yet", fontWeight = FontWeight.Black, fontSize = 17.sp, lineHeight = 22.sp)
            Text(
                if (board == Board.JUDGED) "Two athletes, one judge, one phone: that is enough for the first line." else "Do the challenge first, then send your news to your friends.",
                color = EsfColors.TextMuted, fontSize = 14.sp,
            )
        }
        lines.forEach { BoardRow(it, now) }
        SectionHeader("Bring real people here")
        if (board == Board.WEEK && lines.none { it.me }) HubTile("⚡ Do this week's challenge", "Your result goes on this board", EsfColors.Cyan) { go(HubRoutes.WEEKLY) }
        HubTile("🤝 Friends", "Send your news as a message, and open theirs", EsfColors.Sakura) { go(HubRoutes.FRIENDS) }
        HubTile("👥 Club", "One board for your gym, park or friends", EsfColors.Win) { go(HubRoutes.CREW) }
        HubTile("⚔ Matches", "A judge decides every set: the only proven results", EsfColors.Gold) { go(HubRoutes.ARENA) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun BoardRow(l: RealBoard.Line, now: Long, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp))
            .background(if (l.me) EsfColors.Accent.copy(alpha = 0.15f) else EsfColors.Surface)
            .clickable(enabled = onClick != null, onClickLabel = "Report") { onClick?.invoke() }
            .padding(horizontal = 14.dp, vertical = 10.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineText("#${l.rank}", modifier = Modifier.width(40.dp), fontSize = 16.sp, fontWeight = FontWeight.Black, color = if (l.rank == 1) EsfColors.Gold else EsfColors.TextMuted)
        if (!isNarrow()) {
            Initial(l.name, l.tier ?: Tier.BEGINNER)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            LineText(if (l.me) "${l.name} (you)" else l.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(l.detail, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                (if (l.proof == Proof.JUDGED) "✓ " else "") + l.proof.words + (l.sentAt?.let { ", ${ago(it, now)}" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = when (l.proof) { Proof.JUDGED -> EsfColors.Win; Proof.UNSIGNED -> EsfColors.Loss; else -> EsfColors.TextMuted },
            )
        }
    }
}
