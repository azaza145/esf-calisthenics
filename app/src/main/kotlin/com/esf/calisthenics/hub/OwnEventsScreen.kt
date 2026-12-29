package com.esf.calisthenics.hub

import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.KeepScreenOn
import com.esf.calisthenics.core.designsystem.LiveTestPanel
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.isNarrow
import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.events.Sponsors
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.events.WorldMap
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.OwnEvent
import com.esf.calisthenics.core.model.OwnEventResult
import com.esf.calisthenics.feature.assessment.CameraVerifiedPanel
import com.esf.calisthenics.feature.assessment.PoseModel
import com.esf.calisthenics.feature.assessment.poseExerciseFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/** How long an event is still open, in words. */
internal fun timeLeft(e: OwnEvent, now: Long): String {
    val left = e.endsAtMillis - now
    return when {
        left <= 0 -> "Finished"
        left < DAY_MS -> "${left / 3_600_000 + 1} h left"
        else -> "${(left + DAY_MS - 1) / DAY_MS} days left"
    }
}

/** Events the athlete makes for friends or a gym: create, invite by message, compete, and a private ranking for each. */
@Composable
fun OwnEventsScreen(c: AppContainer, onPro: () -> Unit, onBack: () -> Unit) {
    val me = athleteOf(c) ?: return
    val g = growthOf(c)
    var openId by rememberSaveable { mutableStateOf(c.incomingEvent.value) }
    var testing by rememberSaveable { mutableStateOf(false) }
    var judging by rememberSaveable { mutableStateOf(false) }
    var accounts by rememberSaveable { mutableStateOf(false) }
    val event = g.ownEvents.firstOrNull { it.id == openId }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        // Also when a link is opened while this screen is showing.
        c.incomingEvent.collect { id -> if (id != null) { openId = id; testing = false; judging = false; accounts = false; c.incomingEvent.value = null } }
    }
    val up: () -> Unit = { if (testing) testing = false else if (judging) judging = false else if (accounts) accounts = false else openId = null }
    BackHandler(enabled = event != null) { up() }
    if (event == null) Screen("Your events", "Invite and rank your friends", onBack) { EventList(c, me, g.ownEvents) { openId = it } }
    else if (testing) Screen(event.name, event.test.title, up) { Compete(c, me, event) { testing = false } }
    else if (judging && event.mine) JudgeScreen(c, event, onBack = up)
    else if (accounts) Screen("Sponsors", event.name, up) { SponsorAccounts(c, event) }
    else Screen(event.name, "${event.test.title} · by ${event.organizer}", up) { EventDetail(c, me, event, onCompete = { testing = true }, onJudge = { if (unlocked(c, g, ProFeature.ORGANIZER)) judging = true else onPro() }, onAccounts = { accounts = true }, onGone = { openId = null }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.EventList(c: AppContainer, me: Athlete, events: List<OwnEvent>, open: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val now = c.clock.nowMillis()
    var name by rememberSaveable { mutableStateOf("") }
    var test by rememberSaveable { mutableStateOf(AssessmentTest.PUSH_UPS) }
    var days by rememberSaveable { mutableIntStateOf(7) }
    var chat by rememberSaveable { mutableStateOf("") }
    val chosen = rememberSaveable { c.newEventPlace.value.orEmpty() }
    var place by rememberSaveable { mutableStateOf(chosen) }
    androidx.compose.runtime.LaunchedEffect(Unit) { c.newEventPlace.value = null }
    val chatOk = chat.isBlank() || OwnEvents.chatLink(chat) != null
    var problem by remember { mutableStateOf<String?>(null) }

    if (chosen.isNotEmpty()) Text("📍 ${WorldMap.label(chosen)} is filled in under Create an event.", color = EsfColors.Accent, fontWeight = FontWeight.Bold)
    if (events.isNotEmpty()) SectionHeader("Running and finished")
    events.forEach { e ->
        val rank = OwnEvents.rank(e, OwnEvents.who(me))
        HubTile("🏟 ${e.name}", "${Sponsors.label(e)?.let { "$it · " }.orEmpty()}${e.test.title}${if (e.place.isEmpty()) "" else " · 📍 ${WorldMap.label(e.place)}"} · ${timeLeft(e, now)} · ${e.results.size} result${if (e.results.size == 1) "" else "s"}${rank?.let { " · you're #$it" }.orEmpty()}", EsfColors.Cyan) { open(e.id) }
    }
    SectionHeader("Got an invitation?")
    Text("Copy the whole message your friend sent, then paste it here. It also brings new results.", color = EsfColors.TextMuted, fontSize = 13.sp)
    OutlinedButton(onClick = {
        val clip = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
        val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context)?.toString().orEmpty() else ""
        scope.launch {
            when (val said = c.readLink(text)) {
                is LinkSays.Event -> { problem = null; c.takeEvent(said) }
                LinkSays.Changed -> problem = CHANGED_LINK
                else -> problem = "No invitation found in what you copied."
            }
        }
    }, modifier = Modifier.padding(top = 6.dp)) { Text("Paste") }
    problem?.let { Text(it, color = EsfColors.Loss) }

    SectionHeader("Create an event")
    OutlinedTextField(name, { name = it.take(OwnEvents.MAX_NAME) }, label = { Text("Event name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Text("Test", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssessmentTest.entries.forEach { t -> FilterChip(test == t, { test = t }, label = { Text(t.title) }) }
    }
    Text("Open for", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OwnEvents.DAYS.forEach { d -> FilterChip(days == d, { days = d }, label = { Text(if (d == 1) "1 day" else "$d days") }) }
    }
    OutlinedTextField(place, { place = it.take(OwnEvents.MAX_PLACE) }, label = { Text("Place (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
    if (place.isBlank()) Text("A public park or gym, with the city. Never a home address. Empty: everyone does it where they are.", color = EsfColors.TextMuted, fontSize = 12.sp)
    else MapButton("Check it on the map", place)
    OutlinedTextField(chat, { chat = it.take(160) }, label = { Text("Group chat link (optional)") }, singleLine = true, isError = !chatOk, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
    Text(if (chatOk) "From WhatsApp, Telegram or Discord, so that everyone can talk." else "Use an invitation link from WhatsApp, Telegram or Discord.", color = if (chatOk) EsfColors.TextMuted else EsfColors.Loss, fontSize = 12.sp)
    Button(onClick = {
        scope.launch {
            val key = withContext(Dispatchers.Default) { c.links.mine }
            val e = OwnEvents.create(name, test, days, me, c.clock.nowMillis(), chat, place, key)
            c.growth.update { OwnEvents.save(it, e) }; name = ""; chat = ""; place = ""; open(e.id)
        }
    }, enabled = name.isNotBlank() && chatOk, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Create event") }
    Text("Results travel in the messages you send each other, so nothing goes to a server. Your phone signs them: only yours can send the ranking of an event you make. Your Elo doesn't change here.", color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
}

/** One athlete in a ranking. The result goes under the name when there is no room beside it. */
@Composable
internal fun RankingLine(rank: String, name: String, score: String, big: Boolean = false, action: @Composable () -> Unit = {}) {
    // Beside a long text, the name would be one letter wide and the button outside the screen.
    val below = isNarrow() || score.length > 20 || name.length + score.length > 30
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(rank, Modifier.widthIn(min = 32.dp).padding(end = 8.dp), fontWeight = FontWeight.Black, color = EsfColors.Accent, fontSize = if (big) 20.sp else 16.sp)
        Column(Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.Bold)
            if (below) Text(score, color = EsfColors.TextMuted)
        }
        if (!below) Text(score, color = EsfColors.TextMuted)
        action()
    }
}

/** How a result was counted, in a word. */
internal fun how(r: OwnEventResult) = if (r.judged) " · ✓ judged" else if (r.measured) " · ✓ camera" else ""

/** Opens the phone's own map app on [place]. This button never asks where the athlete is. */
@Composable
private fun MapButton(label: String, place: String) {
    val context = LocalContext.current
    var none by remember { mutableStateOf(false) }
    OutlinedButton(onClick = {
        none = !openMap(context, place)
    }, modifier = Modifier.fillMaxWidth()) { Text(label) }
    if (none) Text("No app on this phone can open a map.", color = EsfColors.Loss, fontSize = 13.sp)
}

/** The button to watch the event, and for its organizer the place to say where. The video stays on its own site. */
@Composable
private fun LiveVideo(c: AppContainer, e: OwnEvent, open: Boolean) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var none by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    e.live?.let { link ->
        OutlinedButton(onClick = {
            none = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link))) }.isFailure
        }, modifier = Modifier.fillMaxWidth()) { Text(if (open) "Watch it live" else "Watch the video") }
        if (none) Text("No app on this phone can open the video.", color = EsfColors.Loss, fontSize = 13.sp)
    }
    if (!e.mine) return
    TextButton(onClick = { editing = true }) { Text(if (e.live == null) "Add a live video" else "Change the video link") }
    if (editing) {
        var link by rememberSaveable { mutableStateOf(e.live.orEmpty()) }
        val fine = link.isBlank() || OwnEvents.liveLink(link) != null
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Where can people watch?") },
            text = {
                Column {
                    OutlinedTextField(link, { link = it.take(160) }, label = { Text("Video link") }, singleLine = true, isError = !fine)
                    if (!fine) Text("Use a link from YouTube, Twitch, Instagram, TikTok, Facebook or Kick.", color = EsfColors.Loss, fontSize = 13.sp)
                    Text("Start the live video in that app, then paste its link here and send the ranking again. Ask everyone who will be seen first, and for a child ask a parent.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = { TextButton(onClick = { val l = link; editing = false; scope.launch { c.growth.update { g -> g.ownEvents.firstOrNull { it.id == e.id }?.let { OwnEvents.save(g, OwnEvents.live(it, l)) } ?: g } } }, enabled = fine) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ColumnScope.EventDetail(c: AppContainer, me: Athlete, e: OwnEvent, onCompete: () -> Unit, onJudge: () -> Unit, onAccounts: () -> Unit, onGone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val now = c.clock.nowMillis()
    val open = OwnEvents.isOpen(e, now)
    val who = OwnEvents.who(me)
    var removing by remember { mutableStateOf(false) }
    var banning by remember { mutableStateOf<OwnEventResult?>(null) }
    var noChat by remember { mutableStateOf(false) }
    Text(timeLeft(e, now), color = if (open) EsfColors.Accent else EsfColors.TextMuted, fontWeight = FontWeight.Bold)
    Sponsors.label(e)?.let { Text(it, color = EsfColors.Gold, fontWeight = FontWeight.Bold) }
    Text(e.test.instructions, color = EsfColors.TextMuted, fontSize = 13.sp)
    Spacer(Modifier.height(10.dp))
    if (open) Button(onClick = onCompete, modifier = Modifier.fillMaxWidth()) { Text(if (OwnEvents.rank(e, who) == null) "Do the test" else "Try again") }
    if (open && e.mine) {
        OutlinedButton(onClick = onJudge, modifier = Modifier.fillMaxWidth()) { Text("Judge everyone with this phone" + if (unlocked(c, growthOf(c), ProFeature.ORGANIZER)) "" else " ★") }
        Text("Together in one place? The athletes come one by one in front of this phone and it counts for each of them. They don't need the app.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
    }
    OutlinedButton(onClick = {
        scope.launch {
            val message = c.signed { OwnEvents.message(e, me, c.clock.nowMillis(), c.links.mine) }
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message), "Send"))
        }
    }, modifier = Modifier.fillMaxWidth()) {
        Text(if (!open) "Share the final ranking" else if (e.mine) "Invite friends and send the ranking" else "Send my result")
    }
    val key by produceState<String?>(null) { value = withContext(Dispatchers.Default) { c.links.mine } }
    if (e.mine && key?.let { OwnEvents.organizes(e, it) } == false) Text(
        "You made this event on another phone, and friends only take the ranking from that one. From here you can take part, or make a new event.",
        color = EsfColors.Loss, fontSize = 13.sp,
    )
    if (e.place.isNotEmpty()) {
        Text("📍 ${WorldMap.label(e.place)}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        MapButton("Open the map", e.place)
    }
    e.chat?.let { link ->
        OutlinedButton(onClick = {
            noChat = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link))) }.isFailure
        }, modifier = Modifier.fillMaxWidth()) { Text("Open the group chat") }
        if (noChat) Text("No app on this phone can open the chat link.", color = EsfColors.Loss, fontSize = 13.sp)
    }
    LiveVideo(c, e, open)
    if (e.mine || e.book != null) OutlinedButton(onClick = onAccounts, modifier = Modifier.fillMaxWidth()) { Text(if (e.book == null) "Add a sponsor" else "Sponsors and accounts") }
    SectionHeader(if (open) "Ranking" else "Final ranking")
    val ranking = OwnEvents.ranking(e)
    if (ranking.isEmpty()) Text("No results yet. Be the first.", color = EsfColors.TextMuted)
    ranking.forEach { r ->
        val rank = OwnEvents.rank(e, r.who) ?: 0
        RankingLine(if (rank == 1 && !open) "🏆" else "$rank", r.name + if (r.who == who) " (you)" else "", "${r.value} ${e.test.unit.short}${how(r)}") {
            if (e.mine && r.who != who) TextButton(onClick = { banning = r }) { Text("Ban", color = EsfColors.Loss) }
        }
    }
    if (e.mine && e.banned.isNotEmpty()) {
        SectionHeader("Banned")
        e.banned.forEach { b ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(b.name, Modifier.weight(1f), color = EsfColors.TextMuted)
                TextButton(onClick = { scope.launch { c.growth.update { g -> OwnEvents.save(g, OwnEvents.unban(e, b.who)) } } }) { Text("Let back in") }
            }
        }
    }
    banning?.let { b ->
        AlertDialog(
            onDismissRequest = { banning = null },
            title = { Text("Ban ${b.name}?") },
            text = { Text("Their result leaves the ranking and new ones are refused. Send the ranking again to update everyone. In the group chat, remove them there too.") },
            confirmButton = { TextButton(onClick = { banning = null; scope.launch { c.growth.update { g -> OwnEvents.save(g, OwnEvents.ban(e, b.who)) } } }) { Text("Ban", color = EsfColors.Loss) } },
            dismissButton = { TextButton(onClick = { banning = null }) { Text("Cancel") } },
        )
    }
    Spacer(Modifier.height(10.dp))
    Text(
        if (e.mine) "When a friend sends you a result, copy the message and use Paste in Your events. Then send the ranking to everyone."
        else "Send your result to ${e.organizer}, who keeps the ranking.",
        color = EsfColors.TextMuted, fontSize = 13.sp,
    )
    TextButton(onClick = { removing = true }) { Text("Remove from this phone", color = EsfColors.Loss) }
    if (removing) AlertDialog(
        onDismissRequest = { removing = false },
        title = { Text("Remove this event?") },
        text = { Text("Its ranking is deleted from this phone.") },
        confirmButton = { TextButton(onClick = { removing = false; scope.launch { c.growth.update { OwnEvents.remove(it, e.id) }; onGone() } }) { Text("Remove", color = EsfColors.Loss) } },
        dismissButton = { TextButton(onClick = { removing = false }) { Text("Cancel") } },
    )
}

@Composable
private fun ColumnScope.Compete(c: AppContainer, me: Athlete, e: OwnEvent, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // The camera rules have no burpee: those are counted by tapping.
    val cameraFits = e.test != AssessmentTest.BURPEES_3MIN && remember { PoseModel.installed(context) }
    var camera by rememberSaveable { mutableStateOf(false) }
    KeepScreenOn()
    val save: (Double, Boolean) -> Unit = { v, measured ->
        scope.launch { c.growth.update { g -> g.ownEvents.firstOrNull { it.id == e.id }?.let { OwnEvents.save(g, OwnEvents.record(it, me, v.toInt(), measured, c.clock.nowMillis())) } ?: g }; onDone() }
    }
    if (cameraFits) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!camera, { camera = false }, label = { Text("Tap to count") })
        FilterChip(camera, { camera = true }, label = { Text("Camera") })
    }
    EsfCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text(e.test.instructions) }
    if (camera && cameraFits) CameraVerifiedPanel("own-event-${e.id}", poseExerciseFor(e.test), null, null, { save(it.value, !it.simulated) }, { camera = false })
    else LiveTestPanel(test = e.test, now = c.clock::nowMillis, onConfirm = { save(it, false) })
}
