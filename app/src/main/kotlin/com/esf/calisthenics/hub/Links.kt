package com.esf.calisthenics.hub

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.growth.ChallengeLink
import com.esf.calisthenics.core.domain.growth.Clubs
import com.esf.calisthenics.core.domain.growth.Friends
import com.esf.calisthenics.core.domain.growth.LinkSeal
import com.esf.calisthenics.core.model.Crew
import com.esf.calisthenics.core.model.Friend
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.OwnEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a link or a pasted message holds. */
sealed interface LinkSays {
    data class News(val friend: Friend) : LinkSays
    data class Board(val crew: Crew) : LinkSays
    data class Event(val event: OwnEvent, val by: String) : LinkSays
    data class Challenge(val payload: ChallengeLink.Payload) : LinkSays
    /** Signed, and not the same any more. */
    data object Changed : LinkSays
    data object Nothing : LinkSays
}

/** Reads [text] and checks its signature. */
suspend fun AppContainer.readLink(text: String): LinkSays = withContext(Dispatchers.Default) {
    val o = links.open(text)
    val now = clock.nowMillis()
    if (o.changed) LinkSays.Changed
    else OwnEvents.parse(o.text)?.let { LinkSays.Event(it, o.by) }
        ?: Friends.parse(o.text, now)?.let { LinkSays.News(it.copy(key = o.by)) }
        ?: Clubs.parse(o.text, now, links)?.let { LinkSays.Board(it) }
        ?: ChallengeLink.parse(o.text)?.let { LinkSays.Challenge(it.copy(key = o.by)) }
        ?: LinkSays.Nothing
}

/** Writes a message with this phone's signature on its link. Never on the thread that draws: the key store takes its time. */
suspend fun AppContainer.signed(message: () -> String): String = withContext(Dispatchers.Default) { links.seal(message()) }

/** Takes what an event's link brings and opens the event, or says why not. */
suspend fun AppContainer.takeEvent(e: LinkSays.Event, sure: Boolean = false) {
    val me = athleteRepo.current()
    var outcome = OwnEvents.Outcome.TAKEN
    growth.update { g -> OwnEvents.take(g, e.event, me, e.by, sure).also { outcome = it.second }.first }
    val who = e.event.results.firstOrNull()?.name ?: "This athlete"
    linkNote.value = when (outcome) {
        OwnEvents.Outcome.TAKEN -> null
        OwnEvents.Outcome.OLDER -> "You already have a newer ranking of ${e.event.name}."
        OwnEvents.Outcome.NOT_SIGNED -> "This message about ${e.event.name} isn't signed, so nothing was taken from it. Ask for it again, sent from the app."
        OwnEvents.Outcome.NOT_THE_ORGANIZER -> "This ranking of ${e.event.name} doesn't come from the phone that made the event, so nothing was taken from it. Ask ${e.event.organizer} to send it."
        OwnEvents.Outcome.ASK_THE_ORGANIZER -> "$who's result comes with the ranking that ${e.event.organizer} sends. They should send their message to ${e.event.organizer}."
        OwnEvents.Outcome.OTHER_PHONE -> { askedEvent.value = e; null }
    }
    if (growth.current().ownEvents.any { it.id == e.event.id }) incomingEvent.value = e.event.id
}

/** What was wrong with a link, and the question about a result from another phone. Over any page, as a link can open the app anywhere. */
@Composable
fun LinkNotes(c: AppContainer) {
    val scope = rememberCoroutineScope()
    val note by c.linkNote.collectAsState()
    val asked by c.askedEvent.collectAsState()
    note?.let {
        AlertDialog(
            onDismissRequest = { c.linkNote.value = null },
            title = { Text("Not added") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(it) } },
            confirmButton = { TextButton(onClick = { c.linkNote.value = null }) { Text("OK") } },
        )
    }
    asked?.let { e ->
        val r = e.event.results.firstOrNull()
        AlertDialog(
            onDismissRequest = { c.askedEvent.value = null },
            title = { Text("Is this really ${r?.name}?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("This result of ${r?.value} ${e.event.test.unit.short} comes from another phone than ${r?.name}'s first one. Only add it if they told you themselves that they changed phones.")
                }
            },
            confirmButton = { TextButton(onClick = { c.askedEvent.value = null; scope.launch { c.takeEvent(e, sure = true) } }) { Text("Yes, add it") } },
            dismissButton = { TextButton(onClick = { c.askedEvent.value = null }) { Text("No") } },
        )
    }
}

/** What a challenge's signature says about who sent it, in a line. Null when there is nothing to say. */
internal fun senderNote(g: GrowthState, from: String, key: String): String? = when (ChallengeLink.sender(g, from, key)) {
    ChallengeLink.Sender.FRIEND -> "✓ From the phone of ${g.friends.first { it.key == key }.name}, whom you follow"
    ChallengeLink.Sender.NOT_THAT_FRIEND -> "Not from the phone of the ${from.trim()} you follow"
    ChallengeLink.Sender.UNKNOWN -> null
}

internal val CHANGED_LINK = LinkSeal.CHANGED
