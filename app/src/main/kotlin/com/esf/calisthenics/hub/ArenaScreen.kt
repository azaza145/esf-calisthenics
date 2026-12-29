package com.esf.calisthenics.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.esf.calisthenics.core.avatar3d.MoveDemo
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.KeepScreenOn
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.challenge.LiveChallengePanel
import com.esf.calisthenics.core.designsystem.challenge.LiveResult
import com.esf.calisthenics.core.designsystem.challenge.SimulatorPanel
import com.esf.calisthenics.core.designsystem.challenge.sensorNow
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.arena.Arena
import com.esf.calisthenics.core.domain.arena.ArenaPoints
import com.esf.calisthenics.core.domain.arena.Scanned
import com.esf.calisthenics.core.domain.arena.Seals
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.challenge.CountBy
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.Tempo
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseFilter
import com.esf.calisthenics.core.domain.training.Mobility
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.usecase.Verification
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Match
import com.esf.calisthenics.core.model.MatchResult
import com.esf.calisthenics.core.model.MatchSet
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.SetVerdict
import com.esf.calisthenics.feature.assessment.CameraVerifiedPanel
import com.esf.calisthenics.feature.assessment.PoseModel
import com.esf.calisthenics.feature.assessment.QrScanner
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ArenaPage { LIST, CREATE, MATCH, SCAN_ANY, SCAN_ATHLETE, SCAN_JUDGE, JUDGE_KEY, TURN, RESULT, PROOF, LOG }

private fun moment(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))
private fun move(id: String): Exercise? = ExerciseCatalog.find(id)

/**
 * Matches with a judge: athletes come with their passport, one phone counts, the judge decides with reasons that stay in the log,
 * and each athlete takes home a signed result. All of it between phones, without a server.
 */
