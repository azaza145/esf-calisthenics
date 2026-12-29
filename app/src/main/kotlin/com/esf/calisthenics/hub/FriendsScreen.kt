package com.esf.calisthenics.hub

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.esf.calisthenics.core.domain.growth.ChallengeLink
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Friends
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.FeedKind
import com.esf.calisthenics.core.model.Friend
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.launch

internal fun ago(at: Long, now: Long): String {
    val min = (now - at).coerceAtLeast(0) / 60_000
    return when {
        min < 2 -> "just now"
        min < 60 -> "$min min ago"
        min < 24 * 60 -> "${min / 60} h ago"
        min < 48 * 60 -> "yesterday"
        else -> "${(now - at) / DAY_MS} days ago"
    }
}

internal fun share(context: Context, text: String, title: String) =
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
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val incoming by c.incomingFriend.collectAsState()

    suspend fun keep(f: Friend, sure: Boolean = false) {
        var outcome = Friends.Outcome.ALREADY_SEEN
        c.growth.update { cur -> Friends.receive(cur, f, me, sure).also { outcome = it.second }.first }
        said = when (outcome) {
            Friends.Outcome.NEW -> "You follow ${f.name} now. Send them your news too, so that they see you."
            Friends.Outcome.UPDATED -> "${f.name}'s news is up to date."
            Friends.Outcome.ALREADY_SEEN -> "You already have this news from ${f.name}."
            Friends.Outcome.YOURSELF -> "That is your own message. Send it to a friend."
            Friends.Outcome.FULL -> "You follow ${Friends.MAX_FRIENDS} friends already. Unfollow one first."
            Friends.Outcome.OTHER_PHONE -> { said = null; c.askedFriend.value = f; return }
        }
        c.askedFriend.value = null
    }
    // Someone new is only followed after a yes: any web page can open a link.
    suspend fun got(f: Friend) {
        openId = null
        // Read from the file, not from the page: when a link starts the app, the page is there before the friends are.
        if (f.id == Friends.idOf(me) || c.growth.current().friends.any { it.id == f.id }) keep(f) else { said = null; c.askedFriend.value = f }
    }
    // The link is only put away once it is dealt with.
    LaunchedEffect(incoming) { incoming?.let { got(it); c.incomingFriend.value = null } }

    val opened = g.friends.firstOrNull { it.id == openId }
    BackHandler(enabled = opened != null) { openId = null }
    if (opened != null) return FriendPage(me, g, opened, now, onBack = { openId = null }, onShare = { scope.launch { share(context, c.signed { it }, "Challenge ${opened.name}") } }) {
        openId = null
        scope.launch { c.growth.update { Friends.unfollow(it, opened.id) }; said = "You no longer follow ${opened.name}." }
    }
    Screen("Friends", "Train together, wherever you are", onBack) {
        asking?.let { f ->
            // Already followed: the question is about their phone.
            val moved = g.friends.any { it.id == f.id }
            EsfCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Initial(f.name, f.tier)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (moved) "Is this really ${f.name}?" else "Follow ${f.name}?", fontWeight = FontWeight.Black, fontSize = 18.sp, lineHeight = 23.sp)
                        Text("${f.tier.displayName} · Elo ${f.elo}, as their message says", color = EsfColors.TextMuted, fontSize = 13.sp)
                        if (moved) Text("It comes from another phone than before. Only say yes if ${f.name} told you themselves that they changed phones.", color = EsfColors.Loss, fontSize = 13.sp)
                        else if (f.key.isEmpty()) Text("This message isn't signed: anyone could have written it.", color = EsfColors.TextMuted, fontSize = 13.sp)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Button(onClick = { scope.launch { keep(f, sure = moved) } }) { Text(if (moved) "Yes, it's them" else "Follow") }
                    TextButton(onClick = { c.askedFriend.value = null }) { Text(if (moved) "No" else "Not now") }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (g.friends.isEmpty()) Text("Send your news to a friend, and paste theirs here. You then see each other's trainings and compare this week's challenge. No account needed, and it works offline.", color = EsfColors.TextMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = { scope.launch { share(context, c.signed { Friends.message(Friends.me(me, g, c.clock.nowMillis())) }, "Send my news") } }) { Text("Send my news") }
            OutlinedButton(onClick = {
                val text = copiedText(context)
                scope.launch {
                    when (val it = c.readLink(text)) {
                        is LinkSays.News -> got(it.friend)
                        LinkSays.Changed -> said = CHANGED_LINK
                        else -> said = "No news found in what you copied. Copy your friend's whole message first."
                    }
                }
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
                    TextButton(onClick = { openId = f.id; said = null }) { Text("Open") }
                }
            }
            Text("This is what your friends' phones say; nobody checks it. It never changes your Elo or your ranks.", color = EsfColors.TextMuted, fontSize = 12.sp)
        }
    }
}

