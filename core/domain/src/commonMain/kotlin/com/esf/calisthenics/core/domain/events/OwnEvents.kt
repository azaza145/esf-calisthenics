package com.esf.calisthenics.core.domain.events

import com.esf.calisthenics.core.domain.growth.ChallengeLink
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Hash
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.OwnEvent
import com.esf.calisthenics.core.model.OwnEventResult

/**
 * Events athletes make themselves. There is no server: one kind of link carries the event with the results its
 * sender knows. The organizer sends it to invite, athletes send it back with their result, and the organizer sends
 * the ranking again; every phone merges what it receives. Never touches Elo: the results come from friends' phones.
 */
object OwnEvents {
    const val HOST = "event"
    val DAYS = listOf(1, 3, 7, 14, 30)
    const val MAX_NAME = 40
    const val MAX_PLACE = 80
    const val MAX_RESULTS = 40
    private const val MAX_EVENTS = 30
    /** Two phones' clocks are never quite the same. */
    private const val CLOCK_SLACK = 3_600_000L

    fun who(a: Athlete): String = Hash.fnv("who|${a.id}").toUInt().toString(36)

    fun create(name: String, test: AssessmentTest, days: Int, organizer: Athlete, now: Long, chat: String = "", place: String = ""): OwnEvent {
        val n = clean(name, MAX_NAME)
        return OwnEvent(
            id = Hash.fnv("$n|${organizer.id}|$now").toUInt().toString(36), name = n, test = test,
            organizer = clean(organizer.name, 24), startsAtMillis = now, endsAtMillis = now + days * DAY_MS, mine = true, chat = chatLink(chat), place = clean(place, MAX_PLACE),
        )
    }

    private val CHAT_HOSTS = listOf("chat.whatsapp.com/", "whatsapp.com/channel/", "t.me/", "discord.gg/", "discord.com/invite/")

    /** Only invitations to known chat apps: an event may not send people to any other page. */
    fun chatLink(text: String): String? {
        val rest = text.trim().removePrefix("https://").removePrefix("www.")
        val host = CHAT_HOSTS.firstOrNull { rest.startsWith(it) } ?: return null
        return "https://$rest".takeIf { rest.length in host.length + 1..120 && rest.all { c -> c.code < 128 && (c.isLetterOrDigit() || c in "/-_.+?=") } }
    }

    /** The organizer takes an athlete out; [unban] lets them back in with a new result. */
    fun ban(e: OwnEvent, who: String): OwnEvent {
        val r = e.results.firstOrNull { it.who == who } ?: return e
        return e.copy(results = e.results - r, banned = (e.banned + r).takeLast(MAX_RESULTS))
    }

    fun unban(e: OwnEvent, who: String): OwnEvent = e.copy(banned = e.banned.filter { it.who != who })

    fun isOpen(e: OwnEvent, now: Long): Boolean = now < e.endsAtMillis

    /** Best first; the same result: whoever did it first. */
    fun ranking(e: OwnEvent): List<OwnEventResult> = e.results.sortedWith(compareByDescending<OwnEventResult> { it.value }.thenBy { it.atMillis })

    /** The same rank for the same result. */
    fun rank(e: OwnEvent, who: String): Int? = e.results.firstOrNull { it.who == who }?.let { mine -> e.results.count { it.value > mine.value } + 1 }

    /** Adds the athlete's own result; only the best one counts, and none after the end. */
    fun record(e: OwnEvent, a: Athlete, value: Int, measured: Boolean, now: Long): OwnEvent =
        if (!isOpen(e, now) || value <= 0) e
        else e.copy(results = best(e.results + OwnEventResult(who(a), clean(a.name, 24), value, now, measured)))

    private fun best(all: List<OwnEventResult>) = all.groupBy { it.who }.values
        .map { same -> same.sortedWith(compareByDescending<OwnEventResult> { it.value }.thenBy { it.atMillis }).first() }
        .sortedByDescending { it.value }.take(MAX_RESULTS)

    fun save(g: GrowthState, e: OwnEvent): GrowthState =
        g.copy(ownEvents = (listOf(e) + g.ownEvents.filter { it.id != e.id }).take(MAX_EVENTS))

    fun remove(g: GrowthState, id: String): GrowthState = g.copy(ownEvents = g.ownEvents.filter { it.id != id })

