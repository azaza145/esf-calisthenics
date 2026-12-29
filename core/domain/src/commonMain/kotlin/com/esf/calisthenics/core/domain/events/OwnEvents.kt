package com.esf.calisthenics.core.domain.events

import com.esf.calisthenics.core.domain.arena.Sha256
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
 * the ranking again; every phone merges what it receives.
 *
 * The id of an event is made from what it is and from its organizer's phone, so nobody else can send its ranking or change its
 * rules (see [take]). The ranking is the organizer's; an athlete's link only ever brings their own result. Never touches Elo: the results come from friends' phones.
 */
object OwnEvents {
    const val HOST = "event"
    val DAYS = listOf(1, 3, 7, 14, 30)
    const val MAX_NAME = 40
    const val MAX_PLACE = 80
    /** What fits in a message. */
    const val MAX_RESULTS = 40
    /** An event judged by one phone can have more athletes than a link can carry. */
    const val MAX_KEPT = 300
    const val MAX_ATHLETE = 24
    private const val MAX_EVENTS = 30
    private const val SIGNED_ID = 16
    /** Two phones' clocks are never quite the same. */
    private const val CLOCK_SLACK = 3_600_000L

    fun who(a: Athlete): String = Hash.fnv("who|${a.id}").toUInt().toString(36)

    fun create(name: String, test: AssessmentTest, days: Int, organizer: Athlete, now: Long, chat: String = "", place: String = "", key: String = ""): OwnEvent {
        val n = clean(name, MAX_NAME)
        val e = OwnEvent(
            id = Hash.fnv("$n|${organizer.id}|$now").toUInt().toString(36), name = n, test = test,
            organizer = clean(organizer.name, 24), startsAtMillis = now, endsAtMillis = now + days * DAY_MS, mine = true, chat = chatLink(chat), place = clean(place, MAX_PLACE), key = key,
        )
        return if (key.isEmpty()) e else e.copy(id = madeId(e))
    }

    /** Everything that is fixed from the start, and the phone that made it. */
    private fun madeId(e: OwnEvent): String =
        Sha256.hex(listOf(e.name, e.test.name, e.organizer, e.startsAtMillis / 1000, e.endsAtMillis / 1000, e.place, e.chat.orEmpty(), e.key).joinToString("\n")).take(SIGNED_ID)

    private val CHAT_HOSTS = listOf("chat.whatsapp.com/", "whatsapp.com/channel/", "t.me/", "discord.gg/", "discord.com/invite/")

    /** Pages with a video or a channel. Not the whole site: some have pages that send people on to any address. */
    private val LIVE_HOSTS = listOf(
        "youtube.com/live/", "youtube.com/watch?v=", "youtube.com/@", "youtu.be/", "twitch.tv/", "kick.com/",
        "instagram.com/", "tiktok.com/@", "facebook.com/watch", "facebook.com/share/v/", "fb.watch/",
    )

    /** Only invitations to known chat apps: an event may not send people to any other page. */
    fun chatLink(text: String): String? = known(text, CHAT_HOSTS, "/-_.+?=")

    /** Only videos on known sites. The app shows no video itself and records nothing. */
    fun liveLink(text: String): String? = known(text, LIVE_HOSTS, "/-_.?=&@")

    private fun known(text: String, hosts: List<String>, signs: String): String? {
        val rest = text.trim().removePrefix("https://").removePrefix("www.").removePrefix("m.")
        val host = hosts.firstOrNull { rest.startsWith(it) } ?: return null
        return "https://$rest".takeIf { rest.length in host.length + 1..120 && rest.all { c -> c.code < 128 && (c.isLetterOrDigit() || c in signs) } }
    }