@Composable
fun ArenaScreen(c: AppContainer, onPro: () -> Unit, onPassport: () -> Unit, onBack: () -> Unit) {
    val me = athleteOf(c) ?: return
    val g = growthOf(c)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var page by rememberSaveable { mutableStateOf(ArenaPage.LIST) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    // The athlete whose turn or result it is, or the judge the key is for.
    var who by rememberSaveable { mutableStateOf("") }
    val m = g.matches.firstOrNull { it.id == openId }
    val tools = unlocked(c, g, ProFeature.ORGANIZER)
    fun change(f: (Match, Long) -> Match) { val id = openId; val at = c.clock.nowMillis(); scope.launch { c.growth.update { s -> s.matches.firstOrNull { it.id == id }?.let { Arena.save(s, f(it, at)) } ?: s } } }
    fun up() {
        when (page) {
            ArenaPage.LIST -> onBack()
            ArenaPage.CREATE, ArenaPage.MATCH, ArenaPage.SCAN_ANY, ArenaPage.PROOF -> { page = ArenaPage.LIST; openId = null }
            else -> page = ArenaPage.MATCH
        }
    }
    BackHandler(enabled = page != ArenaPage.LIST) { up() }
    when {
        page == ArenaPage.CREATE -> Screen("New match", "Matches", ::up) {
            Create(c, me) { made -> scope.launch { c.growth.update { Arena.save(it, made) }; openId = made.id; page = ArenaPage.MATCH } }
        }
        page == ArenaPage.SCAN_ANY -> Screen("Scan a code", "Passport, judge key or result", ::up) {
            var seen by remember { mutableStateOf<Scanned.PassportOf?>(null) }
            seen?.let { PassportSeen(it, Seals.knownAs(g, it)) }
            Scan(c) { s ->
                when (s) {
                    is Scanned.PassportOf -> { seen = s; c.growth.update { Seals.remember(it, s) }; null }
                    is Scanned.JudgeAccess -> { c.growth.update { Seals.accept(it, s, me) }; openId = s.match.id; page = ArenaPage.MATCH; null }
                    is Scanned.ResultOf -> {
                        val key = withContext(Dispatchers.Default) { c.phoneKey.public }
                        var mine = false
                        c.growth.update { old -> Seals.keep(old, me, s, key)?.also { mine = true } ?: old }
                        if (mine) { page = ArenaPage.LIST; null } else "This result belongs to ${s.name}, passport ${s.number}. It is real, but not yours."
                    }
                    is Scanned.Refused -> s.why
                }
            }
        }
        page == ArenaPage.PROOF -> g.matchResults.firstOrNull { "${it.matchId}${it.key}" == who }?.let { r ->
            Screen("#${r.rank} · ${r.match}", "Signed result", ::up) {
                ResultCard(r)
                CodeToShow(r.token, "Your signed result of ${r.match}", "My result in ${r.match}: ${r.points} points, rank ${r.rank} of ${r.of}. Check it in the ESF app, Hub, Matches, Scan a code:") { r.token }
            }
        } ?: LaunchedEffect(Unit) { page = ArenaPage.LIST }
        page == ArenaPage.LIST || m == null -> Screen("Matches", "Compete with a judge", onBack) {
            Overview(g, onCreate = { page = ArenaPage.CREATE }, onScan = { page = ArenaPage.SCAN_ANY }, onPassport = onPassport, onOpen = { openId = it; page = ArenaPage.MATCH }, onProof = { who = "${it.matchId}${it.key}"; page = ArenaPage.PROOF })
        }
        page == ArenaPage.SCAN_ATHLETE -> Screen("Add an athlete", m.name, ::up) {
            var added by remember { mutableStateOf<Scanned.PassportOf?>(null) }
            Text("Ask for their passport code: Hub, Athlete passport, Show my code.", color = EsfColors.TextMuted)
            added?.let { PassportSeen(it, true); Text("${it.name} is in the match. Scan the next one, or go back.", color = EsfColors.Win, fontWeight = FontWeight.Bold) }
            Scan(c) { s ->
                when {
                    s is Scanned.Refused -> s.why
                    s !is Scanned.PassportOf -> "This is not a passport."
                    !Seals.knownAs(g, s) -> "Passport ${s.number} came from another phone before. If ${s.name} has a new phone, add them by name."
                    m.players.any { it.id == s.number } -> "${s.name} is already in the match."
                    else -> { c.growth.update { Seals.remember(it, s) }; change { x, at -> Arena.join(x, s.name, s.number, s.key, s.tier, at) }; added = s; null }
                }
            }
        }
        page == ArenaPage.SCAN_JUDGE -> Screen("Another judge", m.name, ::up) {
            Text("Scan the judge's passport. You then get a key that lets only their phone judge this match, for 7 days, with these rules.", color = EsfColors.TextMuted)
            Scan(c) { s ->
                when (s) {
                    is Scanned.PassportOf -> { who = "${s.key} ${s.name}"; page = ArenaPage.JUDGE_KEY; null }
                    is Scanned.Refused -> s.why
                    else -> "This is not a passport."
                }
            }
        }
        page == ArenaPage.JUDGE_KEY -> Screen("Key for ${who.substringAfter(' ')}", m.name, ::up) {
            Text("They open Hub, Matches, Scan a code. The match then runs on their phone, and their results carry your permission.", color = EsfColors.TextMuted, modifier = Modifier.padding(bottom = 8.dp))
            CodeToShow(who, "Judge key", "You can judge ${m.name}. Copy this message, then open the ESF app, Hub, Matches, Scan a code, Paste:") { c.seals.access(m, who.substringBefore(' '), c.clock.nowMillis()) }
        }
        page == ArenaPage.TURN -> {
            val p = m.players.firstOrNull { it.id == who }
            if (p == null) LaunchedEffect(Unit) { page = ArenaPage.MATCH }
            else Screen(p.name, m.name, ::up) { Turn(c, me, m, p.id, onCount = { x, n, from, to, how, kg -> change { old, _ -> Arena.count(old, p.id, x, n, from, to, how, kg) } }, onDone = ::up) }
        }
        page == ArenaPage.RESULT -> m.players.firstOrNull { it.id == who }?.let { p ->
            Screen("Result of ${p.name}", m.name, ::up) {
                Text("${p.name} scans it in Hub, Matches, Scan a code. It goes into their passport.", color = EsfColors.TextMuted, modifier = Modifier.padding(bottom = 8.dp))
                CodeToShow(who, "Signed result of ${p.name}", "Your result in ${m.name}. Copy this message, then open the ESF app, Hub, Matches, Scan a code, Paste:") { c.seals.result(m, p.id) }
            }
        } ?: LaunchedEffect(Unit) { page = ArenaPage.MATCH }
        page == ArenaPage.LOG -> Screen("Every decision", m.name, ::up) {
            val intact = remember(m.log) { Arena.intact(m) }
            Text(if (intact) "✓ The log is complete. Each line seals the one before it." else "⚠ This log was changed afterwards.", color = if (intact) EsfColors.Win else EsfColors.Loss, fontWeight = FontWeight.Bold)
            m.log.forEach { l ->
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text("${moment(l.atMillis)} · ${l.by}", color = EsfColors.TextMuted, fontSize = 12.sp)
                    Text(l.text)
                }
            }
        }
        else -> Screen(m.name, "Judge: ${m.judge}", ::up) {
            MatchPage(
                m, tools, ::change,
                onScan = { page = ArenaPage.SCAN_ATHLETE }, onJudge = { if (tools) page = ArenaPage.SCAN_JUDGE else onPro() }, onLog = { page = ArenaPage.LOG },
                onCall = { who = it; page = ArenaPage.TURN }, onResult = { who = it; page = ArenaPage.RESULT },
                onReport = { if (tools) sendText(context, Arena.report(m, ::moment)) else onPro() },
                onDelete = { up(); scope.launch { c.growth.update { Arena.remove(it, m.id) } } },
            )
        }
    }
}