/** Everything a friend's messages have said so far, next to the athlete's own numbers. */
@Composable
private fun FriendPage(me: Athlete, g: GrowthState, f: Friend, now: Long, onBack: () -> Unit, onShare: (String) -> Unit, onUnfollow: () -> Unit) {
    val week = Weekly.current(now)
    val mine = g.weekly[week.week] ?: 0
    Screen(f.name, "News from ${ago(f.sentAtMillis, now)}", onBack) {
        EsfCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Initial(f.name, f.tier)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.tier.displayName, fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 25.sp, color = EsfColors.tier(f.tier))
                    Text("${f.items.count { it.kind == FeedKind.TRAINING }} trainings and ${f.items.count { it.kind == FeedKind.SKILL }} skills in their news so far", color = EsfColors.TextMuted, fontSize = 13.sp)
                }
            }
        }
        SectionHeader("${f.name} and you")
        fun days(n: Int) = "$n day${if (n == 1) "" else "s"}"
        RankingLine("", "Elo", "${f.elo} · you ${me.rating}")
        RankingLine("", "Training streak", "${days(f.streak)} · you ${days(me.streakDays)}")
        RankingLine("", week.title, "${if (f.week == week.week && f.weekScore > 0) "${f.weekScore}" else "no result"} · you ${if (mine > 0) "$mine" else "no result"}")
        if (mine > 0) Button(onClick = {
            onShare("${f.name}, beat my ${week.title}: $mine ${week.unit}! " + ChallengeLink.build(ChallengeLink.Payload(me.name, me.rating, me.tier, week.id, mine)))
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Challenge ${f.name}") }
        else Text("Do this week's challenge, then you can challenge ${f.name} with your result.", color = EsfColors.TextMuted, fontSize = 13.sp)
        SectionHeader("What they did")
        if (f.items.isEmpty()) Text("Nothing in their news yet.", color = EsfColors.TextMuted)
        f.items.forEach { i ->
            Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(if (i.kind == FeedKind.SKILL) "★ Unlocked ${i.title}" else "Trained ${i.title}", fontWeight = FontWeight.Bold)
                Text(ago(i.atMillis, now) + if (i.kind == FeedKind.TRAINING) " · ${i.value}% · +${i.xp} XP" else "", color = EsfColors.TextMuted, fontSize = 13.sp)
            }
        }
        Text(if (f.key.isEmpty()) "This is what ${f.name}'s messages say. They weren't signed yet, and nobody checks them." else "Signed by ${f.name}'s phone, the same one each time. Nobody checks what it says.", color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        TextButton(onClick = onUnfollow) { Text("Unfollow", color = EsfColors.Loss) }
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
internal fun Initial(name: String, tier: Tier) {
    val color = EsfColors.tier(tier)
    Box(Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        LineText(name.take(1).uppercase(), fontSize = cappedSp(18f), fontWeight = FontWeight.Black, color = color)
    }
}