    /** The organizer says where to watch. Empty text takes it away, a link from another site changes nothing. */
    fun live(e: OwnEvent, text: String): OwnEvent = when {
        !e.mine -> e
        text.isBlank() -> e.copy(live = null)
        else -> liveLink(text)?.let { e.copy(live = it) } ?: e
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
        .sortedByDescending { it.value }.take(MAX_KEPT)

    // --- judged by the organizer's phone --------------------------------------------------------

    /** Who an athlete without the app is, in this event: the same name is the same person. */
    fun guest(e: OwnEvent, name: String): String = "g" + Hash.fnv("judge|${e.id}|${athleteName(name).lowercase()}").toUInt().toString(36)

    fun athleteName(text: String): String = clean(text.replace(Regex("\\s+"), " "), MAX_ATHLETE)

    /** Adds one athlete or a whole list (one name per line, or with commas). A name that already waits stays where it is. */
    fun enqueue(e: OwnEvent, text: String): OwnEvent {
        val names = text.split('\n', ',', ';').map(::athleteName).filter { it.isNotEmpty() }
        val all = e.queue.toMutableList()
        names.forEach { n -> if (all.none { it.equals(n, ignoreCase = true) }) all += n }
        return e.copy(queue = all.take(MAX_KEPT))
    }

    fun dequeue(e: OwnEvent, name: String): OwnEvent = e.copy(queue = e.queue.filterNot { it.equals(name, ignoreCase = true) })

    /** The athlete whose turn it is goes to the end: not there yet, or wants to rest. */
    fun later(e: OwnEvent, name: String): OwnEvent = if (name in e.queue) e.copy(queue = e.queue - name + name) else e

    /** The camera of the organizer's phone may only look at someone who said yes, in this event. */
    fun mayFilm(e: OwnEvent, name: String): Boolean = guest(e, name) in e.filmed

    /** What the athlete answered. A no takes an earlier yes back; they are then counted by tapping. */
    fun camera(e: OwnEvent, name: String, yes: Boolean): OwnEvent {
        val id = guest(e, name)
        return e.copy(filmed = if (yes) (e.filmed - id + id).takeLast(MAX_KEPT) else e.filmed - id)
    }

    /** The organizer's decision: this counts. The best try of each athlete stays. [measured]: the camera counted, not a finger. */
    fun judge(e: OwnEvent, name: String, value: Int, measured: Boolean, now: Long): OwnEvent {
        val n = athleteName(name)
        if (!isOpen(e, now) || n.isEmpty()) return e
        val out = dequeue(e, n)
        if (value <= 0) return out
        val r = OwnEventResult(guest(e, n), n, value, now, measured, judged = true)
        return if (e.banned.any { it.who == r.who }) out else out.copy(results = best(e.results + r))
    }

    fun save(g: GrowthState, e: OwnEvent): GrowthState =
        g.copy(ownEvents = (listOf(e) + g.ownEvents.filter { it.id != e.id }).take(MAX_EVENTS))

    fun remove(g: GrowthState, id: String): GrowthState = g.copy(ownEvents = g.ownEvents.filter { it.id != id })

    enum class Outcome { TAKEN, NOT_SIGNED, NOT_THE_ORGANIZER, OLDER, OTHER_PHONE, ASK_THE_ORGANIZER }

    /**
     * What a link signed by the phone [by] brings. The organizer's phone brings the whole ranking, with the bans, the video and the
     * accounts. Any other phone brings the result of its athlete, who is known by that phone from then on: from another one the
     * result only counts once the organizer says that it is them ([sure]).
     */
    fun take(g: GrowthState, incoming: OwnEvent, me: Athlete?, by: String, sure: Boolean = false): Pair<GrowthState, Outcome> {
        if (incoming.key.isEmpty()) return receive(g, incoming, me) to Outcome.TAKEN
        val known = g.ownEvents.firstOrNull { it.id == incoming.id }
        if (by.isEmpty()) return g to Outcome.NOT_SIGNED
        val base = known ?: incoming.copy(mine = false, results = emptyList(), banned = emptyList(), book = null, live = null, sentAtMillis = 0)
        fun inTime(r: OwnEventResult) = r.atMillis in base.startsAtMillis - CLOCK_SLACK..base.endsAtMillis + CLOCK_SLACK
        val mine = me?.let { who(it) }
        if (incoming.mine) {
            if (by != incoming.key) return g to Outcome.NOT_THE_ORGANIZER
            if (known?.mine == true) return g to Outcome.TAKEN
            if (incoming.sentAtMillis < base.sentAtMillis) return g to Outcome.OLDER
            val theirs = incoming.results.filter { it.who != mine && inTime(it) }
            val out = incoming.banned.map { it.who }.toSet()
            // A longer ranking than a link can carry: who isn't in it may still be further down.
            val rest = base.results.filter { r -> r.who == mine || incoming.results.size >= MAX_RESULTS && theirs.none { it.who == r.who } }
            return save(g, base.copy(banned = incoming.banned, book = incoming.book, live = incoming.live, sentAtMillis = incoming.sentAtMillis, results = best((theirs + rest).filter { it.who !in out }))) to Outcome.TAKEN
        }
        val r = incoming.results.firstOrNull()?.takeIf { it.who != mine && inTime(it) && base.banned.none { b -> b.who == it.who } } ?: return save(g, base) to Outcome.TAKEN
        val before = base.results.firstOrNull { it.who == r.who }
        if (before != null && before.key != by && !sure) return g to if (base.mine) Outcome.OTHER_PHONE else Outcome.ASK_THE_ORGANIZER
        val all = best(base.results + r.copy(judged = false)).map { if (it.who == r.who) it.copy(key = by) else it }
        return save(g, base.copy(results = all)) to Outcome.TAKEN
    }

    /** Events from before links were signed. Joins an event, or adds its new results to the one already here. My own result only ever comes from this phone. */
    fun receive(g: GrowthState, incoming: OwnEvent, me: Athlete?): GrowthState {
        val known = g.ownEvents.firstOrNull { it.id == incoming.id }
        val others = incoming.results.filter { me == null || it.who != who(me) }
        // What the event is was fixed by the invitation: a later link only brings results.
        val base = when {
            known == null -> incoming.copy(mine = false, results = emptyList())
            // Bans, the chat, the video and the accounts are the organizer's, and come with the ranking they send.
            !known.mine && incoming.mine -> known.copy(banned = incoming.banned, chat = incoming.chat, book = incoming.book, live = incoming.live)
            else -> known
        }
        val out = base.banned.map { it.who }.toSet()
        val inTime = others.filter { it.atMillis in base.startsAtMillis - CLOCK_SLACK..base.endsAtMillis + CLOCK_SLACK }
            // Only the organizer can say that something was done in front of their phone.
            .map { if (incoming.mine) it else it.copy(judged = false) }
        return save(g, base.copy(results = best((base.results + inTime).filter { it.who !in out })))
    }

    // --- the link -----------------------------------------------------------------------------

    private fun clean(s: String, max: Int) = s.filter { it >= ' ' }.trim().take(max).trim().let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1).trim() else it }
    private fun sign(query: String) = (Hash.fnv("esf-event|$query") ushr 8).toString(36)

    /** Whether this phone, [key], may send the ranking. Not any more when the event came here in a backup: its key stays in the old phone. */
    fun organizes(e: OwnEvent, key: String): Boolean = e.mine && (e.key.isEmpty() || e.key == key)

    /** [me], [key] and [now] go into the link of a signed event; LinkSeal then signs the whole. */
    fun link(e: OwnEvent, me: Athlete? = null, key: String = "", now: Long = 0): String {
        val organizer = organizes(e, key)
        val own = me?.let { who(it) }.orEmpty()
        val results = ranking(e).filter { e.key.isEmpty() || organizer || it.who == own }.take(MAX_RESULTS).joinToString(";") { r ->
            // 0 = tapped at home, 1 = camera, 2 and 3 = the same in front of the organizer's phone.
            val how = (if (r.measured) 1 else 0) + (if (r.judged) 2 else 0)
            listOf(r.who, r.value.toString(), (r.atMillis / 1000).toString(36), how.toString(), ChallengeLink.enc(r.name)).joinToString(".")
        }
        val query = "i=${e.id}&n=${ChallengeLink.enc(e.name)}&t=${e.test.name}&o=${ChallengeLink.enc(e.organizer)}" +
            "&s=${(e.startsAtMillis / 1000).toString(36)}&e=${(e.endsAtMillis / 1000).toString(36)}&r=$results" +
            (if (organizer) "&m=1&b=${e.banned.joinToString(";") { it.who }}" else "") + e.chat?.let { "&c=${ChallengeLink.enc(it)}" }.orEmpty() +
            e.live?.let { "&l=${ChallengeLink.enc(it)}" }.orEmpty() +
            (if (e.place.isEmpty()) "" else "&p=${ChallengeLink.enc(e.place)}") +
            e.book?.takeIf { organizer && it.lines.isNotEmpty() }?.let { "&h=${Sponsors.encode(it)}" }.orEmpty() +
            (if (e.key.isEmpty()) "" else "&g=${e.key}&u=$own&x=${(now / 1000).toString(36)}")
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
                val (who, value, at, how, name) = r.split('.', limit = 5)
                OwnEventResult(who.take(12), clean(ChallengeLink.dec(name), MAX_ATHLETE), value.toInt(), time(at), measured = how == "1" || how == "3", judged = how == "2" || how == "3")
            },
            // From the organizer's phone: true only until [receive] has read the bans.
            mine = q["m"] == "1",
            banned = q["b"].orEmpty().split(';').filter { it.isNotEmpty() }.take(MAX_RESULTS).map { OwnEventResult(it.take(12), "", 0, 0) },
            chat = q["c"]?.let { chatLink(ChallengeLink.dec(it)) },
            live = q["l"]?.let { liveLink(ChallengeLink.dec(it)) },
            place = clean(ChallengeLink.dec(q["p"].orEmpty()), MAX_PLACE),
            key = q["g"].orEmpty(),
            sentAtMillis = q["x"]?.let { time(it) } ?: 0,
            book = q["h"]?.takeIf { q["m"] == "1" }?.let { Sponsors.decode(it) },
        )
        val days = (e.endsAtMillis - e.startsAtMillis) / DAY_MS
        val real = if (e.key.isEmpty()) e.id.length in 1..12 else e.id == madeId(e)
        // An athlete only speaks for themself.
        val read = if (e.key.isEmpty() || e.mine) e else e.copy(results = e.results.filter { it.who == q["u"] })
        read.takeIf { real && it.name.isNotEmpty() && days in 1..DAYS.max() && it.results.all { r -> r.value in 1..10_000 } }
    }.getOrNull()

    /** The message around the link. */
    fun message(e: OwnEvent, me: Athlete, now: Long, key: String = ""): String {
        val mine = e.results.firstOrNull { it.who == who(me) }
        val unit = e.test.unit.short
        val head = when {
            !isOpen(e, now) -> "Final ranking of \"${e.name}\" in ESF Calisthenics:\n" + ranking(e).take(10).mapIndexed { i, r -> "${i + 1}. ${r.name}: ${r.value} $unit" }.joinToString("\n")
            e.mine -> "Join my ESF Calisthenics event \"${e.name}\": ${e.test.title}." + Sponsors.label(e)?.let { " $it." }.orEmpty()
            mine != null -> "My result in \"${e.name}\": ${mine.value} $unit. Add it to the ranking."
            else -> "Join \"${e.name}\" in ESF Calisthenics: ${e.test.title}."
        }
        val where = if (e.place.isEmpty() || !isOpen(e, now)) "" else "\nWhere: ${e.place}"
        // Readable without the app too.
        val watch = e.live?.let { "\nVideo: $it" }.orEmpty()
        return "$head$where$watch\n\nTo open it: copy this message, then in the app go to Hub, Your events, Paste.\n${link(e, me, key, now)}"
    }
}
