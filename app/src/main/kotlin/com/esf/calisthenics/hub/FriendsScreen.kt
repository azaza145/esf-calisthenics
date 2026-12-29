package com.esf.calisthenics.hub

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Friends
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.FeedKind
import com.esf.calisthenics.core.model.Friend
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.launch

private fun ago(at: Long, now: Long): String {
    val min = (now - at).coerceAtLeast(0) / 60_000
    return when {
        min < 2 -> "just now"
        min < 60 -> "$min min ago"
        min < 24 * 60 -> "${min / 60} h ago"
        min < 48 * 60 -> "yesterday"
        else -> "${(now - at) / DAY_MS} days ago"
    }
}

private fun share(context: Context, text: String, title: String) =
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), title))

/** Friends without a server: each one sends their news as a message, and the feed is made on this phone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FriendsScreen(c: AppContainer, onBack: () -> Unit) {
    val me = athleteOf(c) ?: return
    val g = growthOf(c)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val now = c.clock.nowMillis()
    var said by remember { mutableStateOf<String?>(null) }
    val asking by c.askedFriend.collectAsState()
    val incoming by c.incomingFriend.collectAsState()

    suspend fun keep(f: Friend) {
        var outcome = Friends.Outcome.ALREADY_SEEN
        c.growth.update { cur -> Friends.receive(cur, f, me).also { outcome = it.second }.first }
        said = when (outcome) {
            Friends.Outcome.NEW -> "You follow ${f.name} now. Send them your news too, so that they see you."
            Friends.Outcome.UPDATED -> "${f.name}'s news is up to date."
            Friends.Outcome.ALREADY_SEEN -> "You already have this news from ${f.name}."
            Friends.Outcome.YOURSELF -> "That is your own message. Send it to a friend."
            Friends.Outcome.FULL -> "You follow ${Friends.MAX_FRIENDS} friends already. Unfollow one first."
        }
        c.askedFriend.value = null
    }
    // Someone new is only followed after a yes: any web page can open a link.
    suspend fun got(f: Friend) {
        // Read from the file, not from the page: when a link starts the app, the page is there before the friends are.
        if (f.id == Friends.idOf(me) || c.growth.current().friends.any { it.id == f.id }) keep(f) else { said = null; c.askedFriend.value = f }
    }
    // The link is only put away once it is dealt with.
    LaunchedEffect(incoming) { incoming?.let { got(it); c.incomingFriend.value = null } }

    Screen("Friends", "Train together, wherever you are", onBack) {
        asking?.let { f ->
            EsfCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Initial(f.name, f.tier)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Follow ${f.name}?", fontWeight = FontWeight.Black, fontSize = 18.sp, lineHeight = 23.sp)
                        Text("${f.tier.displayName} · Elo ${f.elo}, as their message says", color = EsfColors.TextMuted, fontSize = 13.sp)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Button(onClick = { scope.launch { keep(f) } }) { Text("Follow") }
                    TextButton(onClick = { c.askedFriend.value = null }) { Text("Not now") }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (g.friends.isEmpty()) Text("Send your news to a friend, and paste theirs here. You then see each other's trainings and compare this week's challenge. No account needed, and it works offline.", color = EsfColors.TextMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = { share(context, Friends.message(Friends.me(me, g, c.clock.nowMillis())), "Send my news") }) { Text("Send my news") }
            OutlinedButton(onClick = {
                val clip = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
                val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context)?.toString().orEmpty() else ""
                val f = Friends.parse(text, c.clock.nowMillis())
                if (f == null) said = "No news found in what you copied. Copy your friend's whole message first." else scope.launch { got(f) }
            }) { Text("Paste a friend's") }
        }
        Text("Your message holds your name, tier, Elo, streak, this week's challenge and your last ${Friends.SENT_ITEMS} trainings and skills. Never your photo, body or place.", color = EsfColors.TextMuted, fontSize = 12.sp)
        said?.let { Text(it, color = EsfColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }

        ThisWeek(me, g, now)
        Feed(me, g, now) { share(context, it, "Cheer") }
        if (g.friends.isNotEmpty()) {
            SectionHeader("You follow ${g.friends.size}")
            g.friends.sortedByDescending { it.sentAtMillis }.forEach { f ->
                RankingLine("•", f.name, "${f.tier.displayName} · Elo ${f.elo} · ${f.streak} day${if (f.streak == 1) "" else "s"} · news ${ago(f.sentAtMillis, now)}") {
                    TextButton(onClick = { scope.launch { c.growth.update { Friends.unfollow(it, f.id) }; said = "You no longer follow ${f.name}." } }) { Text("Unfollow", color = EsfColors.Loss) }
                }
            }
            Text("This is what your friends' phones say; nobody checks it. It never changes your Elo or your ranks.", color = EsfColors.TextMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ColumnScope.ThisWeek(me: Athlete, g: GrowthState, now: Long) {
    if (g.friends.isEmpty()) return
    val week = Weekly.current(now)
    SectionHeader("This week · ${week.title}")
    val ranking = Friends.week(me, g, now)
    if (ranking.isEmpty()) Text("Nobody has a result yet. Be the first: Hub, this week's challenge.", color = EsfColors.TextMuted)
    ranking.forEach { s -> RankingLine("${ranking.count { it.score > s.score } + 1}", if (s.me) "${s.name} (you)" else s.name, "${s.score} ${week.unit}") }
}

@Composable
private fun ColumnScope.Feed(me: Athlete, g: GrowthState, now: Long, cheer: (String) -> Unit) {
    val lines = remember(me, g.friends) { Friends.feed(me, g, 40) }
    SectionHeader("Latest")
    if (lines.isEmpty()) Text("Your trainings and skills will be here.", color = EsfColors.TextMuted)
    lines.forEach { l ->
        val friend = l.friend
        val name = friend?.name ?: "You"
        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Initial(friend?.name ?: me.name, friend?.tier ?: me.tier)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (l.item.kind == FeedKind.SKILL) "★ $name unlocked ${l.item.title}" else "$name trained ${l.item.title}", fontWeight = FontWeight.Bold)
                val detail = if (l.item.kind == FeedKind.TRAINING) " · ${l.item.value}% · +${l.item.xp} XP" else ""
                Text(ago(l.item.atMillis, now) + detail, color = EsfColors.TextMuted, fontSize = 13.sp)
                if (friend != null) TextButton(
                    onClick = { cheer(if (l.item.kind == FeedKind.SKILL) "🔥 ${friend.name}, you unlocked ${l.item.title}! Well done." else "💪 ${friend.name}, strong work on ${l.item.title}!") },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) { Text("Cheer") }
            }
        }
    }
}

/** The first letter in the colour of the tier. */
@Composable
private fun Initial(name: String, tier: Tier) {
    val color = EsfColors.tier(tier)
    Box(Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        LineText(name.take(1).uppercase(), fontSize = cappedSp(18f), fontWeight = FontWeight.Black, color = color)
    }
}
