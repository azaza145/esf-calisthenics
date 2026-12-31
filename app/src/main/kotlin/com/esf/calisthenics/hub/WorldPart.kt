package com.esf.calisthenics.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.growth.RealBoard
import com.esf.calisthenics.core.domain.growth.RealBoard.Proof
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.launch

/** The worldwide board: everybody may look, joining is a choice, and every result needs a judge with an account of their own. */
@Composable
internal fun ColumnScope.WorldPart(c: AppContainer, me: Athlete, g: GrowthState, now: Long) {
    val scope = rememberCoroutineScope()
    var mine by rememberSaveable { mutableStateOf(false) }
    var turn by remember { mutableIntStateOf(0) }
    var joined by remember { mutableStateOf(c.world.joined()) }
    var lines by remember { mutableStateOf<List<WorldLine>?>(null) }
    var sent by remember { mutableStateOf<List<WorldSent>>(emptyList()) }
    var said by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(mine, turn) {
        busy = true
        try {
            if (joined) sent = c.world.send(g.matchResults)
            lines = c.world.board(if (mine) me.tier else null)
        } catch (e: WorldProblem) { said = e.message; joined = c.world.joined() }
        busy = false
    }
    fun ask(done: String, work: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { work(); said = done } catch (e: WorldProblem) { said = e.message }
            joined = c.world.joined()
            busy = false
            turn++
        }
    }
    WorldView(
        me.name, me.tier, lines, sent, joined, mine, busy, said, now,
        names = g.matchResults.associate { it.matchId to it.match },
        onMine = { mine = it }, onAgain = { said = null; turn++ },
        onJoin = { name -> ask("You are in. Judged results of the last 14 days are sent by themselves.") { c.world.join(name, me.tier, Passports.number(me.id)) } },
        onLeave = { ask("Your account and your results are deleted from the board.") { c.world.leave(); sent = emptyList() } },
        onReport = { id, why -> ask("Thank you. We will look at it.") { c.world.report(id, why) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.WorldView(
    name: String, tier: Tier, lines: List<WorldLine>?, sent: List<WorldSent>, joined: Boolean, mine: Boolean, busy: Boolean, said: String?, now: Long,
    names: Map<String, String>, onMine: (Boolean) -> Unit, onAgain: () -> Unit, onJoin: (String) -> Unit, onLeave: () -> Unit, onReport: (String, String) -> Unit,
) {
    var asked by remember { mutableStateOf<WorldLine?>(null) }
    var leaving by remember { mutableStateOf(false) }
    Text("🌍 This month, worldwide", fontWeight = FontWeight.Black, fontSize = 18.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 6.dp))
    Text("Your best points in up to five different exercises, judged by somebody else. More matches don't win by themselves, and every month starts at zero.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!mine, { onMine(false) }, label = { Text("Everybody") })
        FilterChip(mine, { onMine(true) }, label = { Text("${tier.displayName} only") })
    }
    said?.let { Text(it, color = EsfColors.Accent, fontSize = 14.sp, modifier = Modifier.padding(vertical = 6.dp)) }
    when {
        lines == null -> Text(if (busy) "Looking…" else "The board could not be read.", color = EsfColors.TextMuted, modifier = Modifier.padding(vertical = 8.dp))
        lines.isEmpty() -> EsfCard(Modifier.fillMaxWidth()) {
            Text("Nobody yet this month", fontWeight = FontWeight.Black, fontSize = 17.sp, lineHeight = 22.sp)
            Text("The first judged match opens the board. Both athletes and the judge need to have joined.", color = EsfColors.TextMuted, fontSize = 14.sp)
        }
        else -> lines.forEach { l ->
            val line = RealBoard.Line(l.name, l.tier, l.score, "${l.score} points · ${l.results} judged result${if (l.results == 1) "" else "s"}", Proof.JUDGED, null, l.me, l.rank)
            BoardRow(line, now, onClick = if (joined && !l.me) ({ asked = l }) else null)
        }
    }
    if (joined && lines?.any { !it.me } == true) Text("Tap an athlete to report them.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    TextButton(onClick = onAgain, enabled = !busy) { Text("Refresh", color = EsfColors.Cyan) }
    if (!joined) JoinCard(name, busy, onJoin) else {
        SectionHeader("Your judged results")
        if (sent.isEmpty()) Text("None yet. Play a match in the Hub, let a judge decide, and scan the result they give you.", color = EsfColors.TextMuted, fontSize = 14.sp)
        sent.forEach { s ->
            Text("${when (s.state) { "COUNTED" -> "✓"; "HELD" -> "⏳"; else -> "✕" }} ${names[s.match] ?: "A match"}", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
            Text(if (s.state == "COUNTED") "Counts on the board." else if (s.state == "HELD") "Waiting. ${s.why.orEmpty()}" else s.why.orEmpty(), color = EsfColors.TextMuted, fontSize = 13.sp)
        }
        TextButton(onClick = { leaving = true }, enabled = !busy) { Text("Leave the board and delete my account", color = EsfColors.Loss) }
    }
    asked?.let { l -> ReportDialog(l.name, { asked = null }) { onReport(l.id, it); asked = null } }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Leave the board?") },
        text = { Text("Your name, your results and your account are deleted from the server at once. This can't be undone. Your training on this phone stays.") },
        confirmButton = { TextButton(onClick = { leaving = false; onLeave() }) { Text("Delete", color = EsfColors.Loss) } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Cancel") } },
    )
}

@Composable
private fun JoinCard(name: String, busy: Boolean, onJoin: (String) -> Unit) {
    var shown by rememberSaveable { mutableStateOf(name.take(24)) }
    var old by rememberSaveable { mutableStateOf(false) }
    EsfCard(Modifier.fillMaxWidth()) {
        Text("Join the board", fontWeight = FontWeight.Black, fontSize = 18.sp, lineHeight = 23.sp)
        Text(
            "Everybody will see the name you choose here, your level, your points and how many judged results you have. The server also keeps your passport number, this phone's public key and who judged you. " +
                "Never your e-mail, age, weight, photo or position. You can leave at any time, and everything is deleted.",
            color = EsfColors.TextMuted, fontSize = 14.sp,
        )
        OutlinedTextField(shown, { shown = it.take(24) }, label = { Text("Name on the board") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Checkbox(old, { old = it })
            Text("I am 16 or older, and my name offends nobody.", fontSize = 14.sp, modifier = Modifier.weight(1f))
        }
        Button(onClick = { onJoin(shown.trim()) }, enabled = old && !busy && shown.trim().length >= 2, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 50.dp)) { Text("Join", fontWeight = FontWeight.Black) }
        Text("No password: this phone is your key. On a new phone you start a new account.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun ReportDialog(name: String, onClose: () -> Unit, onReport: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Report $name?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("We look at every report. $name isn't told who sent it.")
                listOf("The name is offensive", "The result looks made up", "This athlete pretends to be somebody else").forEach { why -> TextButton(onClick = { onReport(why) }) { Text(why) } }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
