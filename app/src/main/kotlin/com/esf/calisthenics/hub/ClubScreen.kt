package com.esf.calisthenics.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.growth.Clubs
import com.esf.calisthenics.core.domain.growth.Friends
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.model.Crew
import com.esf.calisthenics.core.model.CrewMember
import kotlinx.coroutines.launch

/** The athlete's club. Its board travels as a message in the group's own chat, and every phone that opens one adds what it knows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClubScreen(c: AppContainer, onBack: () -> Unit) {
    val me = athleteOf(c) ?: return
    val g = growthOf(c)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val now = c.clock.nowMillis()
    val club = g.crew?.let { Clubs.fresh(it, me, g, now) }
    var said by remember { mutableStateOf<String?>(null) }
    val asking by c.askedClub.collectAsState()
    val moved by c.askedMember.collectAsState()
    var leaving by remember { mutableStateOf(false) }
    val incoming by c.incomingClub.collectAsState()

    // The club I am in is brought up to date. Any other one needs a yes first: any web page can open a link.
    suspend fun got(board: Crew) {
        said = null
        var outcome = Clubs.Outcome.OTHER_CLUB
        c.growth.update { cur -> Clubs.receive(cur, board, me, c.clock.nowMillis()).also { outcome = it.second }.first }
        when (outcome) {
            Clubs.Outcome.OTHER_CLUB -> c.askedClub.value = board
            Clubs.Outcome.UPDATED -> said = "The board is up to date."
            else -> said = "You already have everything on this board."
        }
        c.askedMember.value = c.growth.current().crew?.takeIf { it.code == board.code }?.let { Clubs.moved(it, board, Friends.idOf(me)).firstOrNull() }?.let { said = null; board.code to it }
    }
    LaunchedEffect(incoming) { incoming?.let { got(it); c.incomingClub.value = null } }

    Screen(club?.name ?: "Club", if (club == null) "Train together" else "Your club · code ${club.code}", onBack) {
        asking?.let { board ->
            EsfCard(Modifier.fillMaxWidth()) {
                Text("Join ${board.name}?", fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 25.sp)
                Text(board.members.take(5).joinToString(", ") { it.name } + if (board.members.size > 5) " and ${board.members.size - 5} more" else "", color = EsfColors.TextMuted)
                club?.let { Text("You leave ${it.name}, and its board goes from this phone.", modifier = Modifier.padding(top = 4.dp)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Button(onClick = {
                        c.askedClub.value = null
                        scope.launch {
                            var outcome = Clubs.Outcome.JOINED
                            c.growth.update { cur -> Clubs.join(cur, board, me, c.clock.nowMillis()).also { outcome = it.second }.first }
                            said = if (outcome == Clubs.Outcome.FULL) "This club is full: ${Clubs.MAX_MEMBERS} members." else "You are in. Send the board back to the group, so that they see you."
                        }
                    }) { Text("Join") }
                    TextButton(onClick = { c.askedClub.value = null }) { Text("Not now") }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        moved?.takeIf { it.first == club?.code }?.second?.let { m ->
            EsfCard(Modifier.fillMaxWidth()) {
                Text("Is this really ${m.name}?", fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 25.sp)
                Text("Their line on this board comes from another phone than before. Only say yes if ${m.name} told you themselves that they changed phones.", color = EsfColors.TextMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Button(onClick = { c.askedMember.value = null; scope.launch { c.growth.update { cur -> cur.copy(crew = cur.crew?.let { Clubs.accept(it, m) }) } } }) { Text("Yes, it's them") }
                    TextButton(onClick = { c.askedMember.value = null }) { Text("No") }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        said?.let { Text(it, color = EsfColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp)) }
        val paste: () -> Unit = {
            val text = copiedText(context)
            scope.launch {
                when (val it = c.readLink(text)) {
                    is LinkSays.Board -> got(it.crew)
                    LinkSays.Changed -> said = CHANGED_LINK
                    else -> said = "No club found in what you copied. Copy the whole message first."
                }
            }
        }
        if (club == null) Start(paste) { name -> scope.launch { c.growth.update { cur -> if (cur.crew == null) cur.copy(crew = Clubs.create(name, me, cur, c.clock.nowMillis())) else cur } } }
        else {
            Together(club, now)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Button(onClick = {
                    scope.launch {
                        val at = c.clock.nowMillis()
                        share(context, c.signed { Clubs.message(Clubs.fresh(club, me, g, at), at, c.links, Friends.idOf(me)) }, "Send the board")
                    }
                }) { Text("Invite or send the board") }
                OutlinedButton(onClick = paste) { Text("Paste a board") }
            }
            Text(
                "Put the message in your group's chat. Whoever opens it joins or sees the newest board, and can send it on. It holds each member's name, tier, Elo, trainings and challenge of this week. Never a photo, body or place.",
                color = EsfColors.TextMuted, fontSize = 12.sp,
            )
            Members(club, Friends.idOf(me), now) { m -> scope.launch { c.growth.update { cur -> cur.copy(crew = cur.crew?.let { Clubs.remove(Clubs.fresh(it, me, cur, now), m) }) } } }
            TextButton(onClick = { leaving = true }) { Text("Leave the club", color = EsfColors.Loss) }
            Text("Each phone signs its own line, so nobody can change the others. Nobody checks what the lines say. It never changes your Elo or your ranks.", color = EsfColors.TextMuted, fontSize = 12.sp)
        }
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Leave ${club?.name}?") },
        text = { Text("Its board goes from this phone. The others keep your last line until it is two months old. A message from the club lets you back in.") },
        confirmButton = { TextButton(onClick = { leaving = false; said = null; scope.launch { c.growth.update { it.copy(crew = null) } } }) { Text("Leave", color = EsfColors.Loss) } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Stay") } },
    )
}

@Composable
private fun ColumnScope.Start(onPaste: () -> Unit, onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Text("Make a club for your gym, your park or your friends, up to ${Clubs.MAX_MEMBERS} people. You share one board: everyone's trainings this week, a goal together and the weekly challenge. No account needed.", color = EsfColors.TextMuted)
    OutlinedTextField(name, { name = it.take(24) }, label = { Text("Club name") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
    Button(onClick = { onCreate(name) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Create the club") }
    OutlinedButton(onClick = onPaste, modifier = Modifier.fillMaxWidth()) { Text("Paste an invitation") }
}

@Composable
private fun ColumnScope.Together(club: Crew, now: Long) {
    val week = Clubs.week(club, now)
    EsfCard(Modifier.fillMaxWidth()) {
        Text("This week together", color = EsfColors.TextMuted)
        Text("${week.trainings} of ${week.goal} trainings", fontWeight = FontWeight.Black, fontSize = 24.sp, lineHeight = 30.sp, color = if (week.reached) EsfColors.Win else EsfColors.Accent)
        LinearProgressIndicator(
            progress = { if (week.goal == 0) 0f else (week.trainings.toFloat() / week.goal).coerceAtMost(1f) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), color = if (week.reached) EsfColors.Win else EsfColors.Accent,
        )
        Text(if (week.reached) "Goal reached. Well done, all of you." else "${Clubs.GOAL_EACH} for each member who sent something in the last two weeks.", color = EsfColors.TextMuted, fontSize = 13.sp)
    }
    val challenge = Weekly.current(now)
    SectionHeader("This week · ${challenge.title}")
    if (week.ranking.isEmpty()) Text("Nobody has a result yet. Be the first: Hub, this week's challenge.", color = EsfColors.TextMuted)
    week.ranking.forEach { m -> RankingLine("${week.ranking.count { it.weeklyScore > m.weeklyScore } + 1}", m.name, "${m.weeklyScore} ${challenge.unit}") }
}

@Composable
private fun ColumnScope.Members(club: Crew, mine: String, now: Long, onRemove: (CrewMember) -> Unit) {
    var removing by remember { mutableStateOf<CrewMember?>(null) }
    val week = Weekly.current(now).week
    SectionHeader("Members (${club.members.size})")
    club.members.sortedWith(compareByDescending<CrewMember> { if (it.week == week) it.trainings else 0 }.thenByDescending { it.sentAtMillis }).forEach { m ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Initial(m.name, m.tier)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (m.id == mine) "${m.name} (you)" else m.name, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        m.id.isEmpty() -> "Added by name. Send them the board, so that they join."
                        m.week != week -> "${m.tier.displayName} · Elo ${m.elo} · last board ${ago(m.sentAtMillis, now)}"
                        else -> "${m.tier.displayName} · Elo ${m.elo} · ${m.trainings} training${if (m.trainings == 1) "" else "s"} this week"
                    },
                    color = EsfColors.TextMuted, fontSize = 13.sp,
                )
            }
            if (m.id != mine) TextButton(onClick = { removing = m }) { Text("Remove", color = EsfColors.Loss) }
        }
    }
    removing?.let { m ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${m.name}?") },
            text = { Text("They go from the board on this phone and don't come back with the next one. The other members decide on their own phones.") },
            confirmButton = { TextButton(onClick = { onRemove(m); removing = null }) { Text("Remove", color = EsfColors.Loss) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Keep") } },
        )
    }
}