@Composable
private fun ColumnScope.Overview(g: GrowthState, onCreate: () -> Unit, onScan: () -> Unit, onPassport: () -> Unit, onOpen: (String) -> Unit, onProof: (MatchResult) -> Unit) {
    Text("One phone counts, a judge decides, and the points follow open rules. Your Elo doesn't change here.", color = EsfColors.TextMuted)
    Button(onClick = onCreate, Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 54.dp)) { Text("Create a match", fontWeight = FontWeight.Black) }
    OutlinedButton(onClick = onScan, Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp)) { Text("Scan a code") }
    OutlinedButton(onClick = onPassport, Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp)) { Text("Show my passport") }
    if (g.matches.isNotEmpty()) SectionHeader("On this phone")
    g.matches.forEach { m ->
        val first = Arena.ranking(m).firstOrNull()?.takeIf { it.points > 0 }
        HubTile("⚔ ${m.name}", "${m.players.size} athlete${if (m.players.size == 1) "" else "s"} · " + (if (m.closedAtMillis != null) "closed" else "open") + first?.let { " · first: ${it.player.name}, ${it.points}" }.orEmpty(), EsfColors.Sakura) { onOpen(m.id) }
    }
    if (g.matchResults.isNotEmpty()) SectionHeader("Your results")
    g.matchResults.forEach { r -> HubTile("#${r.rank} of ${r.of} · ${r.match}", "${r.points} points · judged by ${if (r.own) "your own phone" else r.judge}", if (r.proves && r.rank == 1) EsfColors.Gold else EsfColors.Cyan) { onProof(r) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Create(c: AppContainer, me: Athlete, onMade: (Match) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var same by rememberSaveable { mutableStateOf(true) }
    var moves by rememberSaveable { mutableStateOf(listOf<String>()) }
    var sets by rememberSaveable { mutableIntStateOf(3) }
    var rest by rememberSaveable { mutableIntStateOf(60) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    if (picking) { MovePicker(me, onBack = { picking = false }) { moves = moves + it; picking = false }; return }
    OutlinedTextField(name, { name = it.take(Arena.MAX_NAME) }, label = { Text("Match name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    SectionHeader("Exercises")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(same, { same = true }, label = { Text("The same for everyone") })
        FilterChip(!same, { same = false }, label = { Text("Each athlete chooses") })
    }
    if (same) {
        moves.forEachIndexed { i, id -> move(id)?.let { x -> SetLine(i, x) { TextButton(onClick = { moves = moves.filterIndexed { j, _ -> j != i } }) { Text("Remove", color = EsfColors.Loss) } } } }
        if (moves.size < Arena.MAX_SETS) OutlinedButton(onClick = { picking = true }, Modifier.fillMaxWidth()) { Text("+ Set ${moves.size + 1}") }
        Text("One line is one set. Add an exercise twice for two sets of it.", color = EsfColors.TextMuted, fontSize = 12.sp)
    } else Stepper("Sets for each athlete", sets, 1..Arena.MAX_SETS) { sets = it }
    SectionHeader("Rest that costs nothing")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Arena.RESTS.forEach { r -> FilterChip(rest == r, { rest = r }, label = { Text("$r s") }) } }
    HowPoints()
    problem?.let { Text(it, color = EsfColors.Loss) }
    Button(
        onClick = {
            scope.launch {
                val key = withContext(Dispatchers.Default) { runCatching { c.phoneKey.public }.getOrNull() }
                if (key == null) problem = "This phone can't sign results, so it can't run a match."
                else onMade(Arena.create(name, me.name, key, same, moves, sets, rest, c.clock.nowMillis()))
            }
        },
        enabled = name.isNotBlank() && (!same || moves.isNotEmpty()), modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 54.dp),
    ) { Text("Create match", fontWeight = FontWeight.Black) }
}

@Composable
private fun SetLine(i: Int, x: Exercise, action: (@Composable () -> Unit)? = null) = Line("${i + 1}", x.name, ArenaPoints.worthText(x), action = action)

/** A line of a list with its buttons under it, so that a long name keeps its room on a small phone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Line(rank: String, name: String, score: String, big: Boolean = false, action: (@Composable () -> Unit)? = null) = Column(Modifier.fillMaxWidth()) {
    RankingLine(rank, name, score, big)
    if (action != null) FlowRow(Modifier.padding(start = 20.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { action() }
}

/** The rules in the open, on every page where points are made. */
@Composable
private fun HowPoints() {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = !open }) { Text(if (open) "Hide the rules" else "How points work", color = EsfColors.Accent) }
    if (open) EsfCard(Modifier.fillMaxWidth()) {
        listOf(
            "Difficulty: one rep is worth 1, 2, 4 or 7 points by level, half more for a skill, more with added weight. For a hold it is 3 seconds.",
            "Judge: technique 100, 90 or 70 %, range 100 or 80 %.",
            "Chaining: another exercise within ${ArenaPoints.CHAIN_SECONDS} seconds gives 10 % more for each set in a row, up to 50 %.",
            "Rest: longer than allowed costs 1 % for every 3 seconds, never more than half.",
            "The judge can add or take off points, reject or correct the count, always with a reason. Everybody can read it in the log.",
            "Nothing anybody pays changes a point.",
        ).forEach { Text("• $it", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Stepper(label: String, value: Int, range: IntRange, step: Int = 1, text: (Int) -> String = { "$it" }, onValue: (Int) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.align(Alignment.CenterVertically))
        OutlinedButton(onClick = { onValue((value - step).coerceIn(range)) }, enabled = value > range.first) { Text("−") }
        Text(text(value), Modifier.align(Alignment.CenterVertically).widthIn(min = 32.dp), fontWeight = FontWeight.Black)
        OutlinedButton(onClick = { onValue((value + step).coerceIn(range)) }, enabled = value < range.last) { Text("+") }
    }
}

/** Search, look how it is done, choose. */
@Composable
private fun ColumnScope.MovePicker(me: Athlete, onBack: () -> Unit, onPick: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var seen by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler { if (seen != null) seen = null else onBack() }
    val x = seen?.let { move(it) }
    if (x != null) {
        Text(x.name, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Black)
        MoveDemo(remember(me) { AvatarEngine.forAthlete(me) }, x, Modifier.fillMaxWidth().height(shareOfHeight(0.4f, 160.dp, 340.dp)))
        Text(x.cue, color = EsfColors.TextMuted)
        Text("${x.level.displayName} · ${ArenaPoints.worthText(x)}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
        Button(onClick = { onPick(x.id) }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Choose this exercise", fontWeight = FontWeight.Bold) }
        TextButton(onClick = { seen = null }) { Text("Another one") }
        return
    }
    OutlinedTextField(query, { query = it.take(40) }, label = { Text("Search a move or a muscle") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    val found = remember(query) { ExerciseCatalog.filter(ExerciseCatalog.builtIn, ExerciseFilter(query)).filterNot { Mobility.has(it.id) } }
    found.take(SHOWN).forEach { HubTile(it.name, "${it.level.displayName} · ${ArenaPoints.worthText(it)}", EsfColors.Cyan) { seen = it.id } }
    if (found.size > SHOWN) Text("${found.size - SHOWN} more. Type a name to find them.", color = EsfColors.TextMuted)
    if (found.isEmpty()) Text("Nothing found.", color = EsfColors.TextMuted)
    TextButton(onClick = onBack) { Text("Cancel") }
}

private const val SHOWN = 12

/** Reads codes with the camera or out of a copied message. [onRead] says what is wrong, or null when it has used the code. */
@Composable
private fun ColumnScope.Scan(c: AppContainer, onRead: suspend (Scanned) -> String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<String?>(null) }
    fun take(text: String) { scope.launch { problem = null; problem = onRead(withContext(Dispatchers.Default) { c.seals.read(text, c.clock.nowMillis()) }) } }
    problem?.let { Text(it, color = EsfColors.Loss, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp)) }
    QrScanner(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(shareOfHeight(0.45f, 200.dp, 480.dp)).clip(RoundedCornerShape(18.dp)), ::take)
    OutlinedButton(onClick = { take(copiedText(context)) }, Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp)) { Text("Paste a code I copied") }
}

@Composable
private fun PassportSeen(p: Scanned.PassportOf, known: Boolean) = EsfCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    LineText(p.name, fontSize = 24.sp, fontWeight = FontWeight.Black, color = EsfColors.Accent)
    Text("${p.number} · ${p.tier.displayName} · Elo ${p.elo}")
    Text(if (p.verified) "Level verified on their phone" else "Level not verified", color = EsfColors.TextMuted)
    Text("${p.matches} judged match${if (p.matches == 1) "" else "es"} · ${p.wins} won", color = EsfColors.TextMuted)
    if (known) Text("✓ Signed by their phone, not changed since.", color = EsfColors.Win) else Text("⚠ This number came from another phone before. Ask who it is.", color = EsfColors.Loss, fontWeight = FontWeight.Bold)
}

@Composable
private fun ResultCard(r: MatchResult) = EsfCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
    Text("${r.points} points · rank ${r.rank} of ${r.of}", fontWeight = FontWeight.Black, fontSize = 18.sp)
    Text("${moment(r.atMillis)} · judged by ${if (r.own) "your own phone, so it gives no stamp" else r.judge}", color = EsfColors.TextMuted)
    r.sets.forEach { s ->
        val f = s.split(':'); val x = move(f[0])
        if (x != null && f.size >= 3) Text("${x.name}: ${f[1]} ${x.unit.short}${f.getOrNull(3)?.toDoubleOrNull()?.let { " with ${GearFit.kg(it)}" }.orEmpty()} · ${f[2]} points")
    }
}

// --- one match -----------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.MatchPage(
    m: Match, tools: Boolean, change: ((Match, Long) -> Match) -> Unit, onScan: () -> Unit, onJudge: () -> Unit, onLog: () -> Unit,
    onCall: (String) -> Unit, onResult: (String) -> Unit, onReport: () -> Unit, onDelete: () -> Unit,
) {
    val open = m.closedAtMillis == null
    var name by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (!open) Text("🏁 This match is closed. Nothing in it can change any more.", fontWeight = FontWeight.Bold)
    Text(Arena.rules(m).replaceFirstChar { it.uppercase() } + ".", color = EsfColors.TextMuted)
    HowPoints()

    val waiting = m.done.filter { it.verdict == SetVerdict.WAITING }
    if (waiting.isNotEmpty()) SectionHeader("To decide (${waiting.size})")
    waiting.forEach { s -> key(s.id) { Decide(m, s, change) {} } }

    if (open) {
        SectionHeader("Whose turn")
        if (m.players.isEmpty()) Text("Add the athletes first.", color = EsfColors.TextMuted)
        m.players.forEach { p ->
            val n = Arena.of(m, p.id).size; val of = Arena.setsEach(m)
            Line(if (n >= of) "✓" else "$n/$of", p.name, if (p.number != null) "passport ✓" else "by name") {
                if (n < of) TextButton(onClick = { onCall(p.id) }) { Text("Call ${p.name}", color = EsfColors.Accent) }
                if (n == 0) TextButton(onClick = { change { x, at -> Arena.leave(x, p.id, at) } }) { Text("Remove", color = EsfColors.Loss) }
            }
        }
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onScan, Modifier.heightIn(min = 48.dp)) { Text("Scan a passport") }
            OutlinedButton(onClick = onJudge, Modifier.heightIn(min = 48.dp)) { Text("Somebody else judges" + if (tools) "" else " ★") }
        }
        OutlinedTextField(name, { name = it.take(24) }, label = { Text("Or a name, without the app") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (name.isNotBlank()) OutlinedButton(onClick = { val n = name; change { x, at -> Arena.join(x, n, now = at) }; name = "" }) { Text("Add") }
    }

    SectionHeader("Ranking")
    val ranking = Arena.ranking(m)
    if (ranking.isEmpty()) Text("Nobody yet.", color = EsfColors.TextMuted)
    ranking.forEach { p ->
        Line(if (!open && p.rank == 1) "🏆" else "${p.rank}", p.player.name, "${p.points} points", big = true) {
            if (!open && p.player.number != null) TextButton(onClick = { onResult(p.player.id) }) { Text("Give result", color = EsfColors.Accent) }
        }
        Arena.of(m, p.player.id).filter { it.verdict != SetVerdict.WAITING }.forEach { s ->
            key(s.id) {
                if (editing == s.id && open) Decide(m, s, change) { editing = null }
                else Decided(m, s) { if (open) TextButton(onClick = { editing = s.id }) { Text("Change", color = EsfColors.TextMuted) } }
            }
        }
    }
    if (open && m.done.isNotEmpty()) {
        val block = Arena.open(m)
        if (!Arena.finished(m) && block == null) Text("Not everyone has done all their sets. Closing now counts what is done.", color = EsfColors.TextMuted)
        block?.let { Text(it, color = EsfColors.TextMuted) }
        Button(onClick = { change { x, at -> Arena.close(x, at) } }, enabled = block == null, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp)) { Text("Close the match", fontWeight = FontWeight.Black) }
    }
    SectionHeader("History")
    OutlinedButton(onClick = onLog, Modifier.fillMaxWidth()) { Text("Every decision (${m.log.size})") }
    OutlinedButton(onClick = onReport, Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Send the full report" + if (tools) "" else " ★") }
    TextButton(onClick = { if (deleting) onDelete() else deleting = true }) { Text(if (deleting) "Tap again to delete it for good" else "Delete this match", color = EsfColors.Loss) }
}

private fun what(s: MatchSet): String = move(s.exercise)?.let { x -> "${s.amount} ${x.unit.short} · ${x.name}${if (s.loadKg > 0) " + ${GearFit.kg(s.loadKg)}" else ""}" } ?: s.exercise

@Composable
private fun Decided(m: Match, s: MatchSet, action: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 32.dp, bottom = 6.dp)) {
        Text(what(s))
        if (s.verdict == SetVerdict.REJECTED) Text("Rejected: ${s.reason}", color = EsfColors.Loss, fontSize = 13.sp)
        else Text(Arena.breakdown(m, s).lines.joinToString(" · ") { "${it.label} ${if (it.points > 0) "+" else ""}${it.points}" }, color = EsfColors.TextMuted, fontSize = 13.sp)
        action()
    }
}