    /** Joins an event, or adds its new results to the one already here. My own result only ever comes from this phone. */
    fun receive(g: GrowthState, incoming: OwnEvent, me: Athlete?): GrowthState {
        val known = g.ownEvents.firstOrNull { it.id == incoming.id }
        val others = incoming.results.filter { me == null || it.who != who(me) }
        // What the event is was fixed by the invitation: a later link only brings results.
        val base = when {
            known == null -> incoming.copy(mine = false, results = emptyList())
            // Bans and the chat are the organizer's, and come with the ranking they send.
            !known.mine && incoming.mine -> known.copy(banned = incoming.banned, chat = incoming.chat)
            else -> known
        }
        val out = base.banned.map { it.who }.toSet()
        val inTime = others.filter { it.atMillis in base.startsAtMillis - CLOCK_SLACK..base.endsAtMillis + CLOCK_SLACK }
        return save(g, base.copy(results = best((base.results + inTime).filter { it.who !in out })))
    }

    // --- the link -----------------------------------------------------------------------------

    private fun clean(s: String, max: Int) = s.filter { it >= ' ' }.trim().take(max)
    private fun sign(query: String) = (Hash.fnv("esf-event|$query") ushr 8).toString(36)

    fun link(e: OwnEvent): String {
        val results = ranking(e).joinToString(";") { r ->
            listOf(r.who, r.value.toString(), (r.atMillis / 1000).toString(36), if (r.measured) "1" else "0", ChallengeLink.enc(r.name)).joinToString(".")
        }
        val query = "i=${e.id}&n=${ChallengeLink.enc(e.name)}&t=${e.test.name}&o=${ChallengeLink.enc(e.organizer)}" +
            "&s=${(e.startsAtMillis / 1000).toString(36)}&e=${(e.endsAtMillis / 1000).toString(36)}&r=$results" +
            (if (e.mine) "&m=1&b=${e.banned.joinToString(";") { it.who }}" else "") + e.chat?.let { "&c=${ChallengeLink.enc(it)}" }.orEmpty() +
            (if (e.place.isEmpty()) "" else "&p=${ChallengeLink.enc(e.place)}")
        return "${ChallengeLink.SCHEME}://$HOST?$query&k=${sign(query)}"
    }

    /** Reads the link out of any text, so that a whole message can be pasted. Edited links are refused. */
    fun parse(text: String): OwnEvent? = runCatching {
        val uri = Regex("${ChallengeLink.SCHEME}://$HOST\\?\\S+").find(text)?.value ?: return null
        val full = uri.substringAfter('?')
        val query = full.substringBeforeLast("&k=")
        if (full.substringAfterLast("&k=") != sign(query)) return null
        val q = query.split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        fun time(s: String) = s.toLong(36) * 1000
        val e = OwnEvent(
            id = q.getValue("i"), name = clean(ChallengeLink.dec(q.getValue("n")), MAX_NAME), test = AssessmentTest.valueOf(q.getValue("t")),
            organizer = clean(ChallengeLink.dec(q.getValue("o")), 24), startsAtMillis = time(q.getValue("s")), endsAtMillis = time(q.getValue("e")),
            results = q.getValue("r").split(';').filter { it.isNotEmpty() }.take(MAX_RESULTS).map { r ->
                val (who, value, at, measured, name) = r.split('.', limit = 5)
                OwnEventResult(who.take(12), clean(ChallengeLink.dec(name), 24), value.toInt(), time(at), measured == "1")
            },
            // From the organizer's phone: true only until [receive] has read the bans.
            mine = q["m"] == "1",
            banned = q["b"].orEmpty().split(';').filter { it.isNotEmpty() }.take(MAX_RESULTS).map { OwnEventResult(it.take(12), "", 0, 0) },
            chat = q["c"]?.let { chatLink(ChallengeLink.dec(it)) },
            place = clean(ChallengeLink.dec(q["p"].orEmpty()), MAX_PLACE),
        )
        val days = (e.endsAtMillis - e.startsAtMillis) / DAY_MS
        e.takeIf { it.id.length in 1..12 && it.name.isNotEmpty() && days in 1..DAYS.max() && it.results.all { r -> r.value in 1..10_000 } }
    }.getOrNull()

    /** The message around the link. */
    fun message(e: OwnEvent, me: Athlete, now: Long): String {
        val mine = e.results.firstOrNull { it.who == who(me) }
        val unit = e.test.unit.short
        val head = when {
            !isOpen(e, now) -> "Final ranking of \"${e.name}\" in ESF Calisthenics:\n" + ranking(e).take(10).mapIndexed { i, r -> "${i + 1}. ${r.name}: ${r.value} $unit" }.joinToString("\n")
            e.mine -> "Join my ESF Calisthenics event \"${e.name}\": ${e.test.title}."
            mine != null -> "My result in \"${e.name}\": ${mine.value} $unit. Add it to the ranking."
            else -> "Join \"${e.name}\" in ESF Calisthenics: ${e.test.title}."
        }
        val where = if (e.place.isEmpty() || !isOpen(e, now)) "" else "\nWhere: ${e.place}"
        return "$head$where\n\nTo open it: copy this message, then in the app go to Compete, Friends, Your events, Paste.\n${link(e)}"
    }
}