/** The judge's marks for one set, with what they do to the points before anything is decided. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Decide(m: Match, s: MatchSet, change: ((Match, Long) -> Match) -> Unit, onDone: () -> Unit) {
    var technique by rememberSaveable { mutableIntStateOf(s.technique) }
    var range by rememberSaveable { mutableIntStateOf(s.range) }
    var adjust by rememberSaveable { mutableIntStateOf(s.adjust) }
    var amount by rememberSaveable(s.amount) { mutableIntStateOf(s.amount) }
    var reason by rememberSaveable { mutableStateOf("") }
    var more by rememberSaveable { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val mine = Arena.of(m, s.player)
    val seen = s.copy(technique = technique, range = range, adjust = adjust, reason = reason.ifBlank { "your reason" })
    fun say(v: SetVerdict) {
        val plus = if (v == SetVerdict.APPROVED) adjust else 0
        problem = Arena.problem(m, s, v, technique, range, plus, reason)
        if (problem == null) { change { x, at -> Arena.decide(x, s.id, v, technique, range, plus, reason, at) }; onDone() }
    }
    EsfCard(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("${m.players.firstOrNull { it.id == s.player }?.name} · set ${mine.indexOfFirst { it.id == s.id } + 1}", color = EsfColors.Accent, fontWeight = FontWeight.Black)
        Text(what(s), fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black)
        Text("Counted by ${s.counted.lowercase()}", color = EsfColors.TextMuted, fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { ArenaPoints.TECHNIQUE.forEach { (p, t) -> FilterChip(technique == p, { technique = p }, label = { Text(t) }) } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { ArenaPoints.RANGE.forEach { (p, t) -> FilterChip(range == p, { range = p }, label = { Text(t) }) } }
        val points = ArenaPoints.of(m, seen, mine.takeWhile { it.id != s.id })
        points.lines.forEach { Text("${it.label}: ${if (it.points > 0) "+" else ""}${it.points}", fontSize = 13.sp, color = EsfColors.TextMuted) }
        if (more) {
            val most = ArenaPoints.mostAdjust(m, seen, mine.takeWhile { it.id != s.id })
            Stepper("Points", adjust, -most..most, text = { if (it > 0) "+$it" else "$it" }) { adjust = it }
            Stepper("Real count", amount, 0..999) { amount = it }
        } else TextButton(onClick = { more = true }) { Text("Change points or count", color = EsfColors.Cyan) }
        OutlinedTextField(reason, { reason = it.take(Arena.MAX_REASON) }, label = { Text("Reason") }, modifier = Modifier.fillMaxWidth())
        problem?.let { Text(it, color = EsfColors.Loss, fontWeight = FontWeight.Bold) }
        val needs = "Say why, so that everybody can read it."
        if (amount != s.amount) Button(onClick = {
            if (Arena.recount(m, s.id, amount, reason, 0) == m) problem = needs else { change { x, at -> Arena.recount(x, s.id, amount, reason, at) }; reason = "" }
        }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Set the count to $amount") }
        else FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { say(SetVerdict.APPROVED) }, Modifier.heightIn(min = 48.dp)) { Text("Approve · ${points.total}", fontWeight = FontWeight.Black) }
            OutlinedButton(onClick = { say(SetVerdict.REJECTED) }, Modifier.heightIn(min = 48.dp)) { Text("Reject", color = EsfColors.Loss) }
            if (mine.last().id == s.id) TextButton(onClick = { if (Arena.again(m, s.id, reason, 0) == m) problem = needs else { change { x, at -> Arena.again(x, s.id, reason, at) }; onDone() } }) { Text("Do it again") }
        }
    }
}

// --- an athlete's turn ---------------------------------------------------------------------------

/** All the sets of one athlete, one after the other, so that chaining and rest are real. Every set is kept as soon as it is counted. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Turn(c: AppContainer, me: Athlete, m: Match, player: String, onCount: (String, Int, Long, Long, String, Double) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val done = Arena.of(m, player)
    val all = Arena.setsEach(m)
    var plan by rememberSaveable { mutableStateOf(if (m.sameMoves) m.moves else done.map { it.exercise }) }
    var loads by rememberSaveable { mutableStateOf(List(Arena.MAX_SETS) { 0 }) }
    var ready by rememberSaveable { mutableStateOf(false) }
    KeepScreenOn()
    if (done.size >= all) {
        Text("All $all sets are done. Now the judge decides.", fontWeight = FontWeight.Bold)
        Button(onClick = onDone, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 54.dp)) { Text("To the decisions", fontWeight = FontWeight.Black) }
        return
    }
    if (!ready) {
        if (plan.size < all) {
            Text("Choose set ${plan.size + 1} of $all", fontWeight = FontWeight.Bold)
            key(plan.size) { MovePicker(me, onBack = onDone) { plan = plan + it } }
            return
        }
        plan.forEachIndexed { i, id ->
            val x = move(id) ?: return@forEachIndexed
            SetLine(i, x)
            if (x.weighted && i >= done.size) Stepper("Added weight", loads[i], 0..80, text = { GearFit.kg(it * 2.5) }) { v -> loads = loads.mapIndexed { j, o -> if (j == i) v else o } }
        }
        Text("The sets follow each other. Another exercise within ${ArenaPoints.CHAIN_SECONDS} s earns more, a rest over ${m.restSeconds} s costs points.", color = EsfColors.TextMuted, modifier = Modifier.padding(vertical = 8.dp))
        Button(onClick = { ready = true }, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { Text("Start", fontWeight = FontWeight.Black) }
        if (!m.sameMoves && done.isEmpty()) TextButton(onClick = { plan = emptyList() }) { Text("Choose again") }
        return
    }
    val i = done.size
    val x = move(plan[i]) ?: return
    val count = WorkoutCounting.plan(x)
    val camera = remember { PoseModel.installed(context) }
    val who = m.players.firstOrNull { it.id == player }
    // Android asked the owner of the phone. Everybody else is asked here, before the camera looks at them. Null: not asked yet.
    val own = who?.number != null && who.number == Passports.number(me.id)
    var mayFilm by rememberSaveable { mutableStateOf(if (own) true else null) }
    var last by rememberSaveable { mutableStateOf<SensorMode?>(SensorMode.CAMERA) }
    val mode = WorkoutCounting.startMode(count, last, camera && mayFilm != false)
    // One leg at a time: the first side's count and when it began.
    var first by rememberSaveable(i) { mutableIntStateOf(-1) }
    var began by rememberSaveable(i) { mutableLongStateOf(0L) }
    fun counted(r: LiveResult) {
        val now = c.clock.nowMillis(); val sensor = sensorNow()
        val reps = r.events.filter { it.counted }
        val end = reps.lastOrNull()?.let { now - (sensor - it.atMs) } ?: now
        val start = reps.firstOrNull()?.let { now - (sensor - it.atMs) } ?: (now - if (x.unit == MeasureUnit.SECONDS) r.value.toLong() * 1000 else 0)
        if (count.perSide && first < 0) { first = r.value.toInt(); began = start; return }
        val amount = if (count.perSide) minOf(first, r.value.toInt()) else r.value.toInt()
        val how = (CountBy.of(r.mode)?.title ?: r.mode.title) + (if (r.simulated) " (simulated)" else "") + r.trust.note?.let { ", $it" }.orEmpty()
        onCount(x.id, amount, if (count.perSide) began else start, end, how, if (x.weighted) loads[i] * 2.5 else 0.0)
    }
    Text("SET ${i + 1} OF $all${if (!count.perSide) "" else if (first < 0) " · LEFT SIDE" else " · RIGHT SIDE"}", color = EsfColors.Accent, fontWeight = FontWeight.Black)
    Text(x.name, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Black)
    Text(x.cue, color = EsfColors.TextMuted)
    done.lastOrNull()?.let { RestClock(c, it, m.restSeconds, chains = it.exercise != x.id) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        count.modes.forEach { o -> FilterChip(o == mode, { last = o; if (o == SensorMode.CAMERA && mayFilm == false) mayFilm = null }, enabled = o != SensorMode.CAMERA || camera, label = { Text(o.title) }) }
    }
    if (count.byRhythm(mode)) Text("Counted by its rhythm, give or take 1. The judge can correct it.", color = EsfColors.TextMuted, fontSize = 13.sp)
    if (mode == SensorMode.CAMERA && mayFilm == null) {
        AskForTheCamera(who?.name.orEmpty(), { mayFilm = true }, { mayFilm = false }, no = "No, count another way", note = "You can change it at any time. A result counts the same, whatever counted it.")
        return
    }
    val id = "match-${m.id}-$player-$i-$first-$mode"
    val pose = count.pose
    key(id) {
        if (mode == SensorMode.CAMERA && pose != null) CameraVerifiedPanel(id, pose, null, null, ::counted, { last = null }, count.perCycle)
        else LiveChallengePanel(
            key = id, rule = count.rule, mode = mode, tempo = Tempo(), isHold = x.unit == MeasureUnit.SECONDS, unitShort = x.unit.short, cap = null, countdownSeconds = null,
            hint = null, logger = null, onDone = ::counted, idleEndSeconds = Verification.IDLE_END_SECONDS, perCycle = count.perCycle, onMode = { last = it },
        )
    }
    if (mode == SensorMode.CAMERA && !own) TextButton(onClick = { mayFilm = false }) { Text("${who?.name.orEmpty()} doesn't want the camera any more", color = EsfColors.TextMuted) }
    SimulatorPanel(mode, Modifier.padding(top = 12.dp))
}

@Composable
private fun RestClock(c: AppContainer, last: MatchSet, allowed: Int, chains: Boolean) {
    var now by remember { mutableLongStateOf(c.clock.nowMillis()) }
    LaunchedEffect(last.id) { while (true) { now = c.clock.nowMillis(); delay(500) } }
    val s = ((now - last.endedAtMillis) / 1000).coerceAtLeast(0)
    val (text, color) = when {
        chains && s <= ArenaPoints.CHAIN_SECONDS -> "chain it now for 10 % more" to EsfColors.Win
        s <= allowed -> "free until $allowed s" to EsfColors.TextMuted
        else -> "points are going down" to EsfColors.Loss
    }
    Text("${last.amount} counted · rest $s s, $text", color = color, fontWeight = FontWeight.Bold)
}
